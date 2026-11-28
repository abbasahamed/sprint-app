-- ==============================================================================
-- Sprint Health — Phase 4A: Profiles, Identity & Row Level Security Foundation
-- ==============================================================================

-- 1. Profiles Table
create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    display_name text,
    date_of_birth date,
    height_cm numeric(5, 2) check (height_cm is null or (height_cm >= 50.0 and height_cm <= 300.0)),
    preferred_units text not null check (preferred_units in ('METRIC', 'IMPERIAL')) default 'METRIC',
    onboarding_completed boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    record_version integer not null default 1
);

comment on table public.profiles is 'Public user profile and preference state scoped to authenticated identity.';

-- 2. Row Level Security on Profiles
alter table public.profiles enable row level security;

create policy "Users can select their own profile"
    on public.profiles
    for select
    using (auth.uid() = id);

create policy "Users can insert their own profile"
    on public.profiles
    for insert
    with check (auth.uid() = id);

create policy "Users can update their own profile"
    on public.profiles
    for update
    using (auth.uid() = id)
    with check (auth.uid() = id);

create policy "Users can delete their own profile"
    on public.profiles
    for delete
    using (auth.uid() = id);

-- 3. Automatic Profile Creation Trigger on Signup
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
    insert into public.profiles (
        id,
        display_name,
        preferred_units,
        onboarding_completed,
        created_at,
        updated_at,
        record_version
    ) values (
        new.id,
        coalesce(new.raw_user_meta_data->>'full_name', new.raw_user_meta_data->>'name', split_part(new.email, '@', 1)),
        'METRIC',
        false,
        now(),
        now(),
        1
    )
    on conflict (id) do nothing;
    return new;
end;
$$;

create or replace trigger on_auth_user_created
    after insert on auth.users
    for each row execute function public.handle_new_user();

-- 4. Future Account-Scoped Personal Records DDL (Prepared for Phase 4D Cloud Sync)
-- Note: Cloud synchronization of fitness records is strictly inactive in Phase 4 Package 1.
-- The tables below formalize the future data schema and enforce strict RLS parent-verification.

create table if not exists public.user_step_goals (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    target_steps integer not null check (target_steps > 0),
    effective_date date not null,
    created_at timestamptz not null default now()
);

alter table public.user_step_goals enable row level security;

create policy "Users can manage their own step goals"
    on public.user_step_goals
    for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

create table if not exists public.user_hydration_entries (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    volume_ml integer not null check (volume_ml > 0 and volume_ml <= 10000),
    local_date date not null,
    timestamp_epoch_ms bigint not null,
    created_at timestamptz not null default now()
);

alter table public.user_hydration_entries enable row level security;

create policy "Users can manage their own hydration logs"
    on public.user_hydration_entries
    for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

create table if not exists public.user_body_weight_entries (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    weight_grams integer not null check (weight_grams >= 20000 and weight_grams <= 350000),
    local_date date not null,
    timestamp_epoch_ms bigint not null,
    created_at timestamptz not null default now()
);

alter table public.user_body_weight_entries enable row level security;

create policy "Users can manage their own weight records"
    on public.user_body_weight_entries
    for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

create table if not exists public.user_workout_sessions (
    id text primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    title text not null,
    status text not null check (status in ('ACTIVE', 'PAUSED', 'COMPLETED')),
    start_time_epoch_ms bigint not null,
    end_time_epoch_ms bigint,
    elapsed_seconds integer not null default 0,
    local_date date not null,
    time_zone_id text not null,
    notes text,
    routine_id text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

alter table public.user_workout_sessions enable row level security;

create policy "Users can manage their own workout sessions"
    on public.user_workout_sessions
    for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

create table if not exists public.user_workout_exercises (
    id text primary key,
    session_id text not null references public.user_workout_sessions(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    exercise_catalog_id text not null,
    exercise_name text not null,
    display_order integer not null,
    measurement_type text not null,
    notes text
);

alter table public.user_workout_exercises enable row level security;

-- Child table RLS: verify user_id AND ensure session_id belongs to current user
create policy "Users can manage their own workout exercises"
    on public.user_workout_exercises
    for all
    using (
        auth.uid() = user_id
        and session_id in (select s.id from public.user_workout_sessions s where s.user_id = auth.uid())
    )
    with check (
        auth.uid() = user_id
        and session_id in (select s.id from public.user_workout_sessions s where s.user_id = auth.uid())
    );

create table if not exists public.user_workout_sets (
    id text primary key,
    exercise_id text not null references public.user_workout_exercises(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    set_number integer not null,
    set_category text not null check (set_category in ('NORMAL', 'WARMUP', 'DROPSET', 'FAILURE')),
    weight_grams integer,
    reps integer,
    duration_seconds integer,
    distance_meters integer,
    is_completed boolean not null default false,
    completed_at_epoch_ms bigint
);

alter table public.user_workout_sets enable row level security;

-- Child table RLS: verify user_id AND ensure exercise_id belongs to an exercise owned by current user
create policy "Users can manage their own workout sets"
    on public.user_workout_sets
    for all
    using (
        auth.uid() = user_id
        and exercise_id in (select e.id from public.user_workout_exercises e where e.user_id = auth.uid())
    )
    with check (
        auth.uid() = user_id
        and exercise_id in (select e.id from public.user_workout_exercises e where e.user_id = auth.uid())
    );

