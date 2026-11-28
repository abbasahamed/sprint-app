-- Package 4B.2: additive graph completeness and atomic, RLS-enforced snapshots.
-- No existing payload is removed. Legacy roots remain graph_version=0 until a
-- complete authorized snapshot is committed. Existing receipts/locks stay intact.
alter table public.user_workout_sessions add column graph_version integer not null default 0;
alter table public.user_workout_routines add column graph_version integer not null default 0;
alter table public.user_workout_sets add column rpe double precision check(rpe is null or (rpe>=0 and rpe<=10));
-- Room stores accumulated seconds as Long; widening preserves every existing value.
alter table public.user_workout_sessions alter column elapsed_seconds type bigint;

-- Existing child tables had only primary-key indexes. Snapshot reads and
-- parent cascades need account/parent ordering indexes; keep legacy duplicates.
create index idx_workout_graph_exercises on public.user_workout_exercises(user_id,session_id,display_order,id) where deleted_at is null;
create index idx_workout_graph_sets on public.user_workout_sets(user_id,exercise_id,set_number,id) where deleted_at is null;
create index idx_routine_graph_exercises on public.user_routine_exercises(user_id,routine_id,display_order,id) where deleted_at is null;
create index idx_routine_graph_sets on public.user_routine_sets(user_id,routine_exercise_id,set_number,id) where deleted_at is null;

-- Independent old-client writes invalidate the complete-graph declaration.
create function public.invalidate_training_graph() returns trigger
language plpgsql security invoker set search_path=pg_catalog as $$
declare root_id text; old_root_id text;
begin
  if TG_TABLE_NAME in ('user_workout_sessions','user_workout_routines') then
    if TG_OP='UPDATE' and (to_jsonb(new)-'graph_version') is distinct from (to_jsonb(old)-'graph_version') then new.graph_version:=0; end if;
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
    update public.user_workout_sessions set graph_version=0 where id in (root_id,old_root_id) and graph_version<>0;
  else update public.user_workout_routines set graph_version=0 where id in (root_id,old_root_id) and graph_version<>0;
  end if;
  return new;
end $$;
revoke all on function public.invalidate_training_graph() from public,anon,authenticated;
create trigger training_graph_invalidation before update on public.user_workout_sessions for each row execute function public.invalidate_training_graph();
create trigger training_graph_invalidation before update on public.user_workout_routines for each row execute function public.invalidate_training_graph();
create trigger training_graph_invalidation after insert or update on public.user_workout_exercises for each row execute function public.invalidate_training_graph();
create trigger training_graph_invalidation after insert or update on public.user_workout_sets for each row execute function public.invalidate_training_graph();
create trigger training_graph_invalidation after insert or update on public.user_routine_exercises for each row execute function public.invalidate_training_graph();
create trigger training_graph_invalidation after insert or update on public.user_routine_sets for each row execute function public.invalidate_training_graph();

