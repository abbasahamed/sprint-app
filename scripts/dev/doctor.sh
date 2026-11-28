#!/usr/bin/env bash
# scripts/dev/doctor.sh — Sprint Local Development Environment Diagnostics
# Non-destructive environment check for human developers and AI agents (Codex, Antigravity).

set -u

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
BOLD='\033[1m'
NC='\033[0m'

PASS_COUNT=0
WARN_COUNT=0
FAIL_COUNT=0

pass() {
    echo -e "  [${GREEN}PASS${NC}] $1"
    PASS_COUNT=$((PASS_COUNT + 1))
}

warn() {
    echo -e "  [${YELLOW}WARN${NC}] $1"
    WARN_COUNT=$((WARN_COUNT + 1))
}

fail() {
    echo -e "  [${RED}FAIL${NC}] $1"
    FAIL_COUNT=$((FAIL_COUNT + 1))
}

echo -e "${BOLD}${BLUE}=== Sprint Development Environment Doctor ===${NC}"
echo "Running non-destructive diagnostics..."
echo ""

# 1. Operating System & Architecture
echo -e "${BOLD}1. Host System${NC}"
OS_NAME="$(uname -s)"
ARCH_NAME="$(uname -m)"
echo "  OS:           ${OS_NAME} (${ARCH_NAME})"

if [[ "${OS_NAME}" == "Darwin" ]]; then
    MACOS_VER="$(sw_vers -productVersion 2>/dev/null || echo "Unknown")"
    pass "macOS version ${MACOS_VER} detected on ${ARCH_NAME}"
elif [[ "${OS_NAME}" == "Linux" ]]; then
    warn "Linux environment detected. Local macOS paths (/Users/...) and host-attached emulators will not be accessible directly."
else
    warn "Non-standard OS: ${OS_NAME}"
fi

# 2. Git Repository & Checkpoint
echo ""
echo -e "${BOLD}2. Git Repository Status${NC}"
if git -C "${REPO_ROOT}" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    CURRENT_BRANCH="$(git -C "${REPO_ROOT}" branch --show-current 2>/dev/null || echo "detached")"
    CURRENT_HEAD="$(git -C "${REPO_ROOT}" rev-parse --short HEAD 2>/dev/null || echo "unknown")"
    DIRTY_FILES="$(git -C "${REPO_ROOT}" status --porcelain 2>/dev/null | wc -l | tr -d ' ')"

    pass "Repository root: ${REPO_ROOT}"
    pass "Branch: ${CURRENT_BRANCH} (commit ${CURRENT_HEAD})"
    if [[ "${DIRTY_FILES}" -gt 0 ]]; then
        warn "Working tree has ${DIRTY_FILES} modified/untracked files (preserved)"
    else
        pass "Working tree is clean"
    fi
else
    fail "Directory ${REPO_ROOT} is not a valid Git repository"
fi

# 3. Java Runtime & JAVA_HOME (JDK 21)
echo ""
echo -e "${BOLD}3. Java Environment (JDK 21 Required)${NC}"
RESOLVED_JAVA_HOME=""

if [[ -n "${JAVA_HOME:-}" && -d "${JAVA_HOME}" ]]; then
    RESOLVED_JAVA_HOME="${JAVA_HOME}"
elif [[ "${OS_NAME}" == "Darwin" && -x "/usr/libexec/java_home" ]]; then
    RESOLVED_JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17 2>/dev/null || true)"
fi

# Common fallback check on macOS
if [[ -z "${RESOLVED_JAVA_HOME}" && -d "${HOME}/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home" ]]; then
    RESOLVED_JAVA_HOME="${HOME}/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home"
fi

if [[ -n "${RESOLVED_JAVA_HOME}" && -x "${RESOLVED_JAVA_HOME}/bin/java" ]]; then
    JAVA_VERSION_OUTPUT="$("${RESOLVED_JAVA_HOME}/bin/java" -version 2>&1 | head -n 1)"
    if echo "${JAVA_VERSION_OUTPUT}" | grep -q 'version "21'; then
        pass "JDK 21 available: ${JAVA_VERSION_OUTPUT}"
        echo "  JAVA_HOME:    ${RESOLVED_JAVA_HOME}"
    elif echo "${JAVA_VERSION_OUTPUT}" | grep -q 'version "17'; then
        pass "JDK 17 available: ${JAVA_VERSION_OUTPUT}"
        echo "  JAVA_HOME:    ${RESOLVED_JAVA_HOME}"
    else
        warn "Java detected (${JAVA_VERSION_OUTPUT}), but JDK 21 is strongly recommended for Android Gradle Plugin 8.11."
    fi
else
    fail "No compatible JDK 21 installation resolved. Set JAVA_HOME to JDK 21."
fi

# 4. Gradle Wrapper
echo ""
echo -e "${BOLD}4. Gradle Wrapper${NC}"
GRADLEW="${REPO_ROOT}/gradlew"
if [[ -f "${GRADLEW}" && -x "${GRADLEW}" ]]; then
    pass "gradlew wrapper found and executable"
    if [[ -n "${RESOLVED_JAVA_HOME}" ]]; then
        GRADLE_VER="$(JAVA_HOME="${RESOLVED_JAVA_HOME}" "${GRADLEW}" --version 2>&1 | grep '^Gradle ' | head -n 1 || echo "Gradle check failed")"
        pass "${GRADLE_VER}"
    fi
