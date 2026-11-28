-- Phase 9 R4.1 (B2–B4, F-17 graph paths): authoritative, receipt-backed training-graph commits.
--
-- Supersedes put_training_graph_v2 (20261128000000). That migration was applied only to local
-- environments and never shipped to a client build that relied on it.
--
-- Contract (put_training_graph_v3):
--   * The mutation identity is owner-bound: (auth.uid(), root table, client mutation id).
--   * Idempotency is payload-bound. A replay with the same id and the same SHA-256 of the exact
--     payload returns the historical receipt. The same id with a different payload is rejected (22023).
--   * A receipt says "this mutation was committed as revision R". It does not say the graph is
--     still unchanged. Current state comes from the root revision and pull.
--   * A write to an existing graph must carry expected_revision equal to the current server
--     revision (23505 otherwise). New graphs are created at revision 1.
--   * Writes to tombstoned or receipt-deleted descendants are rejected before writing (23514).
--   * After the write, the committed live graph (root, exercises, sets; material columns only)
--     is compared with the intended canonical graph. Any skipped or partial row aborts the whole
--     transaction (SG001), and no receipt is issued.
--   * During an authoritative commit, every written graph row gets updated_at = clock_timestamp().
--     The server owns the ordering, so a device clock that is behind, ahead or already in the
--     future cannot silently skip descendants. No future time is invented.
-- Revision protection, applying to every writer:
--   * Root revision is server-owned. Outside put_training_graph_v3, any root insert gets
--     revision 1, and any root update advances it by one. That includes child changes, which
--     touch the root through invalidate_training_graph, plus legacy v1 calls and direct REST
--     writes. Direct writers therefore cannot forge revisions, and their changes make stale
--     authoritative writers conflict instead of being silently overwritten.
--   * Receipts live in the non-exposed schema sprint_private. Authenticated users can only read
--     their own receipts through v3. Only the definer helper writes them, and only inside a v3
--     transaction and only for the root's current committed revision.
-- Retention: receipts are kept for the account's lifetime. They cascade on auth.users deletion
-- and are kept after graph deletion as history. A future purge must keep at least 180 days.
-- A replay after purge is treated as a new write. Its expected_revision then conflicts, so
-- nothing is silently acknowledged.
-- Legacy compatibility: put_training_graph (v1) stays callable for already-deployed clients.
-- Its own revision bookkeeping is overridden by the server counter. This release does not
-- guarantee legacy-client safety. It does guarantee that legacy writes are never silently lost
-- by v3 clients.
-- Rollback: drop put_training_graph_v3. Current clients then fail closed (COMPATIBILITY) and keep
-- graph edits queued. The triggers, schema and receipts can stay, because they only strengthen
-- v1 and direct writes.

drop function if exists public.put_training_graph_v2(text, jsonb, text);
alter table public.user_workout_sessions drop column if exists last_graph_mutation_id;
alter table public.user_workout_routines drop column if exists last_graph_mutation_id;

create schema if not exists sprint_private;
revoke all on schema sprint_private from public, anon, authenticated;
grant usage on schema sprint_private to authenticated;

create table if not exists sprint_private.graph_receipts (
    user_id uuid not null references auth.users(id) on delete cascade,
    root_table text not null check (root_table in ('user_workout_sessions', 'user_workout_routines')),
    root_id text not null check (length(root_id) between 1 and 512),
    mutation_id text not null check (length(mutation_id) between 1 and 128),
    payload_sha256 text not null check (payload_sha256 ~ '^[0-9a-f]{64}$'),
    revision integer not null check (revision >= 1),
    committed_at timestamptz not null default clock_timestamp(),
    primary key (user_id, root_table, mutation_id)
);
alter table sprint_private.graph_receipts enable row level security;
revoke all on sprint_private.graph_receipts from public, anon, authenticated;
grant select on sprint_private.graph_receipts to authenticated;
drop policy if exists own_graph_receipts on sprint_private.graph_receipts;
create policy own_graph_receipts on sprint_private.graph_receipts for select to authenticated using (user_id = auth.uid());

-- True only inside the put_training_graph_v3 transaction that set it. PostgREST clients cannot set
-- arbitrary GUCs, and pg_catalog.set_config is not an exposed RPC.
create or replace function sprint_private.graph_authority() returns boolean
language sql stable security invoker set search_path = pg_catalog as $$
  select coalesce(current_setting('sprint.graph_authority', true), '') = txid_current()::text
$$;
revoke all on function sprint_private.graph_authority() from public, anon, authenticated;
grant execute on function sprint_private.graph_authority() to authenticated;

