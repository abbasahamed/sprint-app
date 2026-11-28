-- Lock the live parent while validating/writing a child so concurrent parent
-- deletion cannot finish its cascade before that child becomes visible.
-- Preserves data, policies, existing private function grants and owner checks.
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
      execute format('select exists(select 1 from public.%I where id = $1 and user_id = $2 and deleted_at is null for share)',parent_table)
        into valid_parent using to_jsonb(new)->>parent_column, new.user_id;
      if not valid_parent then raise exception 'Parent unavailable' using errcode = '23503'; end if;
    end if;
    return new;
end;
$$;
