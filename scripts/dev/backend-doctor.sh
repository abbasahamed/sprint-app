#!/usr/bin/env bash
# scripts/dev/backend-doctor.sh — Sprint Local Supabase Backend Diagnostics
# Non-destructive diagnostics for local Supabase infrastructure (Codex, Antigravity).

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

echo -e "${BOLD}${BLUE}=== Sprint Local Backend Infrastructure Doctor ===${NC}"
echo "Running non-destructive diagnostics..."
echo ""

# 1. Host System & Architecture
echo -e "${BOLD}1. Host System${NC}"
OS_NAME="$(uname -s)"
ARCH_NAME="$(uname -m)"
echo "  OS:           ${OS_NAME} (${ARCH_NAME})"

if [[ "${OS_NAME}" == "Darwin" ]]; then
    MACOS_VER="$(sw_vers -productVersion 2>/dev/null || echo "Unknown")"
    pass "macOS version ${MACOS_VER} detected on ${ARCH_NAME}"
else
    warn "Non-macOS environment detected: ${OS_NAME} (${ARCH_NAME})"
fi

# 2. Git Repository Status
echo ""
echo -e "${BOLD}2. Git Repository & Checkpoint${NC}"
if git -C "${REPO_ROOT}" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    CURRENT_BRANCH="$(git -C "${REPO_ROOT}" branch --show-current 2>/dev/null || echo "detached")"
    CURRENT_HEAD="$(git -C "${REPO_ROOT}" rev-parse --short HEAD 2>/dev/null || echo "unknown")"
    echo "  Branch:       ${CURRENT_BRANCH}"
    echo "  HEAD:         ${CURRENT_HEAD}"
    pass "Git repository detected at ${REPO_ROOT}"
else
    fail "Not inside a Git repository at ${REPO_ROOT}"
fi

# 3. Colima VM Runtime
echo ""
echo -e "${BOLD}3. Colima Container Runtime${NC}"
if command -v colima >/dev/null 2>&1; then
    COLIMA_VER="$(colima version 2>/dev/null | head -n 1 || echo "unknown")"
    echo "  Colima:       ${COLIMA_VER}"
    if colima status >/dev/null 2>&1; then
        pass "Colima VM is running"
    else
        fail "Colima VM is installed but not currently running (run 'colima start --cpu 2 --memory 2')"
    fi
else
    fail "Colima CLI is not installed"
fi

# 4. Docker CLI & Engine
echo ""
echo -e "${BOLD}4. Docker Engine & Context${NC}"
if command -v docker >/dev/null 2>&1; then
    DOCKER_VER="$(docker --version 2>/dev/null || echo "unknown")"
    echo "  Docker:       ${DOCKER_VER}"
    if docker info >/dev/null 2>&1; then
        DOCKER_CTX="$(docker context show 2>/dev/null || echo "default")"
        pass "Docker daemon is reachable (context: ${DOCKER_CTX})"
    else
        fail "Docker daemon is not responding to docker CLI commands"
    fi
else
    fail "Docker CLI is not installed"
fi

# 5. Supabase CLI
echo ""
echo -e "${BOLD}5. Supabase CLI${NC}"
if command -v supabase >/dev/null 2>&1; then
    SUPABASE_VER="$(supabase --version 2>/dev/null || echo "unknown")"
    echo "  Supabase CLI: ${SUPABASE_VER}"
    pass "Supabase CLI is installed (${SUPABASE_VER})"
else
    fail "Supabase CLI is not installed (install via 'brew install supabase')"
fi

# 6. Backend Network Ports
echo ""
echo -e "${BOLD}6. Local Network Ports (Sprint Health)${NC}"
check_port() {
    local port="$1"
    local desc="$2"
    if lsof -i "TCP:${port}" -sTCP:LISTEN >/dev/null 2>&1; then
        local proc="$(lsof -i "TCP:${port}" -sTCP:LISTEN -t 2>/dev/null | head -n 1)"
        local pname="$(ps -p "${proc}" -o comm= 2>/dev/null || echo "PID ${proc}")"
        pass "Port ${port} (${desc}) is actively listening (${pname})"
    else
        warn "Port ${port} (${desc}) is not currently listening"
    fi
}
check_port 54321 "Kong API Gateway"
check_port 54322 "PostgreSQL Database"
check_port 54323 "Supabase Studio UI"

