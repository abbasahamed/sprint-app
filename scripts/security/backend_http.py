#!/usr/bin/env python3
"""Local-only real Auth/REST acceptance probes. Never prints credentials or response bodies."""
import json, os, re, secrets, subprocess, time, urllib.request, urllib.error, uuid, base64, hashlib, hmac
BASE='http://127.0.0.1:54321'
assert 'project_id = "sprint-health"' in open('supabase/config.toml').read()
status=json.loads(subprocess.check_output(['supabase','status','-o','json'],stderr=subprocess.DEVNULL))
assert status.get('API_URL')==BASE, 'Unexpected local endpoint'
KEY=status['ANON_KEY']
passed=0

def check(name, condition):
    global passed
    if not condition: raise AssertionError(name)
    passed+=1; print('PASS HTTP-%03d %s'%(passed,name),flush=True)

def req(path,method='GET',body=None,token=None,headers=None):
    h={'apikey':KEY,'Content-Type':'application/json','Prefer':'return=representation'}
    if token: h['Authorization']='Bearer '+token
    h.update(headers or {})
    r=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),headers=h,method=method)
    try:
        with urllib.request.urlopen(r,timeout=20) as out: code,data=out.status,out.read()
    except urllib.error.HTTPError as out: code,data=out.code,out.read()
    try: data=json.loads(data)
    except (ValueError,TypeError): data=None
    return code,data

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args): return None

def account():
    email='security-'+uuid.uuid4().hex+'@sprint.local'; password=secrets.token_urlsafe(24)
    code,data=req('/auth/v1/signup','POST',{'email':email,'password':password})
    check('signup',code==200 and bool(data.get('id')))
    user=data['id']
    check('unconfirmed login rejected',req('/auth/v1/token?grant_type=password','POST',{'email':email,'password':password})[0]>=400)
    # Real Mailpit confirmation, not administrative confirmation.
    link=None
    for _ in range(40):
        listing=json.load(urllib.request.urlopen('http://127.0.0.1:54324/api/v1/messages',timeout=10))
        for m in listing.get('messages',[]):
            if any(t.get('Address')==email for t in m.get('To',[])):
                message=json.load(urllib.request.urlopen('http://127.0.0.1:54324/api/v1/message/'+m['ID'],timeout=10))
                text=message.get('HTML','')+' '+message.get('Text','')
                links=re.findall(r'https?://[^\s<>"\']+',text)
                link=next((x.replace('&amp;','&') for x in links if '/auth/v1/verify' in x),None)
        if link: break
        time.sleep(.25)
    check('Mailpit confirmation received',bool(link))
    assert urllib.parse.urlparse(link).hostname in ('127.0.0.1','localhost')
    try: urllib.request.build_opener(NoRedirect).open(link,timeout=10)
    except urllib.error.HTTPError as e: check('confirmation redirect',e.code in (302,303))
    code,data=req('/auth/v1/token?grant_type=password','POST',{'email':email,'password':password})
    check('confirmed password login',code==200 and bool(data.get('access_token')))
    token=data['access_token']; refresh=data['refresh_token']
    check('invalid password rejected',req('/auth/v1/token?grant_type=password','POST',{'email':email,'password':'incorrect'})[0]>=400)
    code,renew=req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':refresh})
    check('session refresh',code==200 and bool(renew.get('access_token')))
    return dict(id=user,token=renew['access_token'],refresh=renew['refresh_token'],email=email,password=password)

def rows(u):
    uid=u['id']; ids={t:str(uuid.uuid4()) for t in ['sg','hg','he','bw','ws','we','wset','r','re','rs']}
    common={'user_id':uid}
    def row(key,**kw):return dict(common,id=ids[key],**kw)
    return {
      'profiles':{'id':uid,'display_name':'Synthetic acceptance','preferred_units':'METRIC'},
      'user_step_goals':row('sg',target_steps=12001,effective_date='2026-11-15'),
      'user_hydration_goals':row('hg',target_ml=2501,effective_date='2026-11-15'),
      'user_hydration_entries':row('he',volume_ml=251,local_date='2026-11-15',timestamp_epoch_ms=1794700800000),
      'user_body_weight_entries':row('bw',weight_grams=72001,local_date='2026-11-15',timestamp_epoch_ms=1794700800000),
      'user_workout_sessions':row('ws',title='Synthetic',status='COMPLETED',start_time_epoch_ms=1794700800000,local_date='2026-11-15',time_zone_id='UTC'),
      'user_workout_exercises':row('we',session_id=ids['ws'],exercise_catalog_id='squat',exercise_name='Squat',display_order=0,measurement_type='REPS'),
      'user_workout_sets':row('wset',exercise_id=ids['we'],set_number=1,set_category='NORMAL'),
      'user_workout_routines':row('r',name='Synthetic routine'),
      'user_routine_exercises':row('re',routine_id=ids['r'],exercise_catalog_id='squat',exercise_name='Squat',display_order=0,target_sets=1,target_reps_or_duration='5',rest_seconds=60),
      'user_routine_sets':row('rs',routine_exercise_id=ids['re'],set_number=1)}

