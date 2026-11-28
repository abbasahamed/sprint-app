#!/usr/bin/env bash
# Explicit synthetic-only local reset. Never accepts a remote URL or linked option.
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ "$#" == 1 && "$1" == --disposable-local ]] || { echo 'Require --disposable-local'; exit 2; }
python3 - <<'PY'
import pathlib,subprocess,os
assert 'project_id = "sprint-health"' in pathlib.Path('supabase/config.toml').read_text()
name=subprocess.check_output(['docker','inspect','--format','{{.Name}}','supabase_db_sprint-health'],text=True).strip()
assert name=='/supabase_db_sprint-health'
command=['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-At','-v','ON_ERROR_STOP=1','-c',"select count(*) from auth.users where email is null or email not like '%@sprint.local'"]
assert subprocess.check_output(command,env=dict(os.environ,PGPASSWORD='postgres'),text=True).strip()=='0', 'Non-synthetic identity present; refuse reset'
PY
# Suppress CLI status output because it contains local keys.
python3 scripts/security/local_cli.py db reset --local --network-id sprint-health-loopback
./scripts/dev/backend-security-verify.sh
python3 scripts/security/runner_failure_checks.py
