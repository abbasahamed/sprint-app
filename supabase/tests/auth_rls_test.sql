-- ==============================================================================
-- Sprint Health — Backend Row Level Security (RLS) Verification Test Suite
-- ==============================================================================

-- Test Environment Setup:
-- Role: authenticated / anon
-- User A ID: '00000000-0000-0000-0000-000000000001'
-- User B ID: '00000000-0000-0000-0000-000000000002'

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

-- Setup initial test records
insert into public.profiles (id, display_name, preferred_units, onboarding_completed)
values 
    ('00000000-0000-0000-0000-000000000001', 'User A', 'METRIC', false),
    ('00000000-0000-0000-0000-000000000002', 'User B', 'IMPERIAL', false)
on conflict (id) do nothing;

-- ------------------------------------------------------------------------------
-- TEST 1: User A can access own profile
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.profiles where id = '00000000-0000-0000-0000-000000000001';
    if rec_count <> 1 then
        raise exception 'TEST 1 FAILED: User A should see exactly 1 profile for User A (got %)', rec_count;
    end if;
end;
$$;
\echo PASS auth_rls_test.sql assertion-1


-- ------------------------------------------------------------------------------
-- TEST 2: User B can access own profile
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000002');

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.profiles where id = '00000000-0000-0000-0000-000000000002';
    if rec_count <> 1 then
        raise exception 'TEST 2 FAILED: User B should see exactly 1 profile for User B (got %)', rec_count;
    end if;
end;
$$;
\echo PASS auth_rls_test.sql assertion-2


-- ------------------------------------------------------------------------------
-- TEST 3: User A cannot read User B's private records
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.profiles where id = '00000000-0000-0000-0000-000000000002';
    if rec_count <> 0 then
        raise exception 'TEST 3 FAILED: User A was able to read User B profile (got %)', rec_count;
    end if;
end;
$$;
\echo PASS auth_rls_test.sql assertion-3


-- ------------------------------------------------------------------------------
-- TEST 4: User A cannot update or delete User B's records
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

do $$
declare
    rows_updated integer;
    rows_deleted integer;
begin
    update public.profiles set display_name = 'Hacked by A' where id = '00000000-0000-0000-0000-000000000002';
    get diagnostics rows_updated = row_count;
    if rows_updated <> 0 then
        raise exception 'TEST 4 FAILED: User A updated User B profile (updated %)', rows_updated;
    end if;

    delete from public.profiles where id = '00000000-0000-0000-0000-000000000002';
    get diagnostics rows_deleted = row_count;
    if rows_deleted <> 0 then
        raise exception 'TEST 4 FAILED: User A deleted User B profile (deleted %)', rows_deleted;
    end if;
end;
$$;
\echo PASS auth_rls_test.sql assertion-4


-- ------------------------------------------------------------------------------
-- TEST 5: User A cannot insert records owned by User B
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

do $$
begin
    begin
        insert into public.profiles (id, display_name, preferred_units)
        values ('00000000-0000-0000-0000-000000000002', 'Malicious Insert', 'METRIC');
        raise exception 'TEST 5 FAILED: Insert of User B profile by User A should have been blocked';
    exception
        when insufficient_privilege then
            -- Expected RLS policy rejection
            null;
    end;
end;
$$;
\echo PASS auth_rls_test.sql assertion-5


-- ------------------------------------------------------------------------------
-- TEST 6: User A cannot change ownership of their existing record
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

do $$
begin
    begin
        update public.profiles set id = '00000000-0000-0000-0000-000000000002'
        where id = '00000000-0000-0000-0000-000000000001';
        raise exception 'TEST 6 FAILED: Ownership transfer update should have been blocked';
    exception
        when insufficient_privilege then
            -- Expected RLS policy rejection
            null;
    end;
end;
$$;
\echo PASS auth_rls_test.sql assertion-6


-- ------------------------------------------------------------------------------
-- TEST 7: Anonymous clients cannot access protected data
-- ------------------------------------------------------------------------------
call set_test_auth(null, 'anon');

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.profiles;
    if rec_count <> 0 then
        raise exception 'TEST 7 FAILED: Anonymous client was able to see % profile rows', rec_count;
    end if;
end;
$$;
\echo PASS auth_rls_test.sql assertion-7


-- ------------------------------------------------------------------------------
-- TEST 8: Child records cannot reference unauthorized parents
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

insert into public.user_workout_sessions (id, user_id, title, status, start_time_epoch_ms, local_date, time_zone_id)
values ('session_a_1', '00000000-0000-0000-0000-000000000001', 'User A Leg Day', 'COMPLETED', 1700000000000, '2024-11-13', 'UTC');

-- User B attempts to attach an exercise to User A's workout session
call set_test_auth('00000000-0000-0000-0000-000000000002');

do $$
begin
    begin
        insert into public.user_workout_exercises (id, session_id, user_id, exercise_catalog_id, exercise_name, display_order, measurement_type)
        values ('ex_b_tamper', 'session_a_1', '00000000-0000-0000-0000-000000000002', 'squat', 'Squat', 1, 'REPS');
        raise exception 'TEST 8 FAILED: Child record injection into unauthorized parent session should have been blocked';
    exception
        when insufficient_privilege or foreign_key_violation then
            -- Expected RLS rejection
            null;
    end;
end;
$$;
\echo PASS auth_rls_test.sql assertion-8


-- ------------------------------------------------------------------------------
-- TEST 9: Account profile creation is idempotent
-- ------------------------------------------------------------------------------
call set_test_auth('00000000-0000-0000-0000-000000000001');

do $$
begin
    insert into public.profiles (id, display_name, preferred_units, onboarding_completed)
    values ('00000000-0000-0000-0000-000000000001', 'User A Duplicate', 'METRIC', false)
    on conflict (id) do nothing;
end;
$$;
\echo PASS auth_rls_test.sql assertion-9


-- ------------------------------------------------------------------------------
-- TEST 10: Invalid or expired authentication cannot access protected data
-- ------------------------------------------------------------------------------
select set_config('request.jwt.claim.sub', '', true);
select set_config('request.jwt.claim.role', '', true);
set local role anon;

do $$
declare
    rec_count integer;
begin
    select count(*) into rec_count from public.profiles;
    if rec_count <> 0 then
        raise exception 'TEST 10 FAILED: Expired or empty credentials accessed % profiles', rec_count;
    end if;
end;
$$;
\echo PASS auth_rls_test.sql assertion-10


rollback;