# 7. Supabase Container Health
echo ""
echo -e "${BOLD}7. Supabase Local Stack Containers${NC}"
if command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
    RUNNING_CONTAINERS="$(docker ps --filter "name=supabase_" --format "{{.Names}}" 2>/dev/null || true)"
    if [[ -n "${RUNNING_CONTAINERS}" ]]; then
        CONTAINER_COUNT="$(echo "${RUNNING_CONTAINERS}" | wc -l | tr -d ' ')"
        pass "${CONTAINER_COUNT} Supabase container(s) running"
        for c in ${RUNNING_CONTAINERS}; do
            echo "    - ${c}"
        done
    else
        fail "No Supabase containers are running (run 'supabase start' from project root)"
    fi
fi

# 8. PostgreSQL Connectivity
echo ""
echo -e "${BOLD}8. PostgreSQL Service (127.0.0.1:54322)${NC}"
if command -v pg_isready >/dev/null 2>&1; then
    if pg_isready -h 127.0.0.1 -p 54322 -U postgres >/dev/null 2>&1; then
        pass "PostgreSQL on 127.0.0.1:54322 is accepting connections"
    else
        fail "PostgreSQL on 127.0.0.1:54322 is not accepting connections"
    fi
elif command -v nc >/dev/null 2>&1; then
    if nc -z -w 2 127.0.0.1 54322 >/dev/null 2>&1; then
        pass "TCP port 54322 is reachable on 127.0.0.1"
    else
        fail "Cannot connect to TCP port 54322 on 127.0.0.1"
    fi
else
    warn "Neither pg_isready nor nc available for DB port verification"
fi

# 9. Local Auth & REST API Health
echo ""
echo -e "${BOLD}9. Local Supabase HTTP Endpoints${NC}"
AUTH_HEALTH="$(curl -s -o /dev/null -w "%{http_code}" "http://127.0.0.1:54321/auth/v1/health" 2>/dev/null || echo "000")"
if [[ "${AUTH_HEALTH}" == "200" ]]; then
    pass "Auth API (http://127.0.0.1:54321/auth/v1/health) returned HTTP 200"
else
    fail "Auth API unreachable or returned HTTP ${AUTH_HEALTH}"
fi

REST_HEALTH="$(curl -s -o /dev/null -w "%{http_code}" "http://127.0.0.1:54321/rest/v1/" 2>/dev/null || echo "000")"
if [[ "${REST_HEALTH}" == "200" || "${REST_HEALTH}" == "401" ]]; then
    pass "REST API (http://127.0.0.1:54321/rest/v1/) responded with HTTP ${REST_HEALTH}"
else
    fail "REST API unreachable or returned HTTP ${REST_HEALTH}"
fi

# 10. Android Emulator Loopback Reachability
echo ""
echo -e "${BOLD}10. Android Emulator Host Connectivity (10.0.2.2)${NC}"
if command -v adb >/dev/null 2>&1; then
    EMULATOR_DEVICE="$(adb devices | grep -E 'emulator-[0-9]+.*device$' | awk '{print $1}' | head -n 1 || true)"
    if [[ -n "${EMULATOR_DEVICE}" ]]; then
        EMU_CHECK="$(adb -s "${EMULATOR_DEVICE}" shell nc -z -w 2 10.0.2.2 54321 >/dev/null 2>&1 && echo "OK" || echo "FAIL")"
        if [[ "${EMU_CHECK}" == "OK" ]]; then
            pass "Emulator ${EMULATOR_DEVICE} can reach host API gateway at 10.0.2.2:54321"
        else
            warn "Emulator ${EMULATOR_DEVICE} could not reach host port 54321 via 10.0.2.2"
        fi
    else
        warn "No active Android emulator detected via adb devices"
    fi
else
    warn "adb CLI not found in PATH"
fi

# Summary
echo ""
echo -e "${BOLD}=== Diagnostics Summary ===${NC}"
echo -e "  Passed:   ${GREEN}${PASS_COUNT}${NC}"
echo -e "  Warnings: ${YELLOW}${WARN_COUNT}${NC}"
echo -e "  Failures: ${RED}${FAIL_COUNT}${NC}"

if [[ ${FAIL_COUNT} -eq 0 ]]; then
    echo -e "${GREEN}${BOLD}Backend environment is healthy and ready for testing.${NC}"
    exit 0
else
    echo -e "${RED}${BOLD}One or more backend diagnostics failed. Check output above.${NC}"
    exit 1
fi

