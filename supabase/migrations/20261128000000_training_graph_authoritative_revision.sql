-- Phase 9 R4 / F-09: authoritative committed training-graph revision.
--
-- Additive only. put_training_graph (v1) is unchanged, so deployed clients keep working.
-- New clients call put_training_graph_v2, which:
--   1. Runs v1 unchanged in the same transaction: validation, RLS, ownership, tombstones,
--      expected_revision conflict detection, and complete-graph membership.
--   2. Always advances the revision when a write to an existing graph is applied. v1 leaves it
--      unchanged when the client clock is behind, so later stale writers would not conflict.
--      A revision-validated write is ordered just after the stored updated_at. Otherwise
--      guard_sync_record would silently discard a slow-clock device's validated edit (F-17).
--   3. Treats a replay of the same client mutation id as idempotent: it returns the committed
--      revision without writing again. This covers a lost response followed by a retry.
--   4. Raises a conflict instead of silently ignoring a stale snapshot. v1 returns without
--      writing, and the old client acknowledged that.
--   5. Returns the committed revision. Clients store it and never compute expected+1.
-- Rollback: drop function public.put_training_graph_v2(text,jsonb,text). Clients then fall back
-- to v1 and treat the revision as unknown. The nullable column can be kept or dropped.
-- Deployment order: apply this migration before shipping the client that calls v2.

alter table public.user_workout_sessions add column if not exists last_graph_mutation_id text;
alter table public.user_workout_routines add column if not exists last_graph_mutation_id text;

create function public.put_training_graph_v2(p_kind text, p_graph jsonb, p_mutation_id text default null)
returns integer
language plpgsql security invoker set search_path = pg_catalog as $$
declare
  caller uuid := auth.uid();
  rt text;
  rid text := p_graph->>'id';
  before_rev integer; before_mut text; before_tuple text; before_stamp timestamptz; graph jsonb := p_graph;
  after_rev integer; after_tuple text;
  new_rev integer;
begin
  if caller is null then raise exception 'Authentication required' using errcode = '28000'; end if;
  if p_kind = 'WORKOUT_SESSION' then rt := 'user_workout_sessions';
  elsif p_kind = 'WORKOUT_ROUTINE' then rt := 'user_workout_routines';
  else raise exception 'Unsupported training family' using errcode = '22023'; end if;
  if rid is null or length(rid) not between 1 and 512 then raise exception 'Invalid training graph' using errcode = '22023'; end if;
  if p_mutation_id is not null and length(p_mutation_id) not between 1 and 128 then
    raise exception 'Invalid mutation identity' using errcode = '22023'; end if;

  -- Same lock key as v1 (re-entrant within this transaction).
  perform pg_advisory_xact_lock(hashtextextended(caller::text || ':' || rt || ':' || rid, 0));
  execute format('select revision, last_graph_mutation_id, ctid::text, updated_at from public.%I where id = $1 and user_id = $2 for update', rt)
    into before_rev, before_mut, before_tuple, before_stamp using rid, caller;

  if before_rev is not null and p_mutation_id is not null and before_mut = p_mutation_id then
    return before_rev; -- idempotent replay of an already committed mutation
  end if;

  -- A write validated against the current revision is ordered strictly after the stored version.
  -- Without this, guard_sync_record silently drops root and child rows from a device whose clock
  -- is behind (F-17). The successor is derived from the server-stored timestamp, never from a
  -- client-supplied future value. Unvalidated writes keep v1 timestamp semantics.
  if before_rev is not null and graph ? 'expected_revision' and (graph->>'expected_revision')::integer = before_rev
     and (graph->>'updated_at')::timestamptz <= before_stamp then
    graph := jsonb_set(graph, '{updated_at}', to_jsonb(before_stamp + interval '1 microsecond'));
  end if;

  perform public.put_training_graph(p_kind, graph);

  execute format('select revision, ctid::text from public.%I where id = $1 and user_id = $2', rt)
    into after_rev, after_tuple using rid, caller;
  if after_rev is null then raise exception 'Training graph not committed' using errcode = 'P0002'; end if;

  -- Every applied UPDATE writes a new tuple version (new ctid); an unchanged ctid means v1 skipped the write.
  if before_rev is not null and after_tuple is not distinct from before_tuple then
    raise exception 'Training graph conflict: stale snapshot, current revision %', before_rev using errcode = '23505';
  end if;

  new_rev := case when before_rev is null then 1 else greatest(after_rev, before_rev + 1) end;
  -- The first update resets graph_version through invalidate_training_graph, and the second
  -- restores it. updated_at is untouched, so guard_sync_record accepts both.
  execute format('update public.%I set revision = $3, last_graph_mutation_id = $4 where id = $1 and user_id = $2', rt)
    using rid, caller, new_rev, p_mutation_id;
  execute format('update public.%I set graph_version = 1 where id = $1 and user_id = $2', rt) using rid, caller;
  return new_rev;
end $$;

revoke all on function public.put_training_graph_v2(text, jsonb, text) from public, anon, authenticated;
grant execute on function public.put_training_graph_v2(text, jsonb, text) to authenticated;
