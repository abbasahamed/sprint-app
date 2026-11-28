-- Migration 20261117000000: Sync Conflict & Graph Revision Hardening (SYNC-01 & GRAPH-01)
--
-- 1. Add optimistic revision counter to workout routines and sessions.
-- 2. Update guard_sync_record to heal future clock-skewed timestamps and allow representation checks.
-- 3. Update put_training_graph to enforce optimistic revision locking on concurrent updates
--    and protect omitted active child exercises from accidental erasure.

alter table public.user_workout_sessions add column if not exists revision integer not null default 1;
alter table public.user_workout_routines add column if not exists revision integer not null default 1;

-- SYNC-01: Update guard_sync_record()
create or replace function public.guard_sync_record() returns trigger
language plpgsql security invoker set search_path = pg_catalog as $$
declare parent_table text; parent_column text; valid_parent boolean;
begin
    if TG_OP = 'UPDATE' then
        if new.id is distinct from old.id or new.user_id is distinct from old.user_id then
            raise exception 'Record identity is immutable' using errcode = '42501';
        end if;
        if old.deleted_at is not null then return old; end if;
        -- Logical deletion wins even if the deleting client's clock is behind.
        if new.deleted_at is null then
            -- Heal future timestamps caused by client clock skew when incoming update is realistic
            if old.updated_at > clock_timestamp() + interval '5 minutes'
               and new.updated_at <= clock_timestamp() + interval '5 minutes' then
                new.updated_at := greatest(new.updated_at, old.created_at);
            elsif new.updated_at < old.updated_at then
                return old;
            end if;
        end if;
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

-- GRAPH-01: Update put_training_graph() with optimistic revisions and omitted child protection
create or replace function public.put_training_graph(p_kind text,p_graph jsonb) returns void
language plpgsql security invoker set search_path=pg_catalog as $$
declare
 caller uuid:=auth.uid(); rt text; et text; st text; ep text; sp text;
 rid text:=p_graph->>'id'; stamp timestamptz:=(p_graph->>'updated_at')::timestamptz;
 prior timestamptz; dead timestamptz; row_data jsonb; old_parent text;
 ids text[]; ex_ids text[]; cols text; assigns text; t text; stage integer; field_name text;
 cur_rev integer; exp_rev integer; target_rev integer; omitted_exercises boolean;