-- Safe fixed-family dispatch; all dynamic identifiers come only from this whitelist.
-- No SECURITY DEFINER privilege is needed: every write still executes owner RLS.
create function public.put_training_graph(p_kind text,p_graph jsonb) returns void
language plpgsql security invoker set search_path=pg_catalog as $$
declare
 caller uuid:=auth.uid(); rt text; et text; st text; ep text; sp text;
 rid text:=p_graph->>'id'; stamp timestamptz:=(p_graph->>'updated_at')::timestamptz;
 prior timestamptz; dead timestamptz; row_data jsonb; old_parent text;
 ids text[]; ex_ids text[]; cols text; assigns text; t text; stage integer; field_name text;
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
 execute format('select updated_at,deleted_at from public.%I where id=$1 for update',rt) into prior,dead using rid;
 if dead is not null or exists(select 1 from public.sync_deleted_ids where user_id=caller and entity_table=rt and entity_id=rid) then raise exception 'Deleted graph requires new identity' using errcode='23514'; end if;
 if prior is not null and stamp<prior then return; end if;
 -- Validate complete membership before changing any row. Duplicate identities/order
 -- and mismatched nested parents cannot be hidden by an upsert.
 select coalesce(array_agg(v->>'id'),array[]::text[]) into ex_ids from jsonb_array_elements(p_graph->'exercises') v;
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
   for row_data in select value from jsonb_array_elements(case stage when 0 then jsonb_build_array(p_graph-'exercises'-'sets') when 1 then p_graph->'exercises' else p_graph->'sets' end) loop
     foreach field_name in array array['display_order','target_sets','rest_seconds','set_number','weight_grams','reps','duration_seconds','distance_meters','target_weight_grams','target_reps','target_duration_seconds'] loop
       if row_data->>field_name is not null and ((row_data->>field_name)::numeric<0 or (row_data->>field_name)::numeric>2147483647 or trunc((row_data->>field_name)::numeric)<>(row_data->>field_name)::numeric) then raise exception 'Invalid training value' using errcode='22023'; end if;
     end loop;
     if stage>0 then
       old_parent:=null;
       execute format('select %I from public.%I where id=$1',case stage when 1 then ep else sp end,t) into old_parent using row_data->>'id';
       if old_parent is not null and old_parent is distinct from row_data->>(case stage when 1 then ep else sp end) then raise exception 'Child identity cannot be moved' using errcode='23514'; end if;
     end if;
     row_data:=row_data||jsonb_build_object('updated_at',stamp,'deleted_at',null);
     if stage=0 then row_data:=row_data||jsonb_build_object('graph_version',0); end if;
     execute format('insert into public.%I(%s) select %s from jsonb_populate_record(null::public.%I,$1) on conflict(id) do update set %s',t,cols,cols,t,assigns) using row_data;
   end loop;
 end loop;
 -- Omitted membership is intentional deletion, with the existing terminal receipts
 -- and descendant cascade. Do not physically delete legitimate historical rows.
 execute format('update public.%I set deleted_at=clock_timestamp(),updated_at=greatest(updated_at,clock_timestamp()) where %I in (select id from public.%I where %I=$1) and not(id=any($2)) and deleted_at is null',st,sp,et,ep) using rid,ids;
 execute format('update public.%I set deleted_at=clock_timestamp(),updated_at=greatest(updated_at,clock_timestamp()) where %I=$1 and not(id=any($2)) and deleted_at is null',et,ep) using rid,ex_ids;
 execute format('update public.%I set graph_version=1 where id=$1',rt) using rid;
end $$;
revoke all on function public.put_training_graph(text,jsonb) from public,anon,authenticated;
grant execute on function public.put_training_graph(text,jsonb) to authenticated;

-- A single SQL statement takes one MVCC snapshot for root and all descendants.
-- Discovery still uses the existing full ID-paginated replay. No cursor change.
create function public.get_training_graph(p_kind text,p_id text) returns jsonb
language sql stable security invoker set search_path=pg_catalog as $$
 select case when p_kind='WORKOUT_SESSION' then
   (select to_jsonb(r)||jsonb_build_object('exercises',coalesce((select jsonb_agg(to_jsonb(e) order by display_order,id) from public.user_workout_exercises e where e.session_id=r.id and e.deleted_at is null),'[]'::jsonb),
     'sets',coalesce((select jsonb_agg(to_jsonb(s) order by s.exercise_id,s.set_number,s.id) from public.user_workout_sets s join public.user_workout_exercises e on e.id=s.exercise_id where e.session_id=r.id and e.deleted_at is null and s.deleted_at is null),'[]'::jsonb))
    from public.user_workout_sessions r where r.id=p_id and r.user_id=auth.uid())
 when p_kind='WORKOUT_ROUTINE' then
   (select to_jsonb(r)||jsonb_build_object('exercises',coalesce((select jsonb_agg(to_jsonb(e) order by display_order,id) from public.user_routine_exercises e where e.routine_id=r.id and e.deleted_at is null),'[]'::jsonb),
     'sets',coalesce((select jsonb_agg(to_jsonb(s) order by s.routine_exercise_id,s.set_number,s.id) from public.user_routine_sets s join public.user_routine_exercises e on e.id=s.routine_exercise_id where e.routine_id=r.id and e.deleted_at is null and s.deleted_at is null),'[]'::jsonb))
    from public.user_workout_routines r where r.id=p_id and r.user_id=auth.uid()) else null end
$$;
revoke all on function public.get_training_graph(text,text) from public,anon,authenticated;
grant execute on function public.get_training_graph(text,text) to authenticated;
