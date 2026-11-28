#!/usr/bin/env bash
# scripts/dev/backend-start.sh — Sprint Local Supabase Backend Startup
# Safe, idempotent startup script for human developers and AI agents (Codex, Antigravity).

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

BOLD='\033[1m'
BLUE='\033[0;34m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${BOLD}${BLUE}=== Sprint Local Supabase Backend Startup ===${NC}"
cd "${REPO_ROOT}"

# 1. Colima Container Runtime
if ! command -v colima >/dev/null 2>&1; then
    echo -e "${RED}[ERROR] Colima CLI is not installed. Install via 'brew install colima'.${NC}"
    exit 1
fi

if ! colima status >/dev/null 2>&1; then
    echo -e "${YELLOW}[INFO] Colima VM is not running. Starting Colima with 2 vCPUs and 2 GiB memory...${NC}"
    colima start --cpu 2 --memory 2 --disk 30
else
    echo -e "${GREEN}[OK] Colima VM is already running.${NC}"
fi

# 2. Docker Daemon Connectivity
if ! command -v docker >/dev/null 2>&1; then
    echo -e "${RED}[ERROR] Docker CLI is not installed.${NC}"
    exit 1
fi

if ! docker info >/dev/null 2>&1; then
    echo -e "${RED}[ERROR] Docker daemon is not responding.${NC}"
    exit 1
fi
echo -e "${GREEN}[OK] Docker daemon is reachable.${NC}"

# 3. Supabase CLI
if ! command -v supabase >/dev/null 2>&1; then
    echo -e "${RED}[ERROR] Supabase CLI is not installed. Install via 'brew install supabase'.${NC}"
    exit 1
fi

# 4. Start Supabase Stack
echo -e "${YELLOW}[INFO] Starting local Supabase stack...${NC}"
if ! docker network inspect sprint-health-loopback >/dev/null 2>&1; then
    docker network create -o com.docker.network.bridge.host_binding_ipv4=127.0.0.1 sprint-health-loopback >/dev/null
fi
[[ "$(docker network inspect sprint-health-loopback --format '{{index .Options "com.docker.network.bridge.host_binding_ipv4"}}')" == 127.0.0.1 ]] || { echo 'Unsafe Sprint network binding'; exit 1; }
python3 scripts/security/local_cli.py start --network-id sprint-health-loopback

echo ""
echo -e "${GREEN}${BOLD}=== Local Supabase Stack is Online ===${NC}"

echo "Local Sprint backend started; retrieve development keys privately when needed."

