#!/usr/bin/env python3
"""Disposable local proof that concurrency assertions catch pre-fix behavior."""
import os,pathlib,subprocess,sys
assert sys.argv[1:]==['--disposable-local']
root=pathlib.Path(__file__).resolve().parents[2]
assert 'project_id = "sprint-health"' in (root/'supabase/config.toml').read_text()
assert subprocess.check_output(['docker','inspect','--format','{{.Name}}','supabase_db_sprint-health'],text=True).strip()=='/supabase_db_sprint-health'
env=dict(os.environ,PGPASSWORD='postgres')
assert subprocess.check_output(['psql','-XAt','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-c',"select count(*) from auth.users where email is null or email not like '%@sprint.local'"],env=env,text=True).strip()=='0'
def cli(args):
    r=subprocess.run(['supabase',*args],cwd=root,env=env,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
    assert r.returncode==0,'Local migration operation failed; sensitive output suppressed'
for version,args,expected in [('20261115070000',[],'delete first holds shared identity barrier'),('20261115080000',['--parents-only'],'user_workout_sessions delete holds parent barrier')]:
    cli(['db','reset','--local','--version',version,'--network-id','sprint-health-loopback'])
    r=subprocess.run(['python3','scripts/security/sync_concurrency.py',*args],cwd=root,env=env,capture_output=True,text=True,timeout=90)
    assert r.returncode!=0 and ('AssertionError: '+expected) in r.stderr,'Regression did not fail for the intended pre-fix race'
    print('PASS concurrency regression detects pre-fix behavior at',version,flush=True)
cli(['migration','up','--network-id','sprint-health-loopback'])
subprocess.run(['python3','scripts/security/sync_concurrency.py'],cwd=root,env=env,check=True,timeout=180)
print('Pre-fix race detection controls passed=2 failed=0 skipped=0')
