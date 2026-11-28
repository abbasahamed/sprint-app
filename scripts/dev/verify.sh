#!/usr/bin/env bash
# scripts/dev/verify.sh — Sprint Quality Gates & Automated Verification Runner
# Standardized verification entry point for human engineers, Antigravity, and Codex.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
BOLD='\033[1m'
NC='\033[0m'

MODE="full"
LOCAL_BACKEND="false"

for arg in "$@"; do
    case "$arg" in
        --build-only|-b)
            MODE="build-only"
            ;;
        --connected-only|-c)
            MODE="connected-only"
            ;;
        --local-backend)
            LOCAL_BACKEND="true"
            ;;
        --help|-h)
            echo "Usage: ./scripts/dev/verify.sh [OPTIONS]"
            echo ""
            echo "Options:"
            echo "  --build-only, -b       Run assembleDebug, testDebugUnitTest, lintDebug, assembleRelease (no emulator needed)"
            echo "  --connected-only, -c   Run connectedDebugAndroidTest only (requires online emulator/device)"
            echo "  --local-backend        Explicitly target local Supabase for debug/connected tasks (never release)"
            echo "  --help, -h             Show this help message"
            echo "  (no args)              Run full 5-gate verification suite (including connected Android tests)"
            exit 0
            ;;
        *)
            echo "Unknown argument: $arg"
            echo "Run with --help for usage instructions."
            exit 1
            ;;
    esac
done

echo -e "${BOLD}${BLUE}=== Sprint Quality Gates Verification Runner ===${NC}"
echo "Mode: ${MODE}"
echo ""

# 1. Environment preflight & JDK 21 resolution
if [[ -z "${JAVA_HOME:-}" || ! -d "${JAVA_HOME}" ]]; then
    if [[ "$(uname -s)" == "Darwin" && -x "/usr/libexec/java_home" ]]; then
        RESOLVED_JAVA="$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17 2>/dev/null || true)"
        if [[ -n "${RESOLVED_JAVA}" ]]; then
            export JAVA_HOME="${RESOLVED_JAVA}"
        fi
    fi
    if [[ -z "${JAVA_HOME:-}" && -d "${HOME}/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home" ]]; then
        export JAVA_HOME="${HOME}/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home"
    fi
fi

if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
    echo -e "${RED}[ERROR] JAVA_HOME pointing to JDK 21 is required to build Sprint.${NC}"
    exit 1
fi

echo -e "Using JAVA_HOME: ${BOLD}${JAVA_HOME}${NC}"
"${JAVA_HOME}/bin/java" -version 2>&1 | head -n 1

# 2. Check Android SDK
if [[ -z "${ANDROID_HOME:-}" ]]; then
    if [[ -f "${REPO_ROOT}/local.properties" ]]; then
        SDK_FROM_PROP="$(grep -E '^sdk.dir=' "${REPO_ROOT}/local.properties" 2>/dev/null | cut -d'=' -f2- | tr -d '\r')"
        if [[ -n "${SDK_FROM_PROP}" && -d "${SDK_FROM_PROP}" ]]; then
            export ANDROID_HOME="${SDK_FROM_PROP}"
        fi
    fi
fi

if [[ -z "${ANDROID_HOME:-}" && -d "/opt/homebrew/share/android-commandlinetools" ]]; then
    export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
fi

# 3. Check ADB / Emulator if running connected tests
if [[ "${MODE}" == "full" || "${MODE}" == "connected-only" ]]; then
    echo ""
    echo "Checking connected device / emulator..."
    CONNECTED_DEVICES="$(adb devices 2>/dev/null | grep -v 'List of devices' | grep -v '^$' | grep 'device' || true)"
    if [[ -z "${CONNECTED_DEVICES}" ]]; then
        echo -e "${RED}[ERROR] Connected Android tests require an active emulator (e.g. SprintPixel).${NC}"
        echo "No devices attached. If you only wish to verify builds and unit tests, use:"
        echo "  ./scripts/dev/verify.sh --build-only"
        exit 1
    fi
    echo -e "${GREEN}[OK] Connected target detected:${NC}"
    echo "${CONNECTED_DEVICES}"
fi

cd "${REPO_ROOT}"
unset SUPABASE_URL SUPABASE_ANON_KEY || true
GRADLEW="./gradlew"
DEBUG_FLAGS="-Psprint.localBackend=${LOCAL_BACKEND}"
if [[ "${LOCAL_BACKEND}" == "true" && ! -f "${REPO_ROOT}/local.backend.properties" ]]; then
    echo -e "${RED}[ERROR] --local-backend requires local.backend.properties (run scripts/dev/backend-configure-android.py).${NC}"
    exit 1
fi

run_gate() {
    local gate_name="$1"
    local command="$2"

    echo ""
    echo -e "${BOLD}${BLUE}>>> Running Gate: ${gate_name}...${NC}"
    local start_time
    start_time="$(date +%s)"

    if eval "${command}"; then
        local duration
        duration=$(( $(date +%s) - start_time ))
        echo -e "${GREEN}${BOLD}✓ Gate '${gate_name}' PASSED in ${duration}s${NC}"
    else
        local duration
        duration=$(( $(date +%s) - start_time ))
        echo -e "${RED}${BOLD}✗ Gate '${gate_name}' FAILED in ${duration}s${NC}"
        exit 1
    fi
}

# Gate Execution
if [[ "${MODE}" == "connected-only" ]]; then
    run_gate "Connected Android Tests" "${GRADLEW} ${DEBUG_FLAGS} :app:connectedDebugAndroidTest"
else
    # Gate 1: Assemble Debug
    run_gate "Assemble Debug" "${GRADLEW} ${DEBUG_FLAGS} :app:assembleDebug"

    # Gate 2: JVM Unit Tests
    run_gate "JVM Unit Tests" "${GRADLEW} ${DEBUG_FLAGS} :app:testDebugUnitTest"

    # Gate 3: Connected Android Tests (if full mode)
    if [[ "${MODE}" == "full" ]]; then
        run_gate "Connected Android Tests" "${GRADLEW} ${DEBUG_FLAGS} :app:connectedDebugAndroidTest"
    else
        echo ""
        echo -e "${YELLOW}ℹ Connected Android tests skipped (--build-only mode).${NC}"
    fi

    # Gate 4: Android Lint
    run_gate "Android Lint" "${GRADLEW} :app:lintDebug :app:lintRelease"

    # Gate 5: Assemble an isolated, unsigned verification release.
    run_gate "Assemble Release Verification" "${GRADLEW} -Psprint.environment=offline -Psprint.localBackend=false -Psprint.allowHostedDebug=false -Psprint.supabaseUrl= -Psprint.supabaseAnonKey= -Psprint.releaseVerification=false -Psprint.allowUnsignedRelease=true :app:assembleRelease"
fi

echo ""
echo -e "${GREEN}${BOLD}============================================${NC}"
echo -e "${GREEN}${BOLD} ALL VERIFICATION GATES PASSED SUCCESSFULLY ${NC}"
echo -e "${GREEN}${BOLD}============================================${NC}"
exit 0
