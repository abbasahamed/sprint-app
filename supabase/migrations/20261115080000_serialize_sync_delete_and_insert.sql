-- Serialize unknown-ID deletion with its first insert. Both paths must hold
-- the same transaction lock before checking/creating the receipt. Without it,
-- concurrent READ COMMITTED snapshots can leave a live row behind a receipt.
-- No data rewrite, ownership/grant change or additional public API.
create or replace function public.reject_deleted_insert() returns trigger
language plpgsql security invoker set search_path=pg_catalog as $$
begin
    perform pg_advisory_xact_lock(hashtextextended(new.user_id::text || ':' || TG_TABLE_NAME || ':' || new.id::text,0));
    if new.deleted_at is null and exists(select 1 from public.sync_deleted_ids where user_id=new.user_id and entity_table=TG_TABLE_NAME and entity_id=new.id::text) then
        raise exception 'Deleted record requires a new identity' using errcode='23514';
    end if;
    return new;
end $$;
create or replace function public.delete_sync_record(p_table text,p_id text) returns void
language plpgsql security definer set search_path=pg_catalog as $$
declare caller uuid:=auth.uid();
begin
    if caller is null or not exists(select 1 from auth.users where id=caller) then raise exception 'Authentication required' using errcode='28000'; end if;
    if p_table not in ('user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries','user_workout_sessions','user_workout_exercises','user_workout_sets','user_workout_routines','user_routine_exercises','user_routine_sets') or p_table is null then raise exception 'Unsupported entity' using errcode='22023'; end if;
    if p_id is null or length(p_id)=0 or length(p_id)>512 then raise exception 'Invalid record identity' using errcode='22023'; end if;
    perform pg_advisory_xact_lock(hashtextextended(caller::text || ':' || p_table || ':' || p_id,0));
    if exists(select 1 from public.sync_deleted_ids where user_id=caller and entity_table=p_table and entity_id=p_id) then return; end if;
    insert into public.sync_deleted_ids(user_id,entity_table,entity_id) values(caller,p_table,p_id)
      on conflict(user_id,entity_table,entity_id) do nothing;
    execute format('update public.%I set deleted_at=coalesce(deleted_at,clock_timestamp()),updated_at=greatest(updated_at,clock_timestamp()) where id=$1 and user_id=$2',p_table) using p_id,caller;
end $$;
-- Replacements preserve the existing private-trigger/authenticated-RPC ACLs.
