-- ==============================================================================
-- Sprint Health — Phase 9 R4.1: authoritative graph commits (put_training_graph_v3)
-- One transaction, rolled back. Local and disposable databases only.
-- ==============================================================================
begin;
\ir ../seed.sql

create or replace procedure set_test_auth(user_id uuid, user_role text default 'authenticated')
language plpgsql as $$
begin
    perform set_config('request.jwt.claim.sub', user_id::text, true);
    perform set_config('request.jwt.claim.role', user_role, true);
    perform set_config('role', user_role, true);
    if current_user <> user_role or exists (select 1 from pg_roles where rolname = current_user and (rolsuper or rolbypassrls)) then
        raise exception 'Invalid restricted test role';
    end if;
end;
$$;

create or replace function pg_temp.graph(stamp text, title text, expected integer default null, reps integer default 5) returns jsonb
language sql as $$
  select jsonb_build_object(
    'id','r4-routine-1','user_id','00000000-0000-0000-0000-000000000001','name',title,'description','',
    'target_muscles','','equipment','','difficulty','','estimated_minutes',30,'is_custom',true,
    'created_at','2026-11-28T08:00:00+00:00','updated_at',stamp,'graph_version',1,
    'exercises',jsonb_build_array(jsonb_build_object('id','r4-ex-1','routine_id','r4-routine-1',
      'user_id','00000000-0000-0000-0000-000000000001','exercise_catalog_id','squat','exercise_name','Squat',
      'display_order',0,'target_sets',3,'target_reps_or_duration','5','rest_seconds',90)),
    'sets',jsonb_build_array(jsonb_build_object('id','r4-set-1','routine_exercise_id','r4-ex-1',
      'user_id','00000000-0000-0000-0000-000000000001','set_number',1,'target_weight_grams',60000,
      'target_reps',reps,'target_duration_seconds',null))
  ) || case when expected is null then '{}'::jsonb else jsonb_build_object('expected_revision',expected) end
$$;
grant execute on function pg_temp.graph(text,text,integer,integer) to authenticated, anon;
create or replace function pg_temp.rev() returns integer language sql as $$ select revision from public.user_workout_routines where id='r4-routine-1' $$;
grant execute on function pg_temp.rev() to authenticated, anon;
create or replace function pg_temp.v3(g jsonb, m text) returns integer language sql as $$
  select (public.put_training_graph_v3('WORKOUT_ROUTINE', g, m)->>'revision')::integer $$;
grant execute on function pg_temp.v3(jsonb,text) to authenticated, anon;

call set_test_auth('00000000-0000-0000-0000-000000000001');

-- 1. New graph creation records revision 1 and a receipt.
do $$ begin
  if pg_temp.v3(pg_temp.graph('2026-11-28T09:00:00+00:00','A'), 'm-1') <> 1 then raise exception 'TEST 1 FAILED'; end if;
  if (select count(*) from sprint_private.graph_receipts where mutation_id = 'm-1') <> 1 then raise exception 'TEST 1 FAILED: receipt'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-1

-- 2. Idempotent replay (same id, same payload) returns the receipt, writes nothing.
do $$ declare r jsonb; begin
  r := public.put_training_graph_v3('WORKOUT_ROUTINE', pg_temp.graph('2026-11-28T09:00:00+00:00','A'), 'm-1');
  if (r->>'revision')::int <> 1 or (r->>'replayed')::boolean is not true or pg_temp.rev() <> 1 then raise exception 'TEST 2 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-2

-- 3. Create -> edit -> push without a pull: the returned revision is the expected one.
do $$ begin
  if pg_temp.v3(pg_temp.graph('2026-11-28T09:05:00+00:00','A2',1), 'm-2') <> 2 then raise exception 'TEST 3 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-3

-- 4. A device clock that is behind cannot cause a silent skip. Root and descendants are applied at server time.
do $$ begin
  if pg_temp.v3(pg_temp.graph('2020-01-01T00:00:00+00:00','A3',2,8), 'm-3') <> 3 then raise exception 'TEST 4 FAILED: revision'; end if;
  if (select name from public.user_workout_routines where id='r4-routine-1') <> 'A3'
     or (select target_reps from public.user_routine_sets where id='r4-set-1') <> 8
     or (select updated_at from public.user_routine_sets where id='r4-set-1') < now() - interval '1 minute' then
    raise exception 'TEST 4 FAILED: complete graph not applied at server time'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-4