def run():
    A,B=account(),account()
    fixtures=[rows(A),rows(B)]
    for u, records in zip((A,B),fixtures):
        for table,row in records.items():
            if table=='profiles': check(table+' signup trigger',len(req('/rest/v1/'+table+'?id=eq.'+u['id'],token=u['token'])[1])==1)
            else: check(table+' own insert',req('/rest/v1/'+table,'POST',row,u['token'])[0] in (200,201))
    for own,other,ownrows,otherrows in [(A,B,*fixtures),(B,A,fixtures[1],fixtures[0])]:
        for table,row in ownrows.items():
            owner='id' if table=='profiles' else 'user_id'; path='/rest/v1/'+table
            foreign=otherrows[table]; target=path+'?id=eq.'+foreign['id']; mine=path+'?id=eq.'+row['id']
            before=req(target,token=other['token'])[1]
            check(table+' own read',len(req(mine,token=own['token'])[1])==1)
            check(table+' cross read',req(target,token=own['token'])[1]==[])
            check(table+' anonymous read',req(path)[1]==[])
            check(table+' cross update',req(target,'PATCH',{owner:other['id']},own['token'])[1]==[])
            check(table+' cross delete',req(target,'DELETE',token=own['token'])[1]==[])
            check(table+' foreign row unchanged',req(target,token=other['token'])[1]==before)
            check(table+' ownership mutation rejected',req(mine,'PATCH',{owner:other['id']},own['token'])[0]>=400)
            check(table+' primary-key collision rejected',req(mine,'PATCH',{'id':foreign['id']},own['token'])[0]>=400)
            check(table+' own update',req(mine,'PATCH',{owner:own['id']},own['token'])[0]==200)
            check(table+' own upsert',req(path+'?on_conflict=id','POST',row,own['token'],{'Prefer':'resolution=merge-duplicates,return=representation'})[0] in (200,201))
            bad=dict(row,id=foreign['id'])
            check(table+' colliding upsert rejected',req(path+'?on_conflict=id','POST',bad,own['token'],{'Prefer':'resolution=merge-duplicates'})[0]>=400)
    parents={'user_workout_exercises':'session_id','user_workout_sets':'exercise_id','user_routine_exercises':'routine_id','user_routine_sets':'routine_exercise_id'}
    for own, other, ownrows, otherrows in [(A,B,*fixtures),(B,A,fixtures[1],fixtures[0])]:
        for table,row in ownrows.items():
            path='/rest/v1/'+table
            if table!='profiles':
                missing=dict(row,id=str(uuid.uuid4())); missing.pop('user_id')
                check(table+' missing owner rejected',req(path,'POST',missing,own['token'])[0]>=400)
                conflicting=dict(row,id=str(uuid.uuid4()),user_id=other['id'])
                check(table+' conflicting insert owner rejected',req(path,'POST',conflicting,own['token'])[0]>=400)
            check(table+' anonymous insert rejected',req(path,'POST',dict(row,id=str(uuid.uuid4())))[0]>=400)
            if table in parents:
                key=parents[table]
                for parent in [otherrows[table][key],str(uuid.uuid4())]:
                    bad=dict(row,id=str(uuid.uuid4())); bad[key]=parent
                    check(table+' invalid parent insert rejected',req(path,'POST',bad,own['token'])[0]>=400)
                    check(table+' invalid parent update rejected',req(path+'?id=eq.'+row['id'],'PATCH',{key:parent},own['token'])[0]>=400)
                check(table+' original parent unchanged',req(path+'?id=eq.'+row['id'],token=own['token'])[1][0][key]==row[key])
    for token in ['invalid','a.b.c','eyJhbGciOiJub25lIn0.eyJyb2xlIjoiYXV0aGVudGljYXRlZCJ9.']:
        check('invalid JWT read denied',req('/rest/v1/profiles',token=token)[0]>=400)
    # Negative JWT fixtures: real issued claims, local signing key used only to
    # construct an expired restricted-user token. Never an admin/service-role request.
    env=json.loads(subprocess.check_output(['docker','inspect','supabase_auth_sprint-health']))[0]['Config']['Env']
    secret=next(x.split('=',1)[1] for x in env if x.startswith('GOTRUE_JWT_SECRET='))
    header,payload,signature=A['token'].split('.')
    def encode(data): return base64.urlsafe_b64encode(data).decode().rstrip('=')
    claims=json.loads(base64.urlsafe_b64decode(payload+'='*((-len(payload))%4)))
    claims['exp']=int(time.time())-120
    expired=header+'.'+encode(json.dumps(claims).encode())
    expired+='.'+encode(hmac.new(secret.encode(),expired.encode(),hashlib.sha256).digest())
    check('valid-signature expired JWT rejected',req('/rest/v1/profiles',token=expired)[0]>=400)
    invalid=A['token'][:-8]+'AAAAAAAA'
    check('invalid signature rejected',req('/rest/v1/profiles',token=invalid)[0]>=400)
    check('expired JWT cannot invoke deletion',req('/rest/v1/rpc/delete_user_account','POST',{},expired)[0]>=400)
    check('invalid JWT cannot invoke deletion',req('/rest/v1/rpc/delete_user_account','POST',{},invalid)[0]>=400)
    check('deletion cannot accept another account argument',req('/rest/v1/rpc/delete_user_account','POST',{'user_id':B['id']},A['token'])[0]>=400)
    # Delete A through the real authenticated RPC, then test the previously valid JWT.
    check('anonymous deletion denied',req('/rest/v1/rpc/delete_user_account','POST',{})[0]>=400)
    check('self deletion RPC',req('/rest/v1/rpc/delete_user_account','POST',{},A['token'])[0] in (200,204))
    for table in fixtures[0]:
        check(table+' deletion leaves no readable rows',req('/rest/v1/'+table,token=A['token'])[1]==[])
        check(table+' B survives deletion',len(req('/rest/v1/'+table,token=B['token'])[1])>=1)
    state_checks=0
    for table in ['auth.users','sync_deleted_ids']+list(fixtures[0]):
        owner='id' if table in ('auth.users','profiles') else 'user_id'
        table=table if table=='auth.users' else 'public.'+table
        query=f"select count(*) from {table} where {owner} = '{A['id']}'; select count(*) from {table} where {owner} = '{B['id']}';"
        counts=subprocess.check_output(['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-At','-v','ON_ERROR_STOP=1','-c',query],env=dict(os.environ,PGPASSWORD='postgres'),text=True).split()
        assert counts[0]=='0' and (int(counts[1])==0 if table.endswith('sync_deleted_ids') else int(counts[1])>=1), 'Administrative deletion state verification failed'
        state_checks+=2
    print('Administrative deletion state assertions passed=%d failed=0 skipped=0'%state_checks)
    check('repeated deletion rejected honestly',req('/rest/v1/rpc/delete_user_account','POST',{},A['token'])[0]>=400)
    check('deleted identity login rejected',req('/auth/v1/token?grant_type=password','POST',{'email':A['email'],'password':A['password']})[0]>=400)
    check('deleted refresh rejected',req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':A['refresh']})[0]>=400)
    check('deleted JWT cannot recreate data',req('/rest/v1/user_step_goals','POST',fixtures[0]['user_step_goals'],A['token'])[0]>=400)
    # Positive direct DELETE controls, children before parents.
    for table,row in reversed(list(fixtures[1].items())):
        path = '/rest/v1/'+table+'?id=eq.'+row['id']
        status, deleted = req(path, 'DELETE', token=B['token'])
        if table == 'profiles':
            check('profiles remain until account deletion', status == 200 and deleted == [] and len(req(path, token=B['token'])[1]) == 1)
        else:
            check(table+' own delete', status == 200)
    check('signout',req('/auth/v1/logout','POST',{},B['token'])[0] in (200,204))
    check('signed-out refresh rejected',req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':B['refresh']})[0]>=400)
    code,session=req('/auth/v1/token?grant_type=password','POST',{'email':B['email'],'password':B['password']})
    check('login after signout',code==200)
    B['token']=session['access_token']
    check('B deletion cleanup',req('/rest/v1/rpc/delete_user_account','POST',{},B['token'])[0] in (200,204))
    print('HTTP assertions passed=%d failed=0 skipped=0'%passed)

if __name__ == '__main__':
    run()