-- Server-owned root revision for every writer.
create or replace function public.protect_graph_revision() returns trigger
language plpgsql security invoker set search_path = pg_catalog as $$
begin
    if sprint_private.graph_authority() then return new; end if;
    if TG_OP = 'INSERT' then new.revision := 1; else new.revision := old.revision + 1; end if;
    return new;
end $$;
revoke all on function public.protect_graph_revision() from public, anon, authenticated;
drop trigger if exists aa_graph_revision_protect on public.user_workout_sessions;
drop trigger if exists aa_graph_revision_protect on public.user_workout_routines;
create trigger aa_graph_revision_protect before insert or update on public.user_workout_sessions
    for each row execute function public.protect_graph_revision();
create trigger aa_graph_revision_protect before insert or update on public.user_workout_routines
    for each row execute function public.protect_graph_revision();

-- invalidate_training_graph: the server revision and the server-owned timestamp are bookkeeping,
-- not graph content, so both are excluded from the root diff. Child writes now always touch their root, even when the root is
-- already graph_version=0, so every legacy or direct child change advances the server revision
-- through aa_graph_revision_protect.
create or replace function public.invalidate_training_graph() returns trigger
language plpgsql security invoker set search_path=pg_catalog as $$
declare root_id text; old_root_id text;
begin
  if TG_TABLE_NAME in ('user_workout_sessions','user_workout_routines') then
    if TG_OP='UPDATE' and (to_jsonb(new)-'graph_version'-'revision'-'updated_at') is distinct from (to_jsonb(old)-'graph_version'-'revision'-'updated_at') then new.graph_version:=0; end if;
    return new;
  end if;
  if TG_TABLE_NAME='user_workout_exercises' then root_id:=new.session_id;
  elsif TG_TABLE_NAME='user_workout_sets' then select session_id into root_id from public.user_workout_exercises where id=new.exercise_id;
  elsif TG_TABLE_NAME='user_routine_exercises' then root_id:=new.routine_id;
  else select routine_id into root_id from public.user_routine_exercises where id=new.routine_exercise_id;
  end if;
  if TG_OP='UPDATE' then
    if TG_TABLE_NAME='user_workout_exercises' then old_root_id:=old.session_id;
    elsif TG_TABLE_NAME='user_workout_sets' then select session_id into old_root_id from public.user_workout_exercises where id=old.exercise_id;
    elsif TG_TABLE_NAME='user_routine_exercises' then old_root_id:=old.routine_id;
    else select routine_id into old_root_id from public.user_routine_exercises where id=old.routine_exercise_id;
    end if;
  end if;
  if TG_TABLE_NAME in ('user_workout_exercises','user_workout_sets') then
    update public.user_workout_sessions set graph_version=0 where id in (root_id,old_root_id);
  else update public.user_workout_routines set graph_version=0 where id in (root_id,old_root_id);
  end if;
  return new;
end $$;
revoke all on function public.invalidate_training_graph() from public,anon,authenticated;

-- guard_sync_record: unchanged except for one branch. Inside an authoritative graph commit,
-- training rows get server time instead of client-clock last-writer-wins. Tombstones still win,
-- and identity and parent checks are unchanged.
create or replace function public.guard_sync_record() returns trigger
language plpgsql security invoker set search_path = pg_catalog as $$
declare parent_table text; parent_column text; valid_parent boolean;
        authoritative boolean := TG_TABLE_NAME in ('user_workout_sessions','user_workout_exercises','user_workout_sets',
                                                   'user_workout_routines','user_routine_exercises','user_routine_sets')
                                 and sprint_private.graph_authority();
begin
    if TG_OP = 'UPDATE' then
        if new.id is distinct from old.id or new.user_id is distinct from old.user_id then
            raise exception 'Record identity is immutable' using errcode = '42501';
        end if;
        if old.deleted_at is not null then return old; end if;
        if new.deleted_at is null then
            if authoritative then
                new.updated_at := clock_timestamp();
            elsif old.updated_at > clock_timestamp() + interval '5 minutes'
               and new.updated_at <= clock_timestamp() + interval '5 minutes' then
                new.updated_at := greatest(new.updated_at, old.created_at);
            elsif new.updated_at < old.updated_at then
                return old;
            end if;
        end if;
    elsif authoritative and new.deleted_at is null then
        new.updated_at := clock_timestamp();
    end if;
    case TG_TABLE_NAME
      when 'user_workout_exercises' then parent_table := 'user_workout_sessions'; parent_column := 'session_id';
      when 'user_workout_sets' then parent_table := 'user_workout_exercises'; parent_column := 'exercise_id';
      when 'user_routine_exercises' then parent_table := 'user_workout_routines'; parent_column := 'routine_id';
      when 'user_routine_sets' then parent_table := 'user_routine_exercises'; parent_column := 'routine_exercise_id';
      else parent_table := null;
    end case;
    if parent_table is not null and new.deleted_at is null then
      execute format('select exists(select 1 from public.%I where id = $1 and user_id = $2 and deleted_at is null for share)',parent_table)
        into valid_parent using to_jsonb(new)->>parent_column, new.user_id;
      if not valid_parent then raise exception 'Parent unavailable' using errcode = '23503'; end if;
    end if;
    return new;
