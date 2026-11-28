# Local Supabase and downstream hosting

Install the Supabase CLI, Docker, Python 3 and PostgreSQL client tools. Use an isolated Docker context with Sprint's synthetic seed. Inspect the project identity, service bindings and loopback endpoints before local reset or verification.

Typical local commands from the repository root after the public tooling has been verified:

```bash
./scripts/dev/backend-start.sh
./scripts/dev/backend-doctor.sh
python3 scripts/dev/backend-configure-android.py
./gradlew -Psprint.environment=local -Psprint.localBackend=true :app:assembleDebug
```

Sprint uses loopback service endpoints. On the Android emulator the gateway is `10.0.2.2:54321`. Use the local publishable or anonymous client credential only. Keep generated backend properties outside Git. Mailpit is available for synthetic local email.

Apply all 17 migrations in order. After verifying the Docker context and loopback listeners, run the suites from the project root.

```bash
./scripts/dev/backend-security-verify.sh
python3 scripts/security/r41_disposable_migrations.py
python3 scripts/security/r43_graph_http.py
python3 scripts/security/r6_profile_http.py
```

Use only an isolated synthetic stack. The migration harness creates disposable databases within the local cluster. Do not link fixture or reset tooling to a hosted project.

A downstream hosted deployment needs an explicitly reviewed exact origin policy, PKCE redirect and verified App Links association, RLS and writer-role validation, signing approval and a deployment rollback plan. Sprint's public defaults are offline.
