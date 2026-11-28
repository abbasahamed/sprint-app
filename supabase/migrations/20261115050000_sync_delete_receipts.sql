-- Durable deletion receipts cover old sparse delete outbox entries and deletions
-- received before the corresponding offline INSERT. Receipts cascade with Auth.
create table public.sync_deleted_ids (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    entity_table text not null,
    entity_id text not null,
    deleted_at timestamptz not null default clock_timestamp(),
    updated_at timestamptz not null default clock_timestamp(),
    unique(user_id,entity_table,entity_id)
);
alter table public.sync_deleted_ids enable row level security;
revoke all on public.sync_deleted_ids from public, anon, authenticated;
grant select on public.sync_deleted_ids to authenticated;
create policy own_deletion_receipts on public.sync_deleted_ids for select to authenticated using(user_id=auth.uid());

create function public.record_sync_deletion() returns trigger
language plpgsql security definer set search_path=pg_catalog as $$
begin
    if new.deleted_at is not null then
        insert into public.sync_deleted_ids(user_id,entity_table,entity_id)
        values(new.user_id,TG_TABLE_NAME,new.id::text) on conflict(user_id,entity_table,entity_id) do nothing;
    end if;
    return new;
end $$;
create function public.reject_deleted_insert() returns trigger
language plpgsql security invoker set search_path=pg_catalog as $$
begin
    if new.deleted_at is null and exists(select 1 from public.sync_deleted_ids where user_id=new.user_id and entity_table=TG_TABLE_NAME and entity_id=new.id::text) then
        raise exception 'Deleted record requires a new identity' using errcode='23514';
    end if;
    return new;
end $$;
-- All callers of this API are ordinary authenticated users; owner is never input.
create function public.delete_sync_record(p_table text,p_id text) returns void
language plpgsql security definer set search_path=pg_catalog as $$
declare caller uuid:=auth.uid(); canonical text:=p_id;
begin
    if caller is null or not exists(select 1 from auth.users where id=caller) then raise exception 'Authentication required' using errcode='28000'; end if;
    if p_table not in ('user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries','user_workout_sessions','user_workout_exercises','user_workout_sets','user_workout_routines','user_routine_exercises','user_routine_sets') or p_table is null then raise exception 'Unsupported entity' using errcode='22023'; end if;
    if p_id is null or length(p_id)=0 or length(p_id)>512 then raise exception 'Invalid record identity' using errcode='22023'; end if;
    if p_table in ('user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries') then canonical:=(p_id::uuid)::text; end if;
    -- Cannot create a receipt to suppress another account's existing record.
    if exists(select 1 from public.sync_deleted_ids where user_id=caller and entity_table=p_table and entity_id=canonical) then return; end if;
    insert into public.sync_deleted_ids(user_id,entity_table,entity_id) values(caller,p_table,canonical)
      on conflict(user_id,entity_table,entity_id) do nothing;
    execute format('update public.%I set deleted_at=coalesce(deleted_at,clock_timestamp()),updated_at=greatest(updated_at,clock_timestamp()) where id::text=$1 and user_id=$2',p_table) using canonical,caller;
end $$;
revoke all on function public.record_sync_deletion(),public.reject_deleted_insert(),public.delete_sync_record(text,text) from public,anon,authenticated;
grant execute on function public.delete_sync_record(text,text) to authenticated;
do $$ declare t text; begin
    foreach t in array array['user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries','user_workout_sessions','user_workout_exercises','user_workout_sets','user_workout_routines','user_routine_exercises','user_routine_sets'] loop
      execute format('create trigger sync_deletion_receipt after insert or update on public.%I for each row execute function public.record_sync_deletion()',t);
      execute format('create trigger sync_no_resurrection before insert on public.%I for each row execute function public.reject_deleted_insert()',t);
      -- Backfill receipts for existing tombstones without changing records.
      execute format('insert into public.sync_deleted_ids(user_id,entity_table,entity_id) select user_id,%L,id::text from public.%I where deleted_at is not null on conflict do nothing',t,t);
    end loop;
end $$;
