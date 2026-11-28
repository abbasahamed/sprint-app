#!/usr/bin/env python3
"""Inspect APKs/manifests and credential containment without echoing credentials."""
import base64,hashlib,hmac,json,pathlib,shutil,stat,subprocess,zipfile
root=pathlib.Path(__file__).resolve().parents[2]
status=json.loads(subprocess.check_output(['supabase','status','-o','json'],cwd=root,stderr=subprocess.DEVNULL))
privileged=['JWT_SECRET','SERVICE_ROLE_KEY','SECRET_KEY','S3_PROTOCOL_ACCESS_KEY_SECRET']
paths=subprocess.check_output(['git','ls-files','-z','--cached','--others','--exclude-standard'],cwd=root).decode().split('\0')
for relative in filter(None,paths):
 p=root/relative
 if p.is_file():
  raw=p.read_bytes()
  assert not any(status[k].encode() in raw for k in privileged), 'Credential material in reviewable source; values suppressed'
print('PASS privileged local defaults absent from reviewable source; no credential values printed')
assert not subprocess.check_output(['git','diff','--cached','--stat'],cwd=root)
local=root/'local.backend.properties'
assert stat.S_IMODE(local.stat().st_mode)==0o600
assert subprocess.run(['git','check-ignore','--quiet',str(local)],cwd=root).returncode==0
print('PASS local client configuration ignored and mode 0600; staging empty')
raw=pathlib.Path(shutil.which('supabase')).resolve().read_bytes()
for key in ['JWT_SECRET','PUBLISHABLE_KEY','SECRET_KEY','S3_PROTOCOL_ACCESS_KEY_ID','S3_PROTOCOL_ACCESS_KEY_SECRET']:
 assert status[key].encode() in raw
 print('PASS installed CLI contains standard local default for',key)
for key in ['ANON_KEY','SERVICE_ROLE_KEY']:
 header,payload,signature=status[key].split('.')
 actual=base64.urlsafe_b64encode(hmac.new(status['JWT_SECRET'].encode(),(header+'.'+payload).encode(),hashlib.sha256).digest()).decode().rstrip('=')
 assert hmac.compare_digest(signature,actual)
 print('PASS legacy local JWT derives from CLI default:',key)
for variant in ['debug','release']:
 apk=root/f'app/build/outputs/apk/{variant}/app-{variant}{"-unsigned" if variant=="release" else ""}.apk'
 with zipfile.ZipFile(apk) as archive:
  entries=archive.namelist()
  for name in entries:
   data=archive.read(name)
   assert not any(status[k].encode() in data for k in privileged), 'Privileged credential in APK; values suppressed'
   if variant=='release':
    assert b'http://10.0.2.2:54321' not in data
    assert b'http://127.0.0.1:54321' not in data
    assert b'sprint_local_debug_auth_secure' not in data
    assert b'SprintLocalDebugAuthKeyAlias' not in data
    assert status['ANON_KEY'].encode() not in data
    assert b'Lcom/sprint/health/LocalBackendReadinessTest;' not in data
    assert b'Lcom/sprint/health/DemoActivity;' not in data
  assert any('sprint_debug_network' in name for name in entries)==(variant=='debug')
 print('PASS APK security separation:',variant)
tool='/opt/homebrew/share/android-commandlinetools/cmdline-tools/latest/bin/apkanalyzer'
for variant in ['debug','release']:
 apk=root/f'app/build/outputs/apk/{variant}/app-{variant}{"-unsigned" if variant=="release" else ""}.apk'
 manifest=subprocess.check_output([tool,'manifest','print',str(apk)],stderr=subprocess.DEVNULL,text=True)
 import xml.etree.ElementTree as ET
 app=ET.fromstring(manifest).find('application'); ns='{http://schemas.android.com/apk/res/android}'
 if variant=='release':
  # An absent flag is disabled by Android's target>=28 platform default.
  assert app.get(ns+'usesCleartextTraffic') in (None,'false')
  assert int(ET.fromstring(manifest).find('uses-sdk').get(ns+'targetSdkVersion')) >= 28
  assert app.get(ns+'networkSecurityConfig') is None
  assert 'DemoActivity' not in manifest
 else: assert app.get(ns+'networkSecurityConfig') is not None
 print('PASS packaged manifest separation:',variant)
print('Artifact/credential audit passed; full native end-to-end remains a separate acceptance task')
