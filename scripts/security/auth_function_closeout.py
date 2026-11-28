#!/usr/bin/env python3
"""Remaining real Auth, recovery and effective function-grant acceptance."""
import json,os,secrets,subprocess,time,urllib.request,urllib.error,urllib.parse
import backend_http as h
A=h.account(); start=h.passed
code,_=h.req('/auth/v1/signup','POST',{'email':A['email'],'password':secrets.token_urlsafe(24)})
h.check('duplicate confirmed signup has non-enumerating response',code in (200,422))
uid=A['id']; assert str(__import__('uuid').UUID(uid))==uid
count=subprocess.check_output(['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-At','-v','ON_ERROR_STOP=1','-c',f"select count(*) from auth.users where email=(select email from auth.users where id='{uid}');"],env=dict(os.environ,PGPASSWORD='postgres'),text=True).strip()
h.check('duplicate signup creates no second identity',count=='1')
code,session=h.req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':A['refresh']})
h.check('refresh rotation succeeds',code==200 and session.get('refresh_token')!=A['refresh'])
code,reused=h.req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':A['refresh']})
h.check('immediate refresh reuse supported grace interval',code==200 and bool(reused.get('access_token')))
A['token']=reused['access_token']
code,grandchild=h.req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':reused['refresh_token']})
h.check('second refresh generation',code==200 and grandchild.get('refresh_token')!=reused['refresh_token'])
reuse_started=time.monotonic()
environment=json.loads(subprocess.check_output(['docker','inspect','supabase_auth_sprint-health']))[0]['Config']['Env']
settings=dict(x.split('=',1) for x in environment if '=' in x)
interval=int(settings.get('GOTRUE_SECURITY_REFRESH_TOKEN_REUSE_INTERVAL','10'))
assert 0<=interval<=30, 'Unexpected local reuse interval; explicit bounded test required'
# Wait from the LAST completed rotation, not before network requests.
# Distinct generations above prove the ancestor is no longer the direct parent.
# This exercises a real configured expiry boundary, not an arbitrary race delay.
time.sleep(max(0,reuse_started+interval+2-time.monotonic()))
h.check('grandparent refresh reuse beyond grace denied',h.req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':A['refresh']})[0]>=400)
child_code,child_session=h.req('/auth/v1/token?grant_type=refresh_token','POST',{'refresh_token':grandchild['refresh_token']})
h.check('current child survives rejected ancestor in installed Auth',child_code==200 and bool(child_session.get('access_token')))
h.check('surviving child is a real authorized session',len(h.req('/rest/v1/profiles',token=child_session['access_token'])[1])==1)

h.check('recovery email request',h.req('/auth/v1/recover','POST',{'email':A['email']})[0] in (200,204))
link=None
for _ in range(40):
    messages=json.load(urllib.request.urlopen('http://127.0.0.1:54324/api/v1/messages',timeout=10))
    for m in messages.get('messages',[]):
        if any(t.get('Address')==A['email'] for t in m.get('To',[])):
            body=json.load(urllib.request.urlopen('http://127.0.0.1:54324/api/v1/message/'+m['ID'],timeout=10))
            links=__import__('re').findall(r'https?://[^\s<>"\']+',body.get('HTML','')+' '+body.get('Text',''))
            link=next((x.replace('&amp;','&') for x in links if '/auth/v1/verify' in x and 'recovery' in x),link)
    if link:break
    time.sleep(.1)
h.check('actual Mailpit recovery link',bool(link))
assert urllib.parse.urlparse(link).hostname in ('localhost','127.0.0.1')
try: response=urllib.request.build_opener(h.NoRedirect).open(link,timeout=10); location=response.headers.get('Location','')
except urllib.error.HTTPError as e:
    h.check('recovery verification redirect',e.code in (302,303)); location=e.headers.get('Location','')
fragment=urllib.parse.parse_qs(urllib.parse.urlparse(location).fragment)
recovery=fragment.get('access_token',[''])[0]
h.check('recovery session issued',bool(recovery))
new_password=secrets.token_urlsafe(24)
h.check('actual password reset',h.req('/auth/v1/user','PUT',{'password':new_password},recovery)[0]==200)
h.check('previous password rejected after recovery',h.req('/auth/v1/token?grant_type=password','POST',{'email':A['email'],'password':A['password']})[0]>=400)
code,current=h.req('/auth/v1/token?grant_type=password','POST',{'email':A['email'],'password':new_password})
h.check('new password authenticates',code==200); A['token']=current['access_token']
for name in ['handle_new_user','guard_sync_record','sync_delete_record','cascade_sync_tombstone','record_sync_deletion','reject_deleted_insert']:
    for token in [None,A['token']]:h.check(name+' cannot be invoked as RPC',h.req('/rest/v1/rpc/'+name,'POST',{},token)[0]>=400)
for body in [{'p_table':'auth.users','p_id':uid},{'p_table':'user_step_goals;delete from auth.users','p_id':uid},{'p_table':'user_step_goals','p_id':''}]:
    h.check('deletion RPC validates identifier arguments',h.req('/rest/v1/rpc/delete_sync_record','POST',body,A['token'])[0]>=400)
h.check('deletion RPC anonymous denied',h.req('/rest/v1/rpc/delete_sync_record','POST',{'p_table':'user_step_goals','p_id':uid})[0]>=400)
query="""select json_agg(json_build_object('name',p.proname,'owner',pg_get_userbyid(p.proowner),'definer',p.prosecdef,'config',p.proconfig,'anon',has_function_privilege('anon',p.oid,'execute'),'authenticated',has_function_privilege('authenticated',p.oid,'execute'),'public',exists(select 1 from aclexplode(coalesce(p.proacl,acldefault('f',p.proowner))) a where a.grantee=0 and a.privilege_type='EXECUTE'))) from pg_proc p join pg_namespace n on n.oid=p.pronamespace where n.nspname='public' and p.proname in ('handle_new_user','delete_user_account','guard_sync_record','sync_delete_record','cascade_sync_tombstone','record_sync_deletion','reject_deleted_insert','delete_sync_record');"""
objects=json.loads(subprocess.check_output(['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-At','-v','ON_ERROR_STOP=1','-c',query],env=dict(os.environ,PGPASSWORD='postgres'),text=True))
h.check('all security functions inventoried',len(objects)==8)
for obj in objects:
    h.check(obj['name']+' effective execution grants',obj['owner']=='postgres' and obj['definer']==(obj['name'] not in ('guard_sync_record','cascade_sync_tombstone','reject_deleted_insert')) and not obj['public'] and not obj['anon'] and obj['authenticated']==(obj['name'] in ('delete_user_account','delete_sync_record')))
    h.check(obj['name']+' explicit search path',obj['config']==['search_path='+('public, pg_temp' if obj['name']=='handle_new_user' else 'pg_catalog')])
h.check('recovered account cleanup',h.req('/rest/v1/rpc/delete_user_account','POST',{},A['token'])[0] in (200,204))
h.check('deleted identity cannot invoke record deletion',h.req('/rest/v1/rpc/delete_sync_record','POST',{'p_table':'user_step_goals','p_id':uid},A['token'])[0]>=400)
print('Auth/function closeout assertions passed=%d failed=0 skipped=0'%(h.passed-start))