else
    fail "gradlew wrapper not found or not executable at ${GRADLEW}"
fi

# 5. Android SDK & Platform Tools
echo ""
echo -e "${BOLD}5. Android SDK${NC}"
RESOLVED_SDK_DIR=""

if [[ -n "${ANDROID_HOME:-}" && -d "${ANDROID_HOME}" ]]; then
    RESOLVED_SDK_DIR="${ANDROID_HOME}"
elif [[ -f "${REPO_ROOT}/local.properties" ]]; then
    RESOLVED_SDK_DIR="$(grep -E '^sdk.dir=' "${REPO_ROOT}/local.properties" 2>/dev/null | cut -d'=' -f2- | tr -d '\r')"
fi

if [[ -z "${RESOLVED_SDK_DIR}" ]]; then
    if [[ -d "/opt/homebrew/share/android-commandlinetools" ]]; then
        RESOLVED_SDK_DIR="/opt/homebrew/share/android-commandlinetools"
    elif [[ -d "${HOME}/Library/Android/sdk" ]]; then
        RESOLVED_SDK_DIR="${HOME}/Library/Android/sdk"
    fi
fi

if [[ -n "${RESOLVED_SDK_DIR}" && -d "${RESOLVED_SDK_DIR}" ]]; then
    pass "Android SDK directory located at: ${RESOLVED_SDK_DIR}"
    if [[ -d "${RESOLVED_SDK_DIR}/platforms/android-36" ]]; then
        pass "Android platform android-36 installed"
    else
        warn "Platform android-36 missing in ${RESOLVED_SDK_DIR}/platforms"
    fi
else
    fail "Android SDK directory not found. Please set ANDROID_HOME or configure local.properties."
fi

# 6. ADB and Emulator Status
echo ""
echo -e "${BOLD}6. ADB & Connected Device / Emulator${NC}"
ADB_BIN=""
if command -v adb >/dev/null 2>&1; then
    ADB_BIN="$(command -v adb)"
elif [[ -n "${RESOLVED_SDK_DIR}" && -x "${RESOLVED_SDK_DIR}/platform-tools/adb" ]]; then
    ADB_BIN="${RESOLVED_SDK_DIR}/platform-tools/adb"
fi

if [[ -n "${ADB_BIN}" ]]; then
    ADB_VERSION_STR="$("${ADB_BIN}" version 2>/dev/null | head -n 1)"
    pass "ADB available: ${ADB_VERSION_STR} (${ADB_BIN})"

    DEVICES_OUTPUT="$("${ADB_BIN}" devices 2>/dev/null | grep -v 'List of devices' | grep -v '^$' || true)"
    if echo "${DEVICES_OUTPUT}" | grep -q 'device'; then
        CONNECTED_COUNT="$(echo "${DEVICES_OUTPUT}" | grep -c 'device')"
        pass "${CONNECTED_COUNT} active device(s)/emulator(s) connected:"
        echo "${DEVICES_OUTPUT}" | while read -r line; do
            echo "    -> ${line}"
        done

        if echo "${DEVICES_OUTPUT}" | grep -q 'emulator-5554'; then
            pass "SprintPixel emulator (emulator-5554) is online"
        fi
    else
        warn "No online Android emulator or physical device detected. Connected Android tests will require launching an emulator (e.g. SprintPixel)."
    fi
else
    fail "adb executable not found in PATH or Android SDK platform-tools"
fi

# 7. OpenAI Codex CLI Status
echo ""
echo -e "${BOLD}7. OpenAI Codex CLI${NC}"
if command -v codex >/dev/null 2>&1; then
    CODEX_BIN="$(command -v codex)"
    CODEX_VER="$(codex --version 2>/dev/null || echo "unknown")"
    pass "Codex CLI installed: ${CODEX_VER} (${CODEX_BIN})"
else
    warn "Codex CLI not found in PATH. Install via 'brew install --cask codex'."
fi

# 8. Project-Local Skill Registry
echo ""
echo -e "${BOLD}8. Project-Local Skills${NC}"
SKILLS=(
    ".agents/skills/sprint-design/SKILL.md"
    ".agents/skills/sprint-health-engineering/SKILL.md"
    ".agents/skills/hyperframes/SKILL.md"
)

for skill in "${SKILLS[@]}"; do
    if [[ -f "${REPO_ROOT}/${skill}" ]]; then
        pass "Skill available: ${skill}"
    else
        warn "Skill not found at ${REPO_ROOT}/${skill}"
    fi
done

# Summary
echo ""
echo -e "${BOLD}=== Diagnostic Summary ===${NC}"
echo -e "Passed:   ${GREEN}${PASS_COUNT}${NC}"
echo -e "Warnings: ${YELLOW}${WARN_COUNT}${NC}"
echo -e "Failures: ${RED}${FAIL_COUNT}${NC}"

if [[ "${FAIL_COUNT}" -gt 0 ]]; then
    echo -e "${RED}${BOLD}CRITICAL ISSUES FOUND. Resolve blocking failures above before proceeding.${NC}"
    exit 1
else
    echo -e "${GREEN}${BOLD}ENVIRONMENT READY. System is operational for Sprint development.${NC}"
    exit 0
fi
