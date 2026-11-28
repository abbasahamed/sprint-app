-- Authoritative metadata for all profile writers, including direct REST inserts.
CREATE OR REPLACE FUNCTION public.profiles_before_update_server_metadata()
RETURNS trigger LANGUAGE plpgsql SECURITY INVOKER SET search_path = pg_catalog AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        NEW.created_at := clock_timestamp();
        NEW.record_version := 1;
    ELSE
        NEW.created_at := OLD.created_at;
        NEW.record_version := OLD.record_version + 1;
        NEW.onboarding_completed := OLD.onboarding_completed OR NEW.onboarding_completed;
    END IF;
    NEW.updated_at := clock_timestamp();
    RETURN NEW;
END;
$$;

DROP TRIGGER trg_profiles_server_metadata ON public.profiles;
CREATE TRIGGER trg_profiles_server_metadata BEFORE INSERT OR UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.profiles_before_update_server_metadata();
REVOKE ALL ON FUNCTION public.profiles_before_update_server_metadata() FROM PUBLIC, anon, authenticated;

-- Profile lifetime is bound to Auth. The account deletion FK cascade still removes it.
DROP POLICY "Users can delete their own profile" ON public.profiles;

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
SET search_path = pg_catalog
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
        IF p_expected_version IS NOT NULL AND p_expected_version <> 1 THEN
            RAISE EXCEPTION 'Profile baseline unavailable' USING errcode = '40001';
        END IF;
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
        ON CONFLICT (id) DO NOTHING
        RETURNING * INTO saved_row;

        IF FOUND THEN
            RETURN jsonb_build_object('status', 'acknowledged', 'profile', to_jsonb(saved_row));
        END IF;
        -- A direct insert or another RPC won creation. This call must not overwrite it.
        SELECT * INTO STRICT current_row FROM public.profiles WHERE id = caller FOR UPDATE;
        RETURN jsonb_build_object('status', 'conflict', 'profile', to_jsonb(current_row));
    END IF;

    IF current_row.record_version IS DISTINCT FROM p_expected_version THEN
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
