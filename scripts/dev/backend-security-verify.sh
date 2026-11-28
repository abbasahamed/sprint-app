#!/usr/bin/env bash
# No hosted/linked operations. Must be run from the Sprint checkout.
set -euo pipefail
cd "$(dirname "$0")/../.."
python3 scripts/security/network_boundary.py
python3 scripts/security/backend_sql.py
python3 scripts/security/backend_http.py

python3 scripts/security/sync_integrity.py
python3 scripts/security/sync_concurrency.py

python3 scripts/security/auth_function_closeout.py

python3 scripts/security/training_graph.py
python3 scripts/security/training_graph_concurrency.py
