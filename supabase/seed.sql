-- Synthetic SQL-role fixtures only. Auth API identities are created separately through signup.
insert into auth.users (id, aud, role, email, raw_app_meta_data, raw_user_meta_data, created_at, updated_at)
values
('00000000-0000-0000-0000-000000000001','authenticated','authenticated','test.user.a@sprint.local','{}','{}',now(),now()),
('00000000-0000-0000-0000-000000000002','authenticated','authenticated','test.user.b@sprint.local','{}','{}',now(),now())
on conflict (id) do nothing;

-- ==============================================================================
-- Sprint Health — Development Seed Data (Test / Verification Only)
-- ==============================================================================

-- Test User A: 00000000-0000-0000-0000-000000000001
-- Test User B: 00000000-0000-0000-0000-000000000002

-- Insert mock test profiles for local verification (guarded with on conflict)
insert into public.profiles (
    id,
    display_name,
    date_of_birth,
    height_cm,
    preferred_units,
    onboarding_completed,
    created_at,
    updated_at,
    record_version
) values
(
    '00000000-0000-0000-0000-000000000001',
    'Athlete Alpha',
    '1995-06-15',
    182.50,
    'METRIC',
    true,
    now() - interval '30 days',
    now(),
    1
),
(
    '00000000-0000-0000-0000-000000000002',
    'Runner Beta',
    '1998-11-20',
    168.00,
    'IMPERIAL',
    true,
    now() - interval '14 days',
    now(),
    1
)
on conflict (id) do nothing;

