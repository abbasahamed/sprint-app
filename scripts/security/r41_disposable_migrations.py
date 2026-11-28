#!/usr/bin/env python3
"""R4.1 fresh-install and upgrade verification in disposable databases.

Creates throwaway databases (r41_fresh, r41_upgrade) in the *local* Postgres cluster, installs a
minimal auth stub, and applies the repository migrations. The existing `postgres` database is
never reset or modified. Prints only pass/fail markers, never data or credentials.
"""
import os, pathlib, subprocess, sys

root = pathlib.Path(__file__).resolve().parents[2]
assert 'project_id = "sprint-health"' in (root / 'supabase/config.toml').read_text()
env = dict(os.environ, PGPASSWORD='postgres')
base = ['psql', '-X', '-h', '127.0.0.1', '-p', '54322', '-U', 'postgres', '-v', 'ON_ERROR_STOP=1']
migrations = sorted((root / 'supabase/migrations').glob('*.sql'))
NEW = '20261128010000'
STUB = """
create schema if not exists auth;
create table if not exists auth.users (id uuid primary key, aud text, role text, email text,
  raw_app_meta_data jsonb, raw_user_meta_data jsonb, created_at timestamptz, updated_at timestamptz);
create or replace function auth.uid() returns uuid language sql stable as $$
  select nullif(coalesce(nullif(current_setting('request.jwt.claim.sub', true), ''),
                         (nullif(current_setting('request.jwt.claims', true), '')::jsonb ->> 'sub')), '')::uuid $$;
grant usage on schema auth to anon, authenticated;
grant execute on function auth.uid() to anon, authenticated;
grant usage on schema public to anon, authenticated;
alter default privileges in schema public grant select, insert, update, delete on tables to anon, authenticated;
alter default privileges in schema public grant execute on functions to anon, authenticated;
"""

def run(db, *args, text=None, check=True):
    r = subprocess.run(base + ['-d', db, *args], cwd=root, env=env, input=text, text=True, capture_output=True)
    if check and r.returncode != 0:
        print('FAIL', db, args[-1] if args else 'stdin', '(output suppressed)'); sys.exit(1)
    return r

def fresh_db(name):
    run('postgres', '-c', f'drop database if exists {name}')
    run('postgres', '-c', f'create database {name}')
    run(name, text=STUB)

def apply(db, files):
    for f in files: run(db, '-f', str(f))

def suites(db, label):
    for name, count in [('auth_rls_test.sql', 10), ('sync_rls_test.sql', 5), ('training_graph_revision_test.sql', 19)]:
        r = run(db, '-f', f'supabase/tests/{name}', check=False)
        passed = [l for l in r.stdout.splitlines() if l.startswith('PASS ' + name)]
        if r.returncode or len(passed) != count or 'ROLLBACK' not in r.stdout:
            print(f'FAIL {label} {name} assertions={len(passed)}/{count} exit={r.returncode}')
            print('\n'.join(l for l in r.stderr.splitlines() if 'ERROR' in l or 'FAILED' in l)[:600]); sys.exit(1)
        print(f'PASS {label} {name} {count}/{count}')

