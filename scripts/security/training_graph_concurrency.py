#!/usr/bin/env python3
"""Controlled restricted-PG graph upload versus terminal root/child deletion."""
import os,subprocess,selectors,time,uuid,json
import backend_http as h
A=h.account();owner=A['id'];passed=0
cmd=['psql','-X','-qAt','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1','-v','VERBOSITY=sqlstate'];env=dict(os.environ,PGPASSWORD='postgres')
def sql(q):
 r=subprocess.run(cmd+['-c',q],env=env,text=True,capture_output=True,timeout=20);assert r.returncode==0,'Graph concurrency setup/inspection failed';return r.stdout.strip()
def check(name,value):
 global passed
 assert value,name
 passed+=1;print('PASS training concurrency '+name,flush=True)
def session(name):return subprocess.Popen(cmd,env=dict(env,PGAPPNAME=name),stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,bufsize=1)
def send(p,q):p.stdin.write(q+'\n');p.stdin.flush()
def marker(p):
 sel=selectors.DefaultSelector();sel.register(p.stdout,selectors.EVENT_READ)
 try:assert sel.select(20) and p.stdout.readline().strip()=='READY','Restricted graph barrier failed'
 finally:sel.close()
def begin(p):send(p,"begin;set local role authenticated;do $$ begin perform set_config('request.jwt.claim.sub','"+owner+"',true);if current_user<>'authenticated' or exists(select from pg_roles where rolname=current_user and (rolsuper or rolbypassrls)) then raise exception 'Wrong role';end if;end $$;")
def blocked(name,p):
 deadline=time.monotonic()+20
 while time.monotonic()<deadline:
  if p.poll() is not None:return False
  if sql("select count(*) from pg_stat_activity where application_name='"+name+"' and wait_event_type='Lock'")=='1':return True
 return False
try:
 for kind in ['WORKOUT_SESSION','WORKOUT_ROUTINE']:
  for level in [0,1,2]:
   for deletion_first in [True,False]:
    f=h.rows(A)
    if kind=='WORKOUT_SESSION':tables=['user_workout_sessions','user_workout_exercises','user_workout_sets'];ep,sp='session_id','exercise_id'
    else:tables=['user_workout_routines','user_routine_exercises','user_routine_sets'];ep,sp='routine_id','routine_exercise_id'
    root=f[tables[0]];ex=f[tables[1]];child=f[tables[2]]
    root.update(created_at='2029-01-01T00:00:00Z',updated_at='2030-01-01T00:00:00Z',graph_version=1,exercises=[ex],sets=[child])
    if kind=='WORKOUT_SESSION':root['elapsed_seconds']=123;child['is_completed']=True
    else:root.update(is_custom=True,description='',target_muscles='',equipment='',difficulty='Intermediate',estimated_minutes=45)
    def put():return "do $$ begin perform public.put_training_graph('"+kind+"','"+json.dumps(root).replace("'","''")+"'::jsonb); end $$;"
    sql("begin;set local role authenticated;select set_config('request.jwt.claim.sub','"+owner+"',true);"+put()+"commit;")
    root['updated_at']='2031-01-01T00:00:00Z'
    id=[root['id'],ex['id'],child['id']][level]
    delete="do $$ begin perform public.delete_sync_record('"+tables[level]+"','"+id+"'); end $$;"
    name='sprint_graph_wait_'+uuid.uuid4().hex;a,b=session('sprint_graph_hold'),session(name)
    try:
     begin(a);send(a,(delete if deletion_first else put())+'\n\\echo READY');marker(a)
     begin(b);send(b,(put() if deletion_first else delete)+'\ncommit;\n\\echo READY')
     check(kind+' level '+str(level)+' serialization '+str(deletion_first),blocked(name,b))
     send(a,'commit;\n\\q');a.stdin.close();assert a.wait(timeout=20)==0
     if deletion_first:
      b.stdin.close();assert b.wait(timeout=20)!=0;assert '23514' in b.stderr.read(),'Unexpected graph rejection'
     else:
      marker(b);send(b,'\\q');b.stdin.close();assert b.wait(timeout=20)==0
     check(kind+' level '+str(level)+' terminal state '+str(deletion_first),sql('select count(*) from public.'+tables[level]+" where id='"+id+"' and deleted_at is null")=='0')
    finally:
     for p in [a,b]:
      if p.poll() is None:p.kill();p.wait()
 print('Training graph concurrency assertions passed=%d failed=0 skipped=0'%passed)
finally:h.req('/rest/v1/rpc/delete_user_account','POST',{},A['token'])
