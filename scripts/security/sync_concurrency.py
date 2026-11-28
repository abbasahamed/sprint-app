#!/usr/bin/env python3
"""Two real restricted PG sessions, controlled lock barriers, no race sleeps."""
import os,selectors,subprocess,time,uuid,sys,atexit
from pathlib import Path
assert 'project_id = "sprint-health"' in Path('supabase/config.toml').read_text()
cmd=['psql','-X','-qAt','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1','-v','VERBOSITY=sqlstate']
env=dict(os.environ,PGPASSWORD='postgres')
owner=str(uuid.uuid4())
passed=0
def sql(query):
    r=subprocess.run(cmd+['-c',query],env=env,capture_output=True,text=True,timeout=20)
    assert r.returncode==0,'Concurrency fixture/inspection failed; details suppressed'
    return r.stdout.strip()
# Administrative setup only; all exercised mutations below run authenticated.
# A unique identity keeps committed concurrency fixtures out of seed A/B suites.
def cleanup():sql(f"delete from auth.users where id='{owner}'")
sql(f"insert into auth.users(id,aud,role,email,raw_app_meta_data,raw_user_meta_data,created_at,updated_at) values('{owner}','authenticated','authenticated','sql-race-{owner}@sprint.local','{{}}','{{}}',now(),now())")
atexit.register(cleanup)
def check(name,value):
    global passed
    assert value,name
    passed+=1; print('PASS concurrency '+name,flush=True)
def session(name):
    return subprocess.Popen(cmd,env=dict(env,PGAPPNAME=name),stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,bufsize=1)
def send(p,query):p.stdin.write(query+'\n');p.stdin.flush()
def marker(p):
    sel=selectors.DefaultSelector(); sel.register(p.stdout,selectors.EVENT_READ)
    try:
        assert sel.select(20),'Session synchronization marker timeout'
        assert p.stdout.readline().strip()=='READY','Restricted session setup failed'
    finally:sel.close()
def begin(p):
    send(p,"begin; set local role authenticated; do $$ begin perform set_config('request.jwt.claim.sub','"+owner+"',true); if current_user<>'authenticated' or auth.uid()<>'"+owner+"'::uuid or exists(select 1 from pg_roles where rolname=current_user and (rolsuper or rolbypassrls)) then raise exception 'Wrong restricted context'; end if; end $$;")
def insert(record):return f"insert into public.user_step_goals(id,user_id,target_steps,effective_date) values('{record}','{owner}',8100,'2030-01-01');"
def delete(record,table='user_step_goals'):return f"do $$ begin perform public.delete_sync_record('{table}','{record}'); end $$;"
def blocked(name,process):
    deadline=time.monotonic()+20
    while time.monotonic()<deadline:
        if process.poll() is not None:return False
        if sql("select count(*) from pg_stat_activity where application_name='"+name+"' and wait_event_type='Lock' and wait_event in ('advisory','transactionid','tuple')")=='1':return True
    return False
assert sys.argv[1:] in ([],['--parents-only'])
for delete_first in ([] if sys.argv[1:] else [True,False]):
    record=str(uuid.uuid4()); name='sprint_sync_wait_'+uuid.uuid4().hex
    a,b=session('sprint_sync_holder'),session(name)
    try:
        begin(a);send(a,(delete(record) if delete_first else insert(record))+"\n\\echo READY");marker(a)
        begin(b);send(b,(insert(record) if delete_first else delete(record))+"\ncommit;\n\\echo READY")
        check(('delete' if delete_first else 'insert')+' first holds shared identity barrier',blocked(name,b))
        send(a,'commit;\n\\q');a.stdin.close();assert a.wait(timeout=20)==0
        if delete_first:
            b.stdin.close();assert b.wait(timeout=20)!=0,'Live insert incorrectly succeeded after committed receipt'
            assert '23514' in b.stderr.read(),'Insert failed for an unexpected reason'
            check('delete-first has receipt and no live row',sql(f"select (select count(*) from public.sync_deleted_ids where user_id='{owner}' and entity_id='{record}')||':'||(select count(*) from public.user_step_goals where id='{record}')")=='1:0')
        else:
            marker(b);send(b,'\\q');b.stdin.close();assert b.wait(timeout=20)==0
            check('insert-first becomes tombstone with receipt',sql(f"select (select count(*) from public.sync_deleted_ids where user_id='{owner}' and entity_id='{record}')||':'||(select count(*) from public.user_step_goals where id='{record}' and deleted_at is not null)")=='1:1')
    finally:
        for p in [a,b]:
            if p.poll() is None:p.kill();p.wait()
# Every graph level: parent delete first rejects the child; child first makes
# deletion wait then cascade after commit. Observe actual PG lock waits.
import backend_http as h
def insert_row(table,row):
    def quote(v):return "'"+str(v).replace("'","''")+"'"
    return 'insert into public.'+table+'('+','.join(row)+') values('+','.join(quote(v) for v in row.values())+');'
paths=[('user_workout_sessions','user_workout_exercises'),('user_workout_exercises','user_workout_sets'),('user_workout_routines','user_routine_exercises'),('user_routine_exercises','user_routine_sets')]
for parent,child in paths:
 for delete_first in [True,False]:
    rows=h.rows({'id':owner})
    setup=''
    for t,row in rows.items():
        if t=='profiles':continue
        setup+=insert_row(t,row)
        if t==parent:break
    # Prior unrelated graph rows are synthetic, positive fixture setup only.
    sql("begin; set local role authenticated; do $$ begin perform set_config('request.jwt.claim.sub','"+owner+"',true); end $$;"+setup+'commit;')
    name='sprint_parent_wait_'+uuid.uuid4().hex
    a,b=session('sprint_parent_holder'),session(name)
    try:
        begin(a);send(a,(delete(rows[parent]['id'],parent) if delete_first else insert_row(child,rows[child]))+"\n\\echo READY");marker(a)
        begin(b);send(b,(insert_row(child,rows[child]) if delete_first else delete(rows[parent]['id'],parent))+"\ncommit;\n\\echo READY")
        check(parent+(' delete' if delete_first else ' child insert')+' holds parent barrier',blocked(name,b))
        send(a,'commit;\n\\q');a.stdin.close();assert a.wait(timeout=20)==0
        if delete_first:
            b.stdin.close();assert b.wait(timeout=20)!=0
            assert '23503' in b.stderr.read(),'Child insert failed for unexpected reason'
            check(child+' rejected after parent deletion',sql(f"select count(*) from public.{child} where id='{rows[child]['id']}'")=='0')
        else:
            marker(b);send(b,'\\q');b.stdin.close();assert b.wait(timeout=20)==0
            check(child+' included in committed parent cascade',sql(f"select count(*) from public.{child} where id='{rows[child]['id']}' and deleted_at is not null")=='1')
    finally:
        for p in [a,b]:
            if p.poll() is None:p.kill();p.wait()
cleanup()
atexit.unregister(cleanup)
assert sql(f"select count(*) from auth.users where id='{owner}'")=='0'
print(f'Sync concurrency assertions passed={passed} failed=0 skipped=0')
