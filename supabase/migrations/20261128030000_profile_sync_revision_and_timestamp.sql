-- ==============================================================================
-- Sprint Health — Phase 9.8 (R6 / F-12): Authoritative Profile Sync & Timestamp
-- ==============================================================================
-- 1. Enforces server-generated updated_at (clock_timestamp()) and monotonic
--    record_version on every UPDATE to public.profiles.
-- 2. Adds public.upsert_profile_v2(...) RPC with optimistic record_version
--    concurrency control, row locking, and authoritative JSONB acknowledgment.

CREATE OR REPLACE FUNCTION public.profiles_before_update_server_metadata()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = public, pg_temp
AS $$
BEGIN
    NEW.created_at := OLD.created_at;
    NEW.updated_at := clock_timestamp();
    NEW.record_version := OLD.record_version + 1;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_profiles_server_metadata ON public.profiles;
CREATE TRIGGER trg_profiles_server_metadata
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.profiles_before_update_server_metadata();

CREATE OR REPLACE FUNCTION public.upsert_profile_v2(
    p_display_name text DEFAULT NULL,
    p_date_of_birth date DEFAULT NULL,
    p_height_cm numeric(5, 2) DEFAULT NULL,
    p_preferred_units text DEFAULT 'METRIC',
    p_fitness_goals text[] DEFAULT '{}'::text[],
    p_weekly_workout_target integer DEFAULT NULL,
    p_onboarding_completed boolean DEFAULT false,
    p_expected_version integer DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = public, pg_temp
AS $$
DECLARE
    caller uuid := auth.uid();
    current_row public.profiles%ROWTYPE;
    saved_row public.profiles%ROWTYPE;
BEGIN
    IF caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING errcode = '28000';
    END IF;

    SELECT * INTO current_row
    FROM public.profiles
    WHERE id = caller
    FOR UPDATE;

    IF NOT FOUND THEN
        INSERT INTO public.profiles (
            id,
            display_name,
            date_of_birth,
            height_cm,
            preferred_units,
            fitness_goals,
            weekly_workout_target,
            onboarding_completed,
            created_at,
            updated_at,
            record_version
        ) VALUES (
            caller,
            p_display_name,
            p_date_of_birth,
            p_height_cm,
            coalesce(p_preferred_units, 'METRIC'),
            coalesce(p_fitness_goals, '{}'::text[]),
            p_weekly_workout_target,
            coalesce(p_onboarding_completed, false),
            clock_timestamp(),
            clock_timestamp(),
            1
        )
        RETURNING * INTO saved_row;

        RETURN jsonb_build_object(
            'status', 'acknowledged',
            'profile', to_jsonb(saved_row)
        );
    END IF;

    IF p_expected_version IS NOT NULL AND current_row.record_version <> p_expected_version THEN
        RETURN jsonb_build_object(
            'status', 'conflict',
            'profile', to_jsonb(current_row)
        );
    END IF;

    UPDATE public.profiles
    SET
        display_name = p_display_name,
        date_of_birth = p_date_of_birth,
        height_cm = p_height_cm,
        preferred_units = coalesce(p_preferred_units, 'METRIC'),
        fitness_goals = coalesce(p_fitness_goals, '{}'::text[]),
        weekly_workout_target = p_weekly_workout_target,
        onboarding_completed = current_row.onboarding_completed OR coalesce(p_onboarding_completed, false)
    WHERE id = caller
    RETURNING * INTO saved_row;

    RETURN jsonb_build_object(
        'status', 'acknowledged',
        'profile', to_jsonb(saved_row)
    );
END;
$$;

REVOKE ALL ON FUNCTION public.upsert_profile_v2(
    text, date, numeric, text, text[], integer, boolean, integer
) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.upsert_profile_v2(
    text, date, numeric, text, text[], integer, boolean, integer
) TO authenticated;
