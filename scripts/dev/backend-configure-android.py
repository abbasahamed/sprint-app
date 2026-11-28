#!/usr/bin/env python3
"""Write only the public local anon credential to ignored mode-0600 configuration."""
import base64,json,os,pathlib,subprocess
root=pathlib.Path(__file__).resolve().parents[2]
status=json.loads(subprocess.check_output(['supabase','status','-o','json'],cwd=root,stderr=subprocess.DEVNULL))
assert status['API_URL']=='http://127.0.0.1:54321'
key=status['ANON_KEY']
payload=key.split('.')[1]; claims=json.loads(base64.urlsafe_b64decode(payload+'='*((-len(payload))%4)))
assert claims['role']=='anon', 'Only the local anonymous client credential is allowed'
p=root/'local.backend.properties'
assert subprocess.run(['git','check-ignore','--quiet',str(p)],cwd=root).returncode==0
fd=os.open(p,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
os.fchmod(fd,0o600)
with os.fdopen(fd,'w') as f: f.write('anonKey='+key+'\n')
print('Local Android client configuration written (ignored, mode 0600); select -Psprint.localBackend=true explicitly.')