end;
$$;
revoke all on function public.guard_sync_record() from public, anon, authenticated;

-- Receipt issuance. A narrow definer: no caller-supplied owner, fixed table whitelist, current
-- revision verified, and callable only inside an authoritative transaction.
create or replace function sprint_private.record_graph_receipt(p_root_table text, p_root_id text, p_mutation_id text,
                                                             p_payload_sha256 text, p_revision integer) returns void
language plpgsql security definer set search_path = pg_catalog as $$
declare caller uuid := auth.uid(); current_rev integer;
begin
    if caller is null then raise exception 'Authentication required' using errcode = '28000'; end if;
    if not sprint_private.graph_authority() then
        raise exception 'Receipts are issued only by an authoritative graph commit' using errcode = '42501';
    end if;
    if p_root_table not in ('user_workout_sessions', 'user_workout_routines') then
        raise exception 'Unsupported training family' using errcode = '22023';
    end if;
    execute format('select revision from public.%I where id = $1 and user_id = $2 and deleted_at is null', p_root_table)
        into current_rev using p_root_id, caller;
    if current_rev is distinct from p_revision then
        raise exception 'Receipt revision does not match the committed graph' using errcode = '42501';
    end if;
    insert into sprint_private.graph_receipts(user_id, root_table, root_id, mutation_id, payload_sha256, revision)
    values (caller, p_root_table, p_root_id, p_mutation_id, p_payload_sha256, p_revision);
end $$;
revoke all on function sprint_private.record_graph_receipt(text, text, text, text, integer) from public, anon, authenticated;
grant execute on function sprint_private.record_graph_receipt(text, text, text, text, integer) to authenticated;

create or replace function public.put_training_graph_v3(p_kind text, p_graph jsonb, p_mutation_id text)
returns jsonb
language plpgsql security invoker set search_path = pg_catalog as $$
declare
  caller uuid := auth.uid();
  rt text; et text; st text; ep text; sp text;
  rid text := p_graph->>'id';
  digest text;
  receipt sprint_private.graph_receipts%rowtype;
  before_rev integer;
  ex_ids text[]; set_ids text[]; dead boolean;
  volatile text[] := array['updated_at','created_at','deleted_at','graph_version','revision'];
  intended jsonb; actual jsonb;
  new_rev integer;
