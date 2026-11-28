#!/usr/bin/env python3
"""Prove explicitly selected local debug builds reject missing configuration.

Run only with no other Gradle invocation; preserves the ignored file in finally.
No key values or captured Gradle diagnostics are printed.
"""
import os,pathlib,shutil,subprocess,tempfile
root=pathlib.Path(__file__).resolve().parents[2]
local=root/'local.backend.properties'
assert local.is_file()
with tempfile.TemporaryDirectory(prefix='sprint-config-negative-') as d:
    backup=pathlib.Path(d)/'client.properties'
    shutil.move(local,backup)
    try:
        r=subprocess.run(['./gradlew','-Psprint.localBackend=true',':app:tasks'],cwd=root,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=120)
        output=r.stdout+r.stderr
        assert r.returncode!=0 and b'Run backend-configure-android.py before selecting the local backend' in output, 'Missing local configuration did not fail clearly'
    finally:
        shutil.move(backup,local)
        os.chmod(local,0o600)
assert subprocess.run(['git','check-ignore','--quiet',str(local)],cwd=root).returncode==0
print('PASS selected local build fails clearly without configuration; ignored mode0600 file restored')