begin
 if caller is null or not exists(select 1 from public.profiles where id=caller) then raise exception 'Authentication required' using errcode='28000'; end if;
 if p_kind='WORKOUT_SESSION' then rt:='user_workout_sessions'; et:='user_workout_exercises'; st:='user_workout_sets'; ep:='session_id'; sp:='exercise_id';
 elsif p_kind='WORKOUT_ROUTINE' then rt:='user_workout_routines'; et:='user_routine_exercises'; st:='user_routine_sets'; ep:='routine_id'; sp:='routine_exercise_id';
 else raise exception 'Unsupported training family' using errcode='22023'; end if;
 if p_graph->>'graph_version' is distinct from '1' or rid is null or length(rid) not between 1 and 512 or stamp is null
   or jsonb_typeof(p_graph->'exercises') is distinct from 'array' or jsonb_typeof(p_graph->'sets') is distinct from 'array'
   or jsonb_array_length(p_graph->'exercises')>1000 or jsonb_array_length(p_graph->'sets')>10000
   or p_graph->>'deleted_at' is not null or p_graph->>'user_id' is distinct from caller::text then
   raise exception 'Invalid training graph' using errcode='22023'; end if;
 if (p_kind='WORKOUT_SESSION' and (p_graph->>'status' is distinct from 'COMPLETED' or (p_graph->>'elapsed_seconds')::bigint<0 or not exists(select 1 from jsonb_array_elements(p_graph->'sets') v where v->>'is_completed'='true')))
 or (p_kind='WORKOUT_ROUTINE' and p_graph->>'is_custom' is distinct from 'true') then raise exception 'Unsupported workout state' using errcode='22023'; end if;
 perform pg_advisory_xact_lock(hashtextextended(caller::text||':'||rt||':'||rid,0));
 execute format('select updated_at,deleted_at,revision from public.%I where id=$1 for update',rt) into prior,dead,cur_rev using rid;
 if dead is not null or exists(select 1 from public.sync_deleted_ids where user_id=caller and entity_table=rt and entity_id=rid) then raise exception 'Deleted graph requires new identity' using errcode='23514'; end if;

 -- Extract candidate exercise IDs early to inspect for conflicts and deletions
 select coalesce(array_agg(v->>'id'),array[]::text[]) into ex_ids from jsonb_array_elements(p_graph->'exercises') v;

 -- GRAPH-01 / SYNC-01 Optimistic revision and graph integrity check:
 if p_graph ? 'expected_revision' and p_graph->>'expected_revision' is not null then
   exp_rev := (p_graph->>'expected_revision')::integer;
   if cur_rev is not null and cur_rev is distinct from exp_rev then
     raise exception 'Training graph conflict: expected revision %, current is %', exp_rev, cur_rev using errcode='23505';
   end if;
 elsif prior is not null then
   -- If expected_revision was omitted on an update to an existing graph,
   -- protect against concurrent deletion of active exercises:
   execute format('select exists(select 1 from public.%I where %I=$1 and deleted_at is null and not(id=any($2)))', et, ep) into omitted_exercises using rid, ex_ids;
   if omitted_exercises then
     raise exception 'Training graph conflict: omitted active exercises require expected_revision matching current revision %', cur_rev using errcode='23505';
   end if;
 end if;

 -- Idempotent retry / stale arrival check:
 -- If the incoming snapshot timestamp is older than prior and no revision was explicitly validated:
 if prior is not null and stamp < prior and (not (p_graph ? 'expected_revision') or p_graph->>'expected_revision' is null) then
   return;
 end if;

 -- Target revision for root
 if prior is null then
   target_rev := 1;
 elsif stamp > prior then
   target_rev := coalesce(cur_rev, 1) + 1;
 else
   target_rev := coalesce(cur_rev, 1);
 end if;

 -- Validate complete membership before changing any row. Duplicate identities/order
 -- and mismatched nested parents cannot be hidden by an upsert.
 if cardinality(ex_ids)<>(select count(distinct x) from unnest(ex_ids) x)
 or (select count(*) from jsonb_array_elements(p_graph->'exercises'))<>(select count(distinct (v->>'display_order')::integer) from jsonb_array_elements(p_graph->'exercises') v)
 or exists(select 1 from jsonb_array_elements(p_graph->'exercises') v where v->>'user_id' is distinct from caller::text or v->>ep is distinct from rid or coalesce(length(v->>'id'),0) not between 1 and 512 or (v->>'display_order')::integer<0)
 then raise exception 'Invalid exercise membership' using errcode='22023'; end if;
 select coalesce(array_agg(v->>'id'),array[]::text[]) into ids from jsonb_array_elements(p_graph->'sets') v;
 if cardinality(ids)<>(select count(distinct x) from unnest(ids) x)
 or cardinality(ids)<>(select count(distinct (v->>sp,v->>'set_number')) from jsonb_array_elements(p_graph->'sets') v)
 or exists(select 1 from jsonb_array_elements(p_graph->'sets') v where v->>'user_id' is distinct from caller::text or not (v->>sp=any(ex_ids)) or v->>sp is null or coalesce(length(v->>'id'),0) not between 1 and 512 or coalesce((v->>'set_number')::integer,0)<1)
 then raise exception 'Invalid set membership' using errcode='22023'; end if;
 -- Root/exercise/set upserts. Populate every nullable field explicitly; SQL casts,
 -- constraints and RLS fail the entire request, never a partially committed graph.
 for stage in 0..2 loop
   t:=case stage when 0 then rt when 1 then et else st end;
   select string_agg(quote_ident(a.attname),',' order by a.attnum),
     string_agg(format('%I=excluded.%I',a.attname,a.attname),',' order by a.attnum) filter(where a.attname not in ('id','user_id','created_at'))
   into cols,assigns from pg_attribute a where a.attrelid=('public.'||t)::regclass and a.attnum>0 and not a.attisdropped;
   for row_data in select value from jsonb_array_elements(case stage when 0 then jsonb_build_array(p_graph-'exercises'-'sets'-'expected_revision') when 1 then p_graph->'exercises' else p_graph->'sets' end) loop
     foreach field_name in array array['display_order','target_sets','rest_seconds','set_number','weight_grams','reps','duration_seconds','distance_meters','target_weight_grams','target_reps','target_duration_seconds'] loop
       if row_data->>field_name is not null and ((row_data->>field_name)::numeric<0 or (row_data->>field_name)::numeric>2147483647 or trunc((row_data->>field_name)::numeric)<>(row_data->>field_name)::numeric) then raise exception 'Invalid training value' using errcode='22023'; end if;
     end loop;
     if stage>0 then
       old_parent:=null;
       execute format('select %I from public.%I where id=$1',case stage when 1 then ep else sp end,t) into old_parent using row_data->>'id';
       if old_parent is not null and old_parent is distinct from row_data->>(case stage when 1 then ep else sp end) then raise exception 'Child identity cannot be moved' using errcode='23514'; end if;
     end if;
     row_data:=row_data||jsonb_build_object('updated_at',stamp,'deleted_at',null);
     if stage=0 then row_data:=row_data||jsonb_build_object('graph_version',0,'revision',target_rev); end if;
     execute format('insert into public.%I(%s) select %s from jsonb_populate_record(null::public.%I,$1) on conflict(id) do update set %s',t,cols,cols,t,assigns) using row_data;
   end loop;
 end loop;
 -- Omitted membership is intentional deletion, with the existing terminal receipts
 -- and descendant cascade. Do not physically delete legitimate historical rows.
 execute format('update public.%I set deleted_at=clock_timestamp(),updated_at=greatest(updated_at,clock_timestamp()) where %I in (select id from public.%I where %I=$1) and not(id=any($2)) and deleted_at is null',st,sp,et,ep) using rid,ids;
 execute format('update public.%I set deleted_at=clock_timestamp(),updated_at=greatest(updated_at,clock_timestamp()) where %I=$1 and not(id=any($2)) and deleted_at is null',et,ep) using rid,ex_ids;
 execute format('update public.%I set graph_version=1, revision=$2 where id=$1',rt) using rid, target_rev;
end $$;
revoke all on function public.put_training_graph(text,jsonb) from public,anon,authenticated;
grant execute on function public.put_training_graph(text,jsonb) to authenticated;
