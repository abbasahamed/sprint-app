#!/usr/bin/env python3
"""Real restricted REST sync-integrity matrix. No secrets or record bodies logged."""
import concurrent.futures, copy, uuid
import backend_http as h
A,B=h.account(),h.account()
start=h.passed
rows=h.rows(A)
fields={'user_step_goals':'target_steps','user_hydration_goals':'target_ml','user_hydration_entries':'volume_ml','user_body_weight_entries':'weight_grams','user_workout_sessions':'title','user_workout_exercises':'exercise_name','user_workout_sets':'reps','user_workout_routines':'name','user_routine_exercises':'exercise_name','user_routine_sets':'target_reps'}
for table,row in rows.items():
    if table=='profiles': continue
    row['updated_at']='2030-01-01T00:00:00Z'
    h.check(table+' initial upload',h.req('/rest/v1/'+table,'POST',row,A['token'])[0]==201)
for table,row in rows.items():
    if table=='profiles':continue
    path='/rest/v1/'+table
    before=h.req(path+'?id=eq.'+row['id'],token=A['token'])[1]
    code,_=h.req(path,'POST',[row,row],A['token'],{'Prefer':'resolution=merge-duplicates'})
    h.check(table+' duplicate-ID bulk request fails atomically',code>=400)
    h.check(table+' failed duplicate bulk leaves row unchanged',h.req(path+'?id=eq.'+row['id'],token=A['token'])[1]==before)
    valid=dict(row,id=str(uuid.uuid4())); foreign=dict(row,id=str(uuid.uuid4()),user_id=B['id'])
    code,_=h.req(path,'POST',[valid,foreign],A['token'])
    h.check(table+' mixed-owner bulk rejected',code>=400)
    h.check(table+' mixed-owner bulk has no partial commit',h.req(path+'?id=eq.'+valid['id'],token=A['token'])[1]==[])
for table,row in rows.items():
    if table=='profiles': continue
    path='/rest/v1/'+table
    field=fields[table]
    def payload(value,ts):
        r=dict(row,updated_at=ts); r[field]=value; return r
    def send(r): return h.req(path+'?on_conflict=id','POST',r,A['token'],{'Prefer':'resolution=merge-duplicates,return=representation'})[0]
    def read(): return h.req(path+'?id=eq.'+row['id'],token=A['token'])[1][0]
    numeric=field not in ('title','name','exercise_name')
    value=13001 if field=='target_steps' else 73001 if field=='weight_grams' else 12
    first=value if numeric else 'first'
    second=value+1 if numeric else 'second'
    latest=payload(first,'2031-01-01T00:00:00Z')
    h.check(table+' normal update',send(latest) in (200,201))
    h.check(table+' duplicate retry after lost response',send(latest) in (200,201) and read()[field]==first)
    h.check(table+' older arrival acknowledged',send(payload(second,'2030-01-01T00:00:00Z')) in (200,201))
    h.check(table+' older arrival cannot overwrite',read()[field]==first)
    h.check(table+' equal timestamp arrival wins',send(payload(second,'2031-01-01T00:00:00Z')) in (200,201) and read()[field]==second)
    candidates=[payload(first,'2032-01-01T00:00:00Z'),payload(second,'2033-01-01T00:00:00Z')]
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        codes=list(pool.map(send,candidates))
    h.check(table+' concurrent same-account clients',all(c in (200,201) for c in codes) and read()[field]==second)