try:
    # Fresh install: every migration in order.
    fresh_db('r41_fresh'); apply('r41_fresh', migrations)
    print(f'PASS fresh install: {len(migrations)} migrations applied')
    suites('r41_fresh', 'fresh')

    # Upgrade: everything before R4.1, legacy and v2 data written, then R4.1 applied.
    fresh_db('r41_upgrade'); apply('r41_upgrade', [m for m in migrations if m.name.split('_')[0] < NEW])
    run('r41_upgrade', text="""
begin;
insert into auth.users(id,aud,role,email,created_at,updated_at) values
 ('00000000-0000-0000-0000-0000000000aa','authenticated','authenticated','upgrade@sprint.local',now(),now());
select set_config('request.jwt.claim.sub','00000000-0000-0000-0000-0000000000aa',true);
set local role authenticated;
select public.put_training_graph_v2('WORKOUT_ROUTINE', jsonb_build_object('id','up-r','user_id','00000000-0000-0000-0000-0000000000aa',
 'name','Before','description','','target_muscles','','equipment','','difficulty','','estimated_minutes',20,'is_custom',true,
 'created_at','2026-11-27T08:00:00Z','updated_at','2026-11-27T09:00:00Z','graph_version',1,
 'exercises',jsonb_build_array(jsonb_build_object('id','up-ex','routine_id','up-r','user_id','00000000-0000-0000-0000-0000000000aa',
   'exercise_catalog_id','squat','exercise_name','Squat','display_order',0,'target_sets',3,'target_reps_or_duration','5','rest_seconds',60)),
 'sets',jsonb_build_array(jsonb_build_object('id','up-set','routine_exercise_id','up-ex','user_id','00000000-0000-0000-0000-0000000000aa',
   'set_number',1,'target_weight_grams',50000,'target_reps',5,'target_duration_seconds',null))), 'legacy-m1');
insert into public.user_hydration_entries(id,user_id,volume_ml,local_date,timestamp_epoch_ms) values
 ('70000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-0000000000aa',300,'2026-11-27',1);
commit;""")
    apply('r41_upgrade', [m for m in migrations if m.name.split('_')[0] == NEW])
    r = run('r41_upgrade', '-Atc', """select (select count(*) from public.user_workout_routines where id='up-r' and name='Before' and revision=1 and graph_version=1)
      ||','||(select count(*) from public.user_routine_sets where id='up-set' and target_reps=5)
      ||','||(select count(*) from public.user_hydration_entries where volume_ml=300)
      ||','||(select count(*) from information_schema.columns where column_name='last_graph_mutation_id')
      ||','||coalesce(to_regprocedure('public.put_training_graph_v2(text,jsonb,text)')::text,'none')""")
    assert r.stdout.strip() == '1,1,1,0,none', 'upgrade preservation'
    print('PASS upgrade: legacy graph, children and scalar rows preserved; v2 and marker column removed')
    r = run('r41_upgrade', text="""
begin;
select set_config('request.jwt.claim.sub','00000000-0000-0000-0000-0000000000aa',true);
set local role authenticated;
do $$ declare r jsonb; begin
  r := public.put_training_graph_v3('WORKOUT_ROUTINE', jsonb_build_object('id','up-r','user_id','00000000-0000-0000-0000-0000000000aa',
   'name','After','description','','target_muscles','','equipment','','difficulty','','estimated_minutes',20,'is_custom',true,
   'created_at','2026-11-27T08:00:00Z','updated_at','2026-11-27T09:30:00Z','graph_version',1,'expected_revision',1,
   'exercises',jsonb_build_array(jsonb_build_object('id','up-ex','routine_id','up-r','user_id','00000000-0000-0000-0000-0000000000aa',
     'exercise_catalog_id','squat','exercise_name','Squat','display_order',0,'target_sets',3,'target_reps_or_duration','5','rest_seconds',60)),
   'sets',jsonb_build_array(jsonb_build_object('id','up-set','routine_exercise_id','up-ex','user_id','00000000-0000-0000-0000-0000000000aa',
     'set_number',1,'target_weight_grams',55000,'target_reps',5,'target_duration_seconds',null))), 'post-upgrade-m1');
  if (r->>'revision')::int <> 2 then raise exception 'upgrade v3 revision'; end if;
end $$;
commit;""")
    print('PASS upgrade: v3 commits on a pre-existing v2 graph with server revision 2')
    apply('r41_upgrade', [m for m in migrations if m.name.split('_')[0] > NEW])
    retained = run('r41_upgrade', '-Atc', """select count(*) from sprint_private.graph_receipts
        where root_id='up-r' and mutation_id='post-upgrade-m1' and revision=2""")
    assert retained.stdout.strip() == '1', 'Migration 15 must preserve migration 14 receipts'
    print('PASS migration 15 upgrade: existing v3 receipt and revision retained')
    suites('r41_upgrade', 'upgrade')
    print('R4.1 disposable migration verification passed')
finally:
    for name in ('r41_fresh', 'r41_upgrade'):
        run('postgres', '-c', f'drop database if exists {name}', check=False)
