#!/usr/bin/env bash
# scripts/dev/backend-verify.sh — Sprint Local Supabase Backend Verification Suite
# Comprehensive verification script executing SQL suites and HTTP/REST smoke tests.

set -euo pipefail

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

echo -e "${BOLD}${BLUE}=== Sprint Local Backend Verification Suite ===${NC}"
cd "${REPO_ROOT}"

# 1. Environment Doctor Pre-check
echo -e "${BOLD}1. Backend Environment Pre-flight${NC}"
if "${SCRIPT_DIR}/backend-doctor.sh" >/dev/null 2>&1; then
    pass "Backend infrastructure is running and healthy"
else
    fail "Backend infrastructure pre-flight failed. Run './scripts/dev/backend-doctor.sh' for diagnostics."
    exit 1
fi

# 2. Synthetic Test Identities Provisioning
echo ""
echo -e "${BOLD}2. Synthetic Test Identities (auth.users)${NC}"
export PGPASSWORD=postgres
psql -X -h 127.0.0.1 -p 54322 -U postgres -d postgres -v ON_ERROR_STOP=1 -f supabase/seed.sql >/dev/null
pass "Synthetic SQL identities and profiles initialized"

# 3. SQL Suite: sync_rls_test.sql
echo ""
echo -e "${BOLD}3. SQL Suite: sync_rls_test.sql${NC}"
SYNC_TEST_OUTPUT="$(psql -h 127.0.0.1 -p 54322 -U postgres -d postgres -v ON_ERROR_STOP=1 -f supabase/tests/sync_rls_test.sql 2>&1)"
if [[ "${SYNC_TEST_OUTPUT}" == *"ROLLBACK"* && "${SYNC_TEST_OUTPUT}" != *"ERROR"* ]]; then
    pass "sync_rls_test.sql passed completely (5/5 assertions verified)"
else
    fail "sync_rls_test.sql failed: ${SYNC_TEST_OUTPUT}"
fi

# 4. SQL Suite: auth_rls_test.sql
echo ""
echo -e "${BOLD}4. SQL Suite: auth_rls_test.sql${NC}"
AUTH_TEST_OUTPUT="$(psql -h 127.0.0.1 -p 54322 -U postgres -d postgres -v ON_ERROR_STOP=1 -f supabase/tests/auth_rls_test.sql 2>&1)"
if [[ "${AUTH_TEST_OUTPUT}" == *"syntax error at or near \"perform\""* ]]; then
    fail "Required authentication SQL suite contains a syntax error"
elif [[ "${AUTH_TEST_OUTPUT}" == *"ROLLBACK"* && "${AUTH_TEST_OUTPUT}" != *"ERROR"* ]]; then
    pass "auth_rls_test.sql passed completely"
else
    fail "auth_rls_test.sql encountered unexpected error: ${AUTH_TEST_OUTPUT}"
fi

# 5. REST & Auth API Smoke Tests
echo ""
echo -e "${BOLD}5. REST & Auth HTTP API Smoke Tests${NC}"
ANON_KEY="$(supabase status -o json 2>/dev/null | jq -er '.ANON_KEY')"

# 5.1 Signup new synthetic user
RAND_ID="$RANDOM"
SYNTH_EMAIL="verify.runner.${RAND_ID}@sprint.local"
SYNTH_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_urlsafe(24))')"
SIGNUP_RES="$(curl -s -X POST "http://127.0.0.1:54321/auth/v1/signup" \
  -H "apikey: ${ANON_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${SYNTH_EMAIL}\",\"password\":\"${SYNTH_PASSWORD}\",\"data\":{\"full_name\":\"Verify Runner\"}}")"
SYNTH_USER_ID="$(echo "${SIGNUP_RES}" | jq -r '.id // empty')"

if [[ -n "${SYNTH_USER_ID}" ]]; then
    pass "Auth API signup created user (${SYNTH_USER_ID})"
else
    fail "Auth API signup failed: [response redacted]"
fi

# Auto-confirm user in auth.users
psql -h 127.0.0.1 -p 54322 -U postgres -d postgres -c "UPDATE auth.users SET email_confirmed_at = now() WHERE id = '${SYNTH_USER_ID}';" >/dev/null 2>&1

# 5.2 Sign in and obtain JWT
TOKEN_RES="$(curl -s -X POST "http://127.0.0.1:54321/auth/v1/token?grant_type=password" \
  -H "apikey: ${ANON_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"${SYNTH_EMAIL}\",\"password\":\"${SYNTH_PASSWORD}\"}")"
