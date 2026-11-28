-- ==============================================================================
-- Sprint Health — Phase 4 Package 3: Sync RLS & Deletion Authorization Test Suite
-- ==============================================================================

begin;
\ir ../seed.sql

-- Helper to set simulated Supabase auth context
create or replace procedure set_test_auth(user_id uuid, user_role text default 'authenticated')
language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', user_id::text, true);
    perform set_config('request.jwt.claim.role', user_role, true);
    perform set_config('role', user_role, true);
    if current_user <> user_role or exists (select 1 from pg_roles where rolname = current_user and (rolsuper or rolbypassrls)) then
        raise exception 'Invalid restricted test role';
    end if;
    if auth.uid() is distinct from user_id then
        raise exception 'Invalid test identity claims';
    end if;
end;
$$;

-- ------------------------------------------------------------------------------
-- TEST 1: User A can insert and manage their own hydration goals
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

insert into public.user_hydration_goals (id, user_id, target_ml, effective_date)
values ('10000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001', 2500, '2026-11-15');

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.user_hydration_goals where user_id = '00000000-0000-0000-0000-000000000001';
    if rec_count <> 1 then
        raise exception 'TEST 1 FAILED: User A should see their hydration goal';
    end if;
end;
$$;
\echo PASS sync_rls_test.sql assertion-1


-- ------------------------------------------------------------------------------
-- TEST 2: User B cannot read User A's hydration goals
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000002');

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.user_hydration_goals where id = '10000000-0000-0000-0000-000000000001';
    if rec_count <> 0 then
        raise exception 'TEST 2 FAILED: User B should not see User A hydration goal';
    end if;
end;
$$;
\echo PASS sync_rls_test.sql assertion-2


-- ------------------------------------------------------------------------------
-- TEST 3: User A can create custom workout routine and child exercises/sets
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

insert into public.user_workout_routines (id, user_id, name, target_muscles, equipment, difficulty, estimated_minutes)
values ('routine-user-a-1', '00000000-0000-0000-0000-000000000001', 'Hypertrophy Upper', 'Chest, Back', 'Barbell', 'Intermediate', 45);

insert into public.user_routine_exercises (id, routine_id, user_id, exercise_catalog_id, exercise_name, display_order, target_sets, target_reps_or_duration, rest_seconds)
values ('re-1', 'routine-user-a-1', '00000000-0000-0000-0000-000000000001', 'bench_press', 'Bench Press', 0, 3, '8-10', 90);

insert into public.user_routine_sets (id, routine_exercise_id, user_id, set_number, target_weight_grams, target_reps)
values ('rs-1', 're-1', '00000000-0000-0000-0000-000000000001', 1, 80000, 10);

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.user_routine_sets where id = 'rs-1';
    if rec_count <> 1 then
        raise exception 'TEST 3 FAILED: Routine child set should be visible to User A';
    end if;
end;
$$;
\echo PASS sync_rls_test.sql assertion-3


-- ------------------------------------------------------------------------------
-- TEST 4: User B cannot insert child routine exercise into User A routine
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000002');

do $$
begin
    begin
        insert into public.user_routine_exercises (id, routine_id, user_id, exercise_catalog_id, exercise_name, display_order, target_sets, target_reps_or_duration, rest_seconds)
        values ('re-b-hack', 'routine-user-a-1', '00000000-0000-0000-0000-000000000002', 'pull_up', 'Pull Up', 1, 3, '10', 60);
        raise exception 'TEST 4 FAILED: Cross-user child routine insert should have been rejected by RLS';
    exception
        when insufficient_privilege or foreign_key_violation then
            -- Expected failure
            null;
    end;
end;
$$;
\echo PASS sync_rls_test.sql assertion-4


-- ------------------------------------------------------------------------------
-- TEST 5: User can soft-delete workout session via deleted_at timestamp
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

insert into public.user_workout_sessions (id, user_id, title, status, start_time_epoch_ms, elapsed_seconds, local_date, time_zone_id)
values ('ws-sync-1', '00000000-0000-0000-0000-000000000001', 'Push Day', 'COMPLETED', 1700000000000, 3600, '2026-11-15', 'UTC');

update public.user_workout_sessions
set deleted_at = now()
where id = 'ws-sync-1';

do $$
declare
    del_ts timestamptz;
begin
    select deleted_at into del_ts from public.user_workout_sessions where id = 'ws-sync-1';
    if del_ts is null then
        raise exception 'TEST 5 FAILED: deleted_at should be populated upon soft-deletion';
    end if;
end;
$$;
\echo PASS sync_rls_test.sql assertion-5


rollback;
