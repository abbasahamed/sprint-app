#!/usr/bin/env python3
"""Explicit disposable regression: actual legacy schema/data -> current migrations."""
import os,pathlib,subprocess,sys
assert sys.argv[1:]==['--disposable-local']
root=pathlib.Path(__file__).resolve().parents[2]
assert 'project_id = "sprint-health"' in (root/'supabase/config.toml').read_text()
assert subprocess.check_output(['docker','inspect','--format','{{.Name}}','supabase_db_sprint-health'],text=True).strip()=='/supabase_db_sprint-health'
env=dict(os.environ,PGPASSWORD='postgres',SUPABASE_ENV='development')
psql=['psql','-X','-h','127.0.0.1','-p','54322','-U','postgres','-d','postgres','-v','ON_ERROR_STOP=1']
assert subprocess.check_output(psql+['-Atc',"select count(*) from auth.users where email is null or email not like '%@sprint.local'"],env=env,text=True).strip()=='0'
def cli(args):
    r=subprocess.run(['supabase',*args],cwd=root,env=env,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
    assert r.returncode==0,'Local migration operation failed; credential-bearing output suppressed'
def sql(text):
    r=subprocess.run(psql,cwd=root,env=env,input=text,text=True,capture_output=True)
    assert r.returncode==0,'Upgrade regression SQL assertion failed; record output suppressed'
cli(['db','reset','--local','--version','20261115030000','--network-id','sprint-health-loopback'])
sql("""begin;
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',true);
do $$ begin if current_user<>'authenticated' or auth.uid()<>'00000000-0000-0000-0000-000000000001'::uuid then raise exception 'Wrong test role'; end if; end $$;
insert into public.user_body_weight_entries(id,user_id,weight_grams,local_date,timestamp_epoch_ms)
values('60000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000001',72000,'2026-11-15',0);
insert into public.user_workout_sessions(id,user_id,title,status,start_time_epoch_ms,local_date,time_zone_id,deleted_at)
values('upgrade-parent','00000000-0000-0000-0000-000000000001','Preserved payload','COMPLETED',0,'2026-11-15','UTC',now());
insert into public.user_workout_exercises(id,session_id,user_id,exercise_catalog_id,exercise_name,display_order,measurement_type)
values('upgrade-child','upgrade-parent','00000000-0000-0000-0000-000000000001','squat','Preserved exercise',0,'REPS');
insert into public.user_workout_sets(id,exercise_id,user_id,set_number,set_category)
values('upgrade-set','upgrade-child','00000000-0000-0000-0000-000000000001',1,'NORMAL');
commit;""")
# Preserve a legitimate complete legacy graph as well as old deletion intent.
sql("""begin;
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',true);
insert into public.user_workout_sessions(id,user_id,title,status,start_time_epoch_ms,elapsed_seconds,local_date,time_zone_id)
values('upgrade-live','00000000-0000-0000-0000-000000000001','Historical detail','COMPLETED',1000,123,'2026-11-15','UTC');
insert into public.user_workout_exercises(id,session_id,user_id,exercise_catalog_id,exercise_name,display_order,measurement_type)
values('upgrade-live-ex','upgrade-live','00000000-0000-0000-0000-000000000001','old-catalog','Historical name',2,'WEIGHT_AND_REPS');
insert into public.user_workout_sets(id,exercise_id,user_id,set_number,set_category,weight_grams,reps,is_completed)
values('upgrade-live-set','upgrade-live-ex','00000000-0000-0000-0000-000000000001',3,'DROPSET',74551,7,true);
insert into public.user_workout_routines(id,user_id,name) values('upgrade-routine','00000000-0000-0000-0000-000000000001','Historical routine');
insert into public.user_routine_exercises(id,routine_id,user_id,exercise_catalog_id,exercise_name,display_order,target_sets,target_reps_or_duration,rest_seconds)
values('upgrade-routine-ex','upgrade-routine','00000000-0000-0000-0000-000000000001','old-catalog','Historical planned exercise',2,1,'7 reps',73);
insert into public.user_routine_sets(id,routine_exercise_id,user_id,set_number,target_weight_grams,target_reps,target_duration_seconds)
values('upgrade-routine-set','upgrade-routine-ex','00000000-0000-0000-0000-000000000001',3,74551,7,12);
commit;""")
# Installed CLI 3.1 explicitly documents migration up as local by default.
# No --remote, linked, URL or ref arguments are ever accepted by this script.
cli(['migration','up','--network-id','sprint-health-loopback'])
sql("""begin;
do $$ begin
if not exists(select 1 from public.user_body_weight_entries where id='60000000-0000-0000-0000-000000000001' and weight_grams=72000) then raise exception 'UUID/value changed'; end if;
if not exists(select 1 from public.user_workout_exercises where id='upgrade-child' and exercise_name='Preserved exercise' and deleted_at is not null) then raise exception 'Child tombstone/payload failed'; end if;
if not exists(select 1 from public.user_workout_sets where id='upgrade-set' and deleted_at is not null) then raise exception 'Grandchild tombstone failed'; end if;
if (select count(*) from public.sync_deleted_ids where entity_id in ('upgrade-parent','upgrade-child','upgrade-set'))<>3 then raise exception 'Missing receipts'; end if;
end $$;
rollback;""")
sql("""begin;
set local role authenticated;
select set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000001',true);
do $$ declare graph jsonb; begin
if not exists(select from public.user_workout_sessions where id='upgrade-live' and graph_version=0 and elapsed_seconds=123) then raise exception 'Legacy root completeness changed'; end if;
if not exists(select from public.user_workout_exercises where id='upgrade-live-ex' and exercise_name='Historical name' and display_order=2) then raise exception 'Legacy exercise changed'; end if;
if not exists(select from public.user_workout_sets where id='upgrade-live-set' and weight_grams=74551 and reps=7 and rpe is null) then raise exception 'Legacy set changed'; end if;
graph:=public.get_training_graph('WORKOUT_SESSION','upgrade-live');
perform public.put_training_graph('WORKOUT_SESSION',jsonb_set(graph,'{graph_version}','1'::jsonb));
if not exists(select from public.user_workout_sessions where id='upgrade-live' and graph_version=1) then raise exception 'Graph backfill failed'; end if;
if not exists(select from public.user_workout_routines where id='upgrade-routine' and graph_version=0 and name='Historical routine') then raise exception 'Legacy routine changed'; end if;
if not exists(select from public.user_routine_exercises where id='upgrade-routine-ex' and display_order=2 and rest_seconds=73) then raise exception 'Legacy routine exercise changed'; end if;
if not exists(select from public.user_routine_sets where id='upgrade-routine-set' and target_weight_grams=74551 and target_reps=7 and target_duration_seconds=12) then raise exception 'Legacy routine targets changed'; end if;
graph:=public.get_training_graph('WORKOUT_ROUTINE','upgrade-routine');
perform public.put_training_graph('WORKOUT_ROUTINE',jsonb_set(graph,'{graph_version}','1'::jsonb));
if not exists(select from public.user_workout_routines where id='upgrade-routine' and graph_version=1) then raise exception 'Routine backfill failed'; end if;
end $$;
rollback;""")
print('Legacy schema upgrade assertions passed=13 failed=0 skipped=0')