-- 5. A genuine concurrent edit (stale expected revision) conflicts and changes nothing.
do $$ declare c boolean := false; begin
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T10:00:00+00:00','B',2), 'm-4');
  exception when unique_violation then c := true; end;
  if not c or pg_temp.rev() <> 3 or exists(select 1 from sprint_private.graph_receipts where mutation_id='m-4') then raise exception 'TEST 5 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-5

-- 6. A write to an existing graph without expected_revision conflicts. It is never a silent no-op.
do $$ declare c boolean := false; begin
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T07:00:00+00:00','old'), 'm-5');
  exception when unique_violation then c := true; end;
  if not c or (select name from public.user_workout_routines where id='r4-routine-1') <> 'A3' then raise exception 'TEST 6 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-6

-- 7. Graph completeness is preserved after revision bookkeeping.
do $$ begin
  if (select graph_version from public.user_workout_routines where id='r4-routine-1') <> 1 then raise exception 'TEST 7 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-7

-- 8. Same mutation id with a different payload is rejected.
do $$ declare c boolean := false; begin
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T09:05:00+00:00','tampered',1), 'm-2');
  exception when invalid_parameter_value then c := true; end;
  if not c or pg_temp.rev() <> 3 then raise exception 'TEST 8 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-8

-- 9. Interleaved historical replay returns the historical revision, not the current one.
do $$ declare r jsonb; begin
  r := public.put_training_graph_v3('WORKOUT_ROUTINE', pg_temp.graph('2026-11-28T09:05:00+00:00','A2',1), 'm-2');
  if (r->>'revision')::int <> 2 or (r->>'replayed')::boolean is not true or pg_temp.rev() <> 3 then raise exception 'TEST 9 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-9

-- 10. Direct writers cannot forge a revision. Any direct root write advances the server counter.
update public.user_workout_routines set revision = 999, estimated_minutes = 31, updated_at = clock_timestamp() where id = 'r4-routine-1';
do $$ begin
  if pg_temp.rev() <> 4 then raise exception 'TEST 10 FAILED: revision %', pg_temp.rev(); end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-10

-- 11. A direct child write with a future timestamp ("descendant ahead") advances the revision.
--     A stale authoritative writer conflicts. A current one applies the full graph at server time.
update public.user_routine_sets set target_reps = 12, updated_at = '2099-01-01T00:00:00+00:00' where id = 'r4-set-1';
do $$ declare c boolean := false; begin
  if pg_temp.rev() <> 5 then raise exception 'TEST 11 FAILED: child write did not advance revision (%)', pg_temp.rev(); end if;
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T11:00:00+00:00','C',4,9), 'm-6');
  exception when unique_violation then c := true; end;
  if not c then raise exception 'TEST 11 FAILED: stale writer accepted after direct child write'; end if;
  if pg_temp.v3(pg_temp.graph('2026-11-28T11:00:00+00:00','C',5,9), 'm-7') <> 6 then raise exception 'TEST 11 FAILED: current writer'; end if;
  if (select target_reps from public.user_routine_sets where id='r4-set-1') <> 9
     or (select updated_at from public.user_routine_sets where id='r4-set-1') > now() + interval '1 minute' then
    raise exception 'TEST 11 FAILED: descendant not committed at server time'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-11

-- 12. A pre-existing future root timestamp does not block an authoritative commit, and no future
--     time is written.
update public.user_workout_routines set updated_at = '2099-01-01T00:00:00+00:00' where id = 'r4-routine-1';
do $$ declare r integer := pg_temp.rev(); begin
  if pg_temp.v3(pg_temp.graph('2026-11-28T12:00:00+00:00','D',r), 'm-8') <> r + 1 then raise exception 'TEST 12 FAILED'; end if;
  if (select updated_at from public.user_workout_routines where id='r4-routine-1') > now() + interval '1 minute' then raise exception 'TEST 12 FAILED: future kept'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-12

-- 13. A silently skipped descendant write can never produce a receipt. The whole commit rolls back.
reset role;
create function pg_temp.skip_set_update() returns trigger language plpgsql as $$ begin return old; end $$;
create trigger zz_r41_skip before update on public.user_routine_sets for each row execute function pg_temp.skip_set_update();
call set_test_auth('00000000-0000-0000-0000-000000000001');
do $$ declare r integer := pg_temp.rev(); failed boolean := false; begin
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T13:00:00+00:00','E',r,11), 'm-9');
  exception when sqlstate 'SG001' then failed := true; end;
  if not failed or pg_temp.rev() <> r or exists(select 1 from sprint_private.graph_receipts where mutation_id='m-9')
     or (select name from public.user_workout_routines where id='r4-routine-1') <> 'D' then raise exception 'TEST 13 FAILED'; end if;
