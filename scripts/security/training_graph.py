#!/usr/bin/env python3
"""Actual restricted Auth/REST graph acceptance. Only synthetic local identities."""
import copy,uuid,subprocess,os,json,concurrent.futures
import backend_http as h
A,B=h.account(),h.account(); start=h.passed

def graph(kind, owner, suffix):
    f=h.rows(owner)
    if kind=='WORKOUT_SESSION': rt,et,st,ep,sp='user_workout_sessions','user_workout_exercises','user_workout_sets','session_id','exercise_id'
    else: rt,et,st,ep,sp='user_workout_routines','user_routine_exercises','user_routine_sets','routine_id','routine_exercise_id'
    root=dict(f[rt],id='graph-root-'+suffix,created_at='2029-01-01T00:00:00Z',updated_at='2030-01-01T00:00:00Z',graph_version=1)
    if kind=='WORKOUT_SESSION':root['elapsed_seconds']=3000000000
    else:root.update(description='',target_muscles='',equipment='',difficulty='Intermediate',estimated_minutes=45)
    ex=dict(f[et],id='graph-ex-'+suffix,**{ep:root['id']})
    sets=[dict(f[st],id='graph-set-'+suffix+str(i),set_number=i+1,**{sp:ex['id']}) for i in range(2)]
    if kind=='WORKOUT_SESSION':
        root['status']='COMPLETED'
        for s in sets:s.update(weight_grams=74551,reps=7,is_completed=True,rpe=7.5)
    else:
        root['is_custom']=True
        for s in sets:s.update(target_weight_grams=74551,target_reps=7)
    root.update(exercises=[ex],sets=sets)
    return root,(rt,et,st,ep,sp)