begin
  if caller is null then raise exception 'Authentication required' using errcode = '28000'; end if;
  if p_kind = 'WORKOUT_SESSION' then rt := 'user_workout_sessions'; et := 'user_workout_exercises'; st := 'user_workout_sets'; ep := 'session_id'; sp := 'exercise_id';
  elsif p_kind = 'WORKOUT_ROUTINE' then rt := 'user_workout_routines'; et := 'user_routine_exercises'; st := 'user_routine_sets'; ep := 'routine_id'; sp := 'routine_exercise_id';
  else raise exception 'Unsupported training family' using errcode = '22023'; end if;
  if rid is null or length(rid) not between 1 and 512 then raise exception 'Invalid training graph' using errcode = '22023'; end if;
  if p_mutation_id is null or length(p_mutation_id) not between 1 and 128 then
    raise exception 'Invalid mutation identity' using errcode = '22023'; end if;
  if jsonb_typeof(p_graph->'exercises') is distinct from 'array' or jsonb_typeof(p_graph->'sets') is distinct from 'array' then
    raise exception 'Invalid training graph' using errcode = '22023'; end if;
  digest := encode(sha256(convert_to(p_graph::text, 'UTF8')), 'hex');

  perform pg_advisory_xact_lock(hashtextextended(caller::text || ':' || rt || ':' || rid, 0));

  -- Replay contract, validated before any early return.
  select * into receipt from sprint_private.graph_receipts r
   where r.user_id = caller and r.root_table = rt and r.mutation_id = p_mutation_id;
  if found then
    if receipt.root_id is distinct from rid or receipt.payload_sha256 is distinct from digest then
      raise exception 'Mutation identity reused with a different payload' using errcode = '22023';
    end if;
    return jsonb_build_object('revision', receipt.revision, 'replayed', true);
  end if;

  execute format('select revision from public.%I where id = $1 and user_id = $2 for update', rt) into before_rev using rid, caller;
  if before_rev is not null and (p_graph->>'expected_revision') is null then
    raise exception 'Training graph conflict: expected_revision required, current is %', before_rev using errcode = '23505';
  end if;

  select coalesce(array_agg(v->>'id'), array[]::text[]) into ex_ids from jsonb_array_elements(p_graph->'exercises') v;
  select coalesce(array_agg(v->>'id'), array[]::text[]) into set_ids from jsonb_array_elements(p_graph->'sets') v;
  execute format(
    'select exists(select 1 from public.%I where id = any($1) and deleted_at is not null)
         or exists(select 1 from public.%I where id = any($2) and deleted_at is not null)
         or exists(select 1 from public.sync_deleted_ids where user_id = $3
                   and ((entity_table = %L and entity_id = any($1)) or (entity_table = %L and entity_id = any($2))))',
    et, st, et, st) into dead using ex_ids, set_ids, caller;
  if dead then raise exception 'Deleted graph member requires a new identity' using errcode = '23514'; end if;

  perform set_config('sprint.graph_authority', txid_current()::text, true);
  -- v1 performs validation, RLS-checked upserts, omitted-member tombstones and its own
  -- expected_revision conflict check against the (server-owned) current revision.
  perform public.put_training_graph(p_kind, p_graph);

  -- Canonical verification of the complete committed live graph.
  execute format('select to_jsonb(jsonb_populate_record(null::public.%I, $1)) - $2', rt)
    into intended using (p_graph - 'exercises' - 'sets' - 'expected_revision'), volatile;
  execute format('select to_jsonb(r) - $3 from public.%I r where r.id = $1 and r.user_id = $2 and r.deleted_at is null', rt)
    into actual using rid, caller, volatile;
  if intended is distinct from actual then raise exception 'Training graph root not committed' using errcode = 'SG001'; end if;

  execute format('select coalesce(jsonb_agg(to_jsonb(jsonb_populate_record(null::public.%I, v)) - $2 order by v->>''id''), ''[]''::jsonb)
                    from jsonb_array_elements($1) v', et) into intended using p_graph->'exercises', volatile;
  execute format('select coalesce(jsonb_agg(to_jsonb(e) - $3 order by e.id), ''[]''::jsonb) from public.%I e
                   where e.%I = $1 and e.user_id = $2 and e.deleted_at is null', et, ep) into actual using rid, caller, volatile;
  if intended is distinct from actual then raise exception 'Training graph exercises not committed' using errcode = 'SG001'; end if;

  execute format('select coalesce(jsonb_agg(to_jsonb(jsonb_populate_record(null::public.%I, v)) - $2 order by v->>''id''), ''[]''::jsonb)
                    from jsonb_array_elements($1) v', st) into intended using p_graph->'sets', volatile;
  execute format('select coalesce(jsonb_agg(to_jsonb(s) - $3 order by s.id), ''[]''::jsonb) from public.%I s
                   join public.%I e on e.id = s.%I
                   where e.%I = $1 and e.user_id = $2 and e.deleted_at is null and s.deleted_at is null and s.user_id = $2',
                 st, et, sp, ep) into actual using rid, caller, volatile;
  if intended is distinct from actual then raise exception 'Training graph sets not committed' using errcode = 'SG001'; end if;

  -- The revision advances exactly once per authoritative commit. The second update restores
  -- graph completeness after invalidate_training_graph reacts to the revision change.
  new_rev := case when before_rev is null then 1 else before_rev + 1 end;
  execute format('update public.%I set revision = $3 where id = $1 and user_id = $2', rt) using rid, caller, new_rev;
  execute format('update public.%I set graph_version = 1 where id = $1 and user_id = $2', rt) using rid, caller;
  perform sprint_private.record_graph_receipt(rt, rid, p_mutation_id, digest, new_rev);
  perform set_config('sprint.graph_authority', '', true);
  return jsonb_build_object('revision', new_rev, 'replayed', false);
end $$;
revoke all on function public.put_training_graph_v3(text, jsonb, text) from public, anon, authenticated;
grant execute on function public.put_training_graph_v3(text, jsonb, text) to authenticated;