end $$;
reset role;
drop trigger zz_r41_skip on public.user_routine_sets;
call set_test_auth('00000000-0000-0000-0000-000000000001');
\echo PASS training_graph_revision_test.sql assertion-13

-- 14. Receipts are protected. Direct inserts are denied, and the definer helper refuses outside an
--     authoritative commit.
do $$ declare denied boolean := false; refused boolean := false; begin
  begin insert into sprint_private.graph_receipts(user_id,root_table,root_id,mutation_id,payload_sha256,revision)
        values ('00000000-0000-0000-0000-000000000001','user_workout_routines','r4-routine-1','forged',repeat('a',64),99);
  exception when insufficient_privilege then denied := true; end;
  begin perform sprint_private.record_graph_receipt('user_workout_routines','r4-routine-1','forged',repeat('a',64),pg_temp.rev());
  exception when insufficient_privilege then refused := true; end;
  if not denied or not refused then raise exception 'TEST 14 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-14

-- 15. Old clients: v1 remains callable. Its revision bookkeeping is overridden by the server counter.
do $$ declare r integer := pg_temp.rev(); begin
  perform public.put_training_graph('WORKOUT_ROUTINE', pg_temp.graph((clock_timestamp() + interval '1 second')::text,'v1',r));
  if (select name from public.user_workout_routines where id='r4-routine-1') <> 'v1' or pg_temp.rev() <= r then raise exception 'TEST 15 FAILED'; end if;
  if (select graph_version from public.user_workout_routines where id='r4-routine-1') <> 1 then raise exception 'TEST 15 FAILED: v1 completeness'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-15

-- 16. Another account cannot write, replay or read this graph's receipts.
call set_test_auth('00000000-0000-0000-0000-000000000002');
do $$ declare rejected boolean := false; begin
  begin perform public.put_training_graph_v3('WORKOUT_ROUTINE',
      pg_temp.graph('2026-11-28T15:00:00+00:00','evil',1) || '{"user_id":"00000000-0000-0000-0000-000000000002"}', 'm-1');
  exception when others then rejected := true; end;
  if not rejected then raise exception 'TEST 16 FAILED: foreign write accepted'; end if;
  if (select count(*) from sprint_private.graph_receipts) <> 0 then raise exception 'TEST 16 FAILED: receipts visible'; end if;
end $$;
call set_test_auth('00000000-0000-0000-0000-000000000001');
\echo PASS training_graph_revision_test.sql assertion-16

-- 17. A tombstoned descendant identity cannot be silently re-used.
do $$ declare r integer := pg_temp.rev(); c boolean := false; begin
  perform public.delete_sync_record('user_routine_sets','r4-set-1');
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T16:00:00+00:00','F',pg_temp.rev()), 'm-10');
  exception when check_violation then c := true; end;
  if not c then raise exception 'TEST 17 FAILED'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-17

-- 18. Graph deletion. A historical replay still returns its receipt, and a new mutation is rejected.
do $$ declare r jsonb; c boolean := false; begin
  perform public.delete_sync_record('user_workout_routines','r4-routine-1');
  r := public.put_training_graph_v3('WORKOUT_ROUTINE', pg_temp.graph('2026-11-28T09:00:00+00:00','A'), 'm-1');
  if (r->>'revision')::int <> 1 or (r->>'replayed')::boolean is not true then raise exception 'TEST 18 FAILED: replay'; end if;
  begin perform pg_temp.v3(pg_temp.graph('2026-11-28T17:00:00+00:00','G',pg_temp.rev()), 'm-11');
  exception when check_violation or unique_violation then c := true; end;
  if not c then raise exception 'TEST 18 FAILED: write to deleted graph'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-18

-- 19. Restricted roles: anon cannot execute v3. The superseded v2 no longer exists.
call set_test_auth('00000000-0000-0000-0000-000000000001', 'anon');
do $$ declare denied boolean := false; begin
  begin perform public.put_training_graph_v3('WORKOUT_ROUTINE', pg_temp.graph('2026-11-28T13:00:00+00:00','anon'), 'm-a');
  exception when insufficient_privilege then denied := true; end;
  if not denied then raise exception 'TEST 19 FAILED'; end if;
  if to_regprocedure('public.put_training_graph_v2(text,jsonb,text)') is not null then raise exception 'TEST 19 FAILED: v2 present'; end if;
end $$;
\echo PASS training_graph_revision_test.sql assertion-19

rollback;