# Delete children before roots so every family's update controls execute first.
for table,row in reversed(list(rows.items())):
    if table=='profiles': continue
    path='/rest/v1/'+table
    def send(r): return h.req(path+'?on_conflict=id','POST',r,A['token'],{'Prefer':'resolution=merge-duplicates,return=representation'})[0]
    def read(): return h.req(path+'?id=eq.'+row['id'],token=A['token'])[1][0]
    latest=dict(row,updated_at='2031-01-01T00:00:00Z')
    def payload(value,ts): return dict(row,updated_at=ts)
    first=1
    # Even an older logical deletion must win against a newer live update.
    tomb=dict(row,updated_at='2029-01-01T00:00:00Z',deleted_at='2034-01-01T00:00:00Z')
    h.check(table+' tombstone accepted',send(tomb) in (200,201) and read()['deleted_at'] is not None)
    h.check(table+' repeated tombstone',send(tomb) in (200,201) and read()['deleted_at'] is not None)
    h.check(table+' stale queued resurrection rejected',send(latest)>=400 and read()['deleted_at'] is not None)
    h.check(table+' future timestamp cannot resurrect ID',send(payload(first,'2099-01-01T00:00:00Z'))>=400 and read()['deleted_at'] is not None)
for table in ['user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries']:
    legacy='initial_onboarding_weight_'+uuid.uuid4().hex
    record=dict(rows[table],id=legacy)
    h.check(table+' existing opaque client ID upload',h.req('/rest/v1/'+table,'POST',record,A['token'])[0]==201)
    h.check(table+' opaque ID deletion',h.req('/rest/v1/rpc/delete_sync_record','POST',{'p_table':table,'p_id':legacy},A['token'])[0] in (200,204))
    h.check(table+' opaque ID resurrection blocked',h.req('/rest/v1/'+table,'POST',record,A['token'],{'Prefer':'resolution=merge-duplicates'})[0]>=400)
# Direct delete is logical while identity exists; account-root deletion remains physical.
for table,row in reversed(list(rows.items())):
    if table=='profiles': continue
    path='/rest/v1/'+table+'?id=eq.'+row['id']
    h.check(table+' direct DELETE retains marker',h.req(path,'DELETE',token=A['token'])[0]==200 and h.req(path,token=A['token'])[1][0]['deleted_at'] is not None)
unknown=str(uuid.uuid4())
for _ in range(2):
    h.check('sparse delete receipt before INSERT',h.req('/rest/v1/rpc/delete_sync_record','POST',{'p_table':'user_step_goals','p_id':unknown},A['token'])[0] in (200,204))
h.check('receipt prevents delayed original INSERT',h.req('/rest/v1/user_step_goals','POST',dict(rows['user_step_goals'],id=unknown),A['token'])[0]>=400)
h.check('own repeated receipt remains unique',len(h.req('/rest/v1/sync_deleted_ids?entity_id=eq.'+unknown,token=A['token'])[1])==1)
h.check('receipt select ownership',h.req('/rest/v1/sync_deleted_ids?entity_id=eq.'+unknown,token=B['token'])[1]==[])
h.check('receipt write restricted',h.req('/rest/v1/sync_deleted_ids','POST',{'user_id':A['id'],'entity_id':unknown,'entity_table':'user_step_goals'},A['token'])[0]>=400)
h.check('receipt anonymous access denied',h.req('/rest/v1/sync_deleted_ids')[0]>=400)
for method,body in [('PATCH',{'entity_id':str(uuid.uuid4())}),('DELETE',None)]:
    h.check('receipt mutation privilege denied '+method,h.req('/rest/v1/sync_deleted_ids?entity_id=eq.'+unknown,method,body,A['token'])[0]>=400)
# A new identity is the only intentional recreation path. Use a root with no deleted parent.
new=dict(rows['user_step_goals'],id=str(uuid.uuid4()))
h.check('intentional new-ID creation',h.req('/rest/v1/user_step_goals','POST',new,A['token'])[0]==201)
h.check('cross-account collision remains denied',h.req('/rest/v1/user_step_goals','POST',dict(new,user_id=B['id']),B['token'],{'Prefer':'resolution=merge-duplicates'})[0]>=400)
for u in [A,B]: h.check('account deletion still cascades',h.req('/rest/v1/rpc/delete_user_account','POST',{},u['token'])[0] in (200,204))
print('Sync integrity assertions passed=%d failed=0 skipped=0'%(h.passed-start))