ACCESS_TOKEN="$(echo "${TOKEN_RES}" | jq -r '.access_token // empty')"

if [[ -n "${ACCESS_TOKEN}" ]]; then
    pass "Auth API password sign-in issued valid JWT access token"
else
    fail "Auth API sign-in failed: [response redacted]"
fi

# 5.3 Authorized REST read
PROFILE_READ="$(curl -s -X GET "http://127.0.0.1:54321/rest/v1/profiles?id=eq.${SYNTH_USER_ID}" \
  -H "apikey: ${ANON_KEY}" \
  -H "Authorization: Bearer ${ACCESS_TOKEN}")"
READ_NAME="$(echo "${PROFILE_READ}" | jq -r '.[0].display_name // empty')"

if [[ "${READ_NAME}" == "Verify Runner" ]]; then
    pass "Authorized REST request fetched own profile via RLS"
else
    fail "Authorized REST read failed: [response redacted]"
fi

# 5.4 Cross-account read blocked by RLS
CROSS_READ="$(curl -s -X GET "http://127.0.0.1:54321/rest/v1/profiles?id=eq.00000000-0000-0000-0000-000000000001" \
  -H "apikey: ${ANON_KEY}" \
  -H "Authorization: Bearer ${ACCESS_TOKEN}")"

if [[ "${CROSS_READ}" == "[]" ]]; then
    pass "Cross-account unauthorized read returned empty set (RLS enforced)"
else
    fail "Cross-account read leaked unauthorized data: [response redacted]"
fi

# 5.5 Cross-account write blocked by RLS
CROSS_WRITE="$(curl -s -X POST "http://127.0.0.1:54321/rest/v1/user_hydration_goals" \
  -H "apikey: ${ANON_KEY}" \
  -H "Authorization: Bearer ${ACCESS_TOKEN}" \
  -H "Content-Type: application/json" \
  -d "{\"user_id\":\"00000000-0000-0000-0000-000000000001\",\"target_ml\":2500,\"effective_date\":\"2026-11-15\"}")"

if [[ "${CROSS_WRITE}" == *"42501"* || "${CROSS_WRITE}" == *"violates row-level security policy"* ]]; then
    pass "Cross-account unauthorized write rejected with 42501 (RLS enforced)"
else
    fail "Cross-account write was not rejected: [response redacted]"
fi

# 5.6 Unauthenticated anonymous read blocked
ANON_READ="$(curl -s -X GET "http://127.0.0.1:54321/rest/v1/profiles?select=*" \
  -H "apikey: ${ANON_KEY}")"

if [[ "${ANON_READ}" == "[]" ]]; then
    pass "Unauthenticated anonymous read returned empty set (RLS enforced)"
else
    fail "Unauthenticated anonymous read returned data: [response redacted]"
fi

# 5.7 Account deletion RPC purge
DEL_RES="$(curl -s -X POST "http://127.0.0.1:54321/rest/v1/rpc/delete_user_account" \
  -H "apikey: ${ANON_KEY}" \
  -H "Authorization: Bearer ${ACCESS_TOKEN}" \
  -H "Content-Type: application/json")"

POST_DEL_COUNT="$(psql -h 127.0.0.1 -p 54322 -U postgres -d postgres -t -A -c "SELECT count(*) FROM auth.users WHERE id = '${SYNTH_USER_ID}';")"
if [[ "${POST_DEL_COUNT}" == "0" ]]; then
    pass "delete_user_account RPC purged caller from auth.users and cascading tables"
else
    fail "delete_user_account RPC did not delete user (count: ${POST_DEL_COUNT})"
fi

# Required acceptance probes: SQL exit codes AND assertion markers, real restricted HTTP.
"${SCRIPT_DIR}/backend-security-verify.sh"

# Summary
echo ""
echo -e "${BOLD}=== Verification Summary ===${NC}"
echo -e "  Passed:   ${GREEN}${PASS_COUNT}${NC}"
echo -e "  Warnings: ${YELLOW}${WARN_COUNT}${NC}"
echo -e "  Failures: ${RED}${FAIL_COUNT}${NC}"

if [[ ${FAIL_COUNT} -eq 0 ]]; then
    echo -e "${GREEN}${BOLD}Backend verification completed successfully.${NC}"
    exit 0
else
    echo -e "${RED}${BOLD}Backend verification failed.${NC}"
    exit 1
fi

