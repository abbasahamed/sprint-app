-- Deletion wins for the lifetime of a record ID. Intentional recreation uses a
-- new ID. No existing data is rewritten; no tombstone is automatically purged.
create function public.guard_sync_record() returns trigger
language plpgsql security invoker set search_path = pg_catalog as $$
declare parent_table text; parent_column text; valid_parent boolean;
begin
    if TG_OP = 'UPDATE' then
        if new.id is distinct from old.id or new.user_id is distinct from old.user_id then
            raise exception 'Record identity is immutable' using errcode = '42501';
        end if;
        if old.deleted_at is not null then return old; end if;
        -- Logical deletion wins even if the deleting client's clock is behind.
        if new.deleted_at is null and new.updated_at < old.updated_at then return old; end if;
    end if;
    case TG_TABLE_NAME
      when 'user_workout_exercises' then parent_table := 'user_workout_sessions'; parent_column := 'session_id';
      when 'user_workout_sets' then parent_table := 'user_workout_exercises'; parent_column := 'exercise_id';
      when 'user_routine_exercises' then parent_table := 'user_workout_routines'; parent_column := 'routine_id';
      when 'user_routine_sets' then parent_table := 'user_routine_exercises'; parent_column := 'routine_exercise_id';
      else parent_table := null;
    end case;
    if parent_table is not null and new.deleted_at is null then
      execute format('select exists(select 1 from public.%I where id = $1 and user_id = $2 and deleted_at is null)',parent_table)
        into valid_parent using to_jsonb(new)->>parent_column, new.user_id;
      if not valid_parent then raise exception 'Parent unavailable' using errcode = '23503'; end if;
    end if;
    return new;
end;
$$;
-- The invoker cannot query auth.users. Only the narrowly scoped delete branch
-- needs elevated access; use a separate helper with no arguments supplied by API.
create function public.sync_delete_record() returns trigger
language plpgsql security definer set search_path = pg_catalog as $$
begin
    if not exists (select 1 from auth.users where id = old.user_id) then return old; end if;
    execute format('update public.%I set deleted_at = coalesce(deleted_at, clock_timestamp()), updated_at = greatest(updated_at, clock_timestamp()) where id = $1', TG_TABLE_NAME) using old.id;
    return null;
end;
$$;
revoke all on function public.guard_sync_record() from public, anon, authenticated;
revoke all on function public.sync_delete_record() from public, anon, authenticated;
do $$
declare t text;
begin
    foreach t in array array['user_step_goals','user_hydration_goals','user_hydration_entries','user_body_weight_entries','user_workout_sessions','user_workout_exercises','user_workout_sets','user_workout_routines','user_routine_exercises','user_routine_sets'] loop
        execute format('alter table public.%I add column if not exists updated_at timestamptz not null default now(), add column if not exists deleted_at timestamptz',t);
        execute format('create trigger sync_update_guard before insert or update on public.%I for each row execute function public.guard_sync_record()',t);
        execute format('create trigger sync_delete_guard before delete on public.%I for each row execute function public.sync_delete_record()',t);
    end loop;
end;
$$;
create function public.cascade_sync_tombstone() returns trigger
language plpgsql security invoker set search_path = pg_catalog as $$
declare child_table text; parent_column text;
begin
    if old.deleted_at is not null or new.deleted_at is null then return new; end if;
    case TG_TABLE_NAME
      when 'user_workout_sessions' then child_table := 'user_workout_exercises'; parent_column := 'session_id';
      when 'user_workout_exercises' then child_table := 'user_workout_sets'; parent_column := 'exercise_id';
      when 'user_workout_routines' then child_table := 'user_routine_exercises'; parent_column := 'routine_id';
      when 'user_routine_exercises' then child_table := 'user_routine_sets'; parent_column := 'routine_exercise_id';
      else return new;
    end case;
    execute format('update public.%I set deleted_at = $1, updated_at = greatest(updated_at,$1) where %I = $2 and user_id = $3',child_table,parent_column)
      using new.deleted_at, new.id, new.user_id;
    return new;
end;
$$;
revoke all on function public.cascade_sync_tombstone() from public, anon, authenticated;
do $$ declare t text; begin
    foreach t in array array['user_workout_sessions','user_workout_exercises','user_workout_routines','user_routine_exercises'] loop
        execute format('create trigger sync_cascade after update on public.%I for each row execute function public.cascade_sync_tombstone()',t);
    end loop;
end $$;
