-- Room v5 already uses opaque string IDs, including deterministic onboarding
-- weight IDs. Retain existing UUIDs verbatim and accept those existing clients.
-- No table references these four record primary keys; Auth ownership FKs remain.
do $$ declare t text; begin
  foreach t in array array['user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries'] loop
    execute format('alter table public.%I alter column id drop default',t);
    execute format('alter table public.%I alter column id type text using id::text',t);
    execute format('alter table public.%I alter column id set default gen_random_uuid()::text',t);
  end loop;
end $$;
create or replace function public.delete_sync_record(p_table text,p_id text) returns void
language plpgsql security definer set search_path=pg_catalog as $$
declare caller uuid:=auth.uid();
begin
    if caller is null or not exists(select 1 from auth.users where id=caller) then raise exception 'Authentication required' using errcode='28000'; end if;
    if p_table not in ('user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries','user_workout_sessions','user_workout_exercises','user_workout_sets','user_workout_routines','user_routine_exercises','user_routine_sets') or p_table is null then raise exception 'Unsupported entity' using errcode='22023'; end if;
    if p_id is null or length(p_id)=0 or length(p_id)>512 then raise exception 'Invalid record identity' using errcode='22023'; end if;
    if exists(select 1 from public.sync_deleted_ids where user_id=caller and entity_table=p_table and entity_id=p_id) then return; end if;
    insert into public.sync_deleted_ids(user_id,entity_table,entity_id) values(caller,p_table,p_id)
      on conflict(user_id,entity_table,entity_id) do nothing;
    execute format('update public.%I set deleted_at=coalesce(deleted_at,clock_timestamp()),updated_at=greatest(updated_at,clock_timestamp()) where id=$1 and user_id=$2',p_table) using p_id,caller;
end $$;
-- CREATE OR REPLACE preserves the explicitly restricted EXECUTE grants.
