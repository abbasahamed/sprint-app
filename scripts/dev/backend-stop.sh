#!/usr/bin/env bash
# scripts/dev/backend-stop.sh — Sprint Local Supabase Backend Shutdown
# Safe, idempotent shutdown script for human developers and AI agents (Codex, Antigravity).

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

BOLD='\033[1m'
BLUE='\033[0;34m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

STOP_ALL=false
if [[ "${1:-}" == "--all" ]]; then
    STOP_ALL=true
fi

echo -e "${BOLD}${BLUE}=== Sprint Local Supabase Backend Shutdown ===${NC}"
cd "${REPO_ROOT}"

if command -v supabase >/dev/null 2>&1; then
    echo -e "${YELLOW}[INFO] Stopping Supabase local containers...${NC}"
    python3 "${REPO_ROOT}/scripts/security/local_cli.py" stop
    echo -e "${GREEN}[OK] Supabase containers stopped.${NC}"
fi

if [[ "${STOP_ALL}" == "true" ]]; then
    if command -v colima >/dev/null 2>&1; then
        echo -e "${YELLOW}[INFO] Stopping Colima VM...${NC}"
        colima stop || true
        echo -e "${GREEN}[OK] Colima VM stopped.${NC}"
    fi
else
    echo -e "${BLUE}[INFO] Colima VM remains running. Pass '--all' to also stop Colima VM.${NC}"
fi

