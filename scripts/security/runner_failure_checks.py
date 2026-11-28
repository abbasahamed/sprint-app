#!/usr/bin/env python3
"""Temporary negative controls; no persistent policy edits or data changes."""
import os, subprocess, tempfile, pathlib, shutil
cmd=['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1']
env=dict(os.environ,PGPASSWORD='postgres')
for label,sql in [('assertion',"do $$ begin raise exception 'intentional assertion'; end $$;"),('syntax','select broken syntax !'),('missing identity',"begin; delete from auth.users where id='00000000-0000-0000-0000-000000000001'; do $$ begin if not exists(select from auth.users where id='00000000-0000-0000-0000-000000000001') then raise exception 'missing synthetic identity'; end if; end $$; rollback;")]:
 r=subprocess.run(cmd,input=sql,env=env,text=True,capture_output=True)
 assert r.returncode!=0,label
 print('PASS runner nonzero:',label)
r=subprocess.run([x if x!='54322' else '9' for x in cmd]+['-c','select 1'],env=dict(env,PGCONNECT_TIMEOUT='2'),capture_output=True)
assert r.returncode!=0; print('PASS runner nonzero: unreachable endpoint')
with tempfile.TemporaryDirectory(prefix='sprint-runner-control-') as d:
 root=pathlib.Path(d); (root/'supabase/migrations').mkdir(parents=True)
 shutil.copy('supabase/config.toml',root/'supabase/config.toml')
 r=subprocess.run(['python3',str(pathlib.Path('scripts/security/backend_sql.py').resolve())],cwd=d,capture_output=True)
 assert r.returncode!=0; print('PASS runner nonzero: missing required migrations')
 source=pathlib.Path('scripts/security/backend_sql.py').read_text().replace("('auth_rls_test.sql',10)","('auth_rls_test.sql',11)")
 r=subprocess.run(['python3','-c',source],capture_output=True)
 assert r.returncode!=0; print('PASS runner nonzero: missing required assertion marker')
print('Runner negative controls passed=6 failed=0 skipped=0')