def put(kind,g,who=A):return h.req('/rest/v1/rpc/put_training_graph','POST',{'p_kind':kind,'p_graph':g},who['token'])[0]
def get(kind,g,who=A):return h.req('/rest/v1/rpc/get_training_graph','POST',{'p_kind':kind,'p_id':g['id']},who['token'])[1]
try:
 query="select json_agg(json_build_object('name',p.proname,'owner',pg_get_userbyid(p.proowner),'definer',p.prosecdef,'config',p.proconfig,'anon',has_function_privilege('anon',p.oid,'execute'),'auth',has_function_privilege('authenticated',p.oid,'execute'),'public',exists(select from aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a where a.grantee=0 and a.privilege_type='EXECUTE'))) from pg_proc p join pg_namespace n on n.oid=p.pronamespace where n.nspname='public' and p.proname in ('put_training_graph','get_training_graph','invalidate_training_graph')"
 objects=json.loads(subprocess.check_output(['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-At','-c',query],env=dict(os.environ,PGPASSWORD='postgres'),text=True))
 h.check('graph function inventory',len(objects)==3)
 index_count=subprocess.check_output(['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-At','-c',"select count(*) from pg_indexes where schemaname='public' and indexname in ('idx_workout_graph_exercises','idx_workout_graph_sets','idx_routine_graph_exercises','idx_routine_graph_sets')"],env=dict(os.environ,PGPASSWORD='postgres'),text=True).strip()
 h.check('all four owner-parent graph indexes installed',index_count=='4')
 for obj in objects:
    h.check(obj['name']+' invoker and safe search path',not obj['definer'] and obj['config']==['search_path=pg_catalog'])
    h.check(obj['name']+' effective least privilege',obj['owner']=='postgres' and not obj['anon'] and not obj['public'] and obj['auth']==(obj['name']!='invalidate_training_graph'))
 for kind in ['WORKOUT_SESSION','WORKOUT_ROUTINE']:
    g,(rt,et,st,ep,sp)=graph(kind,A,uuid.uuid4().hex)
    h.check(kind+' atomic initial graph',put(kind,g) in (200,204))
    actual=get(kind,g)
    h.check(kind+' complete snapshot marker',actual['graph_version']==1)
    if kind=='WORKOUT_SESSION':
        h.check(kind+' Long elapsed seconds round-trip',actual['elapsed_seconds']==3000000000)
        invalid_rpe=copy.deepcopy(g);invalid_rpe['sets'][0]['rpe']=10.1
        h.check(kind+' invalid RPE rejected',put(kind,invalid_rpe)>=400)
        h.check(kind+' invalid RPE rolls back graph',get(kind,g)==actual)
        unexecuted=copy.deepcopy(g)
        for row in unexecuted['sets']:row['is_completed']=False
        h.check(kind+' completed graph requires executed set',put(kind,unexecuted)>=400)
        invalid_duration=copy.deepcopy(g);invalid_duration['elapsed_seconds']=-1
        h.check(kind+' negative duration rejected',put(kind,invalid_duration)>=400)
    h.check(kind+' exact canonical values',all(s['weight_grams' if kind=='WORKOUT_SESSION' else 'target_weight_grams']==74551 for s in actual['sets']))
    h.check(kind+' hierarchy and ordering',len(actual['exercises'])==1 and [s['set_number'] for s in actual['sets']]==[1,2])
    h.check(kind+' graph retry',put(kind,g) in (200,204) and len(get(kind,g)['sets'])==2)
    # R4.1: every v1 write (including this legitimate retry) advances the server-owned revision.
    h.check(kind+' legacy retry advances server revision',get(kind,g)['revision']>actual['revision']); actual=get(kind,g)
    h.check(kind+' cross-account snapshot hidden',get(kind,g,B) is None)
    h.check(kind+' anonymous RPC denied',h.req('/rest/v1/rpc/put_training_graph','POST',{'p_kind':kind,'p_graph':g})[0]>=400)
    h.check(kind+' anonymous snapshot denied',h.req('/rest/v1/rpc/get_training_graph','POST',{'p_kind':kind,'p_id':g['id']})[0]>=400)
    for label,change in [('root owner',lambda x:x.update(user_id=B['id'])),('child owner',lambda x:x['exercises'][0].update(user_id=B['id'])),('set owner',lambda x:x['sets'][0].update(user_id=B['id'])),('exercise parent',lambda x:x['exercises'][0].update(**{ep:'missing'})),('set parent',lambda x:x['sets'][0].update(**{sp:'missing'})),('duplicate child',lambda x:x['exercises'].append(x['exercises'][0])),('duplicate set',lambda x:x['sets'].append(x['sets'][0])),('unsupported format',lambda x:x.update(graph_version=2)),('negative weight',lambda x:x['sets'][0].update(**{('weight_grams' if kind=='WORKOUT_SESSION' else 'target_weight_grams'):-1}))]:
        bad=copy.deepcopy(g);change(bad)
        h.check(kind+' reject '+label,put(kind,bad)>=400)
        h.check(kind+' failed '+label+' leaves graph intact',get(kind,g)==actual)
    bg,_=graph(kind,B,uuid.uuid4().hex)
    h.check(kind+' B positive control',put(kind,bg,B) in (200,204))
    attack=copy.deepcopy(g);attack['exercises'][0]['id']=bg['exercises'][0]['id'];attack['sets'][0][sp]=bg['exercises'][0]['id'];attack['sets'][1][sp]=bg['exercises'][0]['id']
    h.check(kind+' cross-owner child collision blocked',put(kind,attack)>=400)
    h.check(kind+' B graph unchanged',get(kind,bg,B)['sets'][0]['user_id']==B['id'])
    h.check(kind+' direct old-client edit permitted',h.req('/rest/v1/'+et+'?id=eq.'+bg['exercises'][0]['id'],'PATCH',{'exercise_name':'Legacy direct edit','updated_at':'2031-01-01T00:00:00Z'},B['token'])[0]==200)
    h.check(kind+' direct edit invalidates completeness',get(kind,bg,B)['graph_version']==0)
    late=copy.deepcopy(g);late['updated_at']='2032-01-01T00:00:00Z';late['exercises'][0]['exercise_name']='Newer'
    h.check(kind+' newer update',put(kind,late) in (200,204))
    h.check(kind+' stale graph acknowledged without overwrite',put(kind,g) in (200,204) and get(kind,g)['exercises'][0]['exercise_name']=='Newer')
    tie=copy.deepcopy(late);tie['exercises'][0]['exercise_name']='Tie'
    h.check(kind+' equal timestamp arrival order',put(kind,tie) in (200,204) and get(kind,g)['exercises'][0]['exercise_name']=='Tie')
    invalid=copy.deepcopy(tie);invalid['sets'][0]['set_number']=0;invalid['updated_at']='2033-01-01T00:00:00Z'
    h.check(kind+' invalid set rolls back root and exercises',put(kind,invalid)>=400 and get(kind,g)['updated_at'].startswith('2032'))
    reduced=copy.deepcopy(tie);removed=reduced['sets'].pop();reduced['updated_at']='2034-01-01T00:00:00Z'
    h.check(kind+' intentional set removal',put(kind,reduced) in (200,204) and len(get(kind,g)['sets'])==1)
    receipts=h.req('/rest/v1/sync_deleted_ids?entity_id=eq.'+removed['id'],token=A['token'])[1]
    h.check(kind+' omitted child has terminal receipt',len(receipts)==1)
    resurrect=copy.deepcopy(tie);resurrect['updated_at']='2099-01-01T00:00:00Z'
    h.check(kind+' stale child resurrection rejected atomically',put(kind,resurrect)>=400 and len(get(kind,g)['sets'])==1)
    h.check(kind+' parent deletion',h.req('/rest/v1/rpc/delete_sync_record','POST',{'p_table':rt,'p_id':g['id']},A['token'])[0] in (200,204))
    h.check(kind+' delayed full graph cannot resurrect',put(kind,resurrect)>=400)
    for table in [rt,et,st]:
        h.check(kind+' cascade '+table,all(x['deleted_at'] is not None for x in h.req('/rest/v1/'+table,token=A['token'])[1]))
    # Legacy roots never falsely declare completeness.
    legacy,_=graph(kind,A,uuid.uuid4().hex)
    legacy.pop('exercises');legacy.pop('sets');legacy.pop('graph_version')
    h.check(kind+' old-client metadata insert',h.req('/rest/v1/'+rt,'POST',legacy,A['token'])[0]==201)
    h.check(kind+' legacy incomplete marker',get(kind,legacy)['graph_version']==0)
 for kind in ['WORKOUT_SESSION','WORKOUT_ROUTINE']:
    g,_=graph(kind,A,uuid.uuid4().hex)
    h.check(kind+' concurrent fixture',put(kind,g) in (200,204))
    older=copy.deepcopy(g);newer=copy.deepcopy(g)
    older['updated_at']='2031-01-01T00:00:00Z';newer['updated_at']='2032-01-01T00:00:00Z'
    older['exercises'][0]['display_order']=2
    for candidate,label in [(older,'old'),(newer,'new')]:
        candidate['sets'].append(dict(candidate['sets'][0],id='concurrent-'+label+'-'+uuid.uuid4().hex,set_number=3))
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:codes=list(pool.map(lambda payload:put(kind,payload),[older,newer]))
    h.check(kind+' concurrent graph requests serialize',all(c in (200,204) for c in codes))
    result=get(kind,g)
    h.check(kind+' newer graph membership replaces concurrent addition',{s['id'] for s in result['sets']}=={s['id'] for s in newer['sets']})
    h.check(kind+' newer graph order wins',result['exercises'][0]['display_order']==0)
 for u in [A,B]:
    h.check('graph identity deletion',h.req('/rest/v1/rpc/delete_user_account','POST',{},u['token'])[0] in (200,204))
    h.check('deleted JWT cannot upload graph',put('WORKOUT_SESSION',graph('WORKOUT_SESSION',u,uuid.uuid4().hex)[0],u)>=400)
 print('Training graph REST assertions passed=%d failed=0 skipped=0'%(h.passed-start))
finally:
 for u in [A,B]:h.req('/rest/v1/rpc/delete_user_account','POST',{},u['token'])
