-- ==============================================================================
-- Sprint Health — Phase 4 Package 3: Secure Offline-First Cloud Synchronization
-- ==============================================================================

-- 1. Hydration Goals Table (Scoped to Authenticated User)
create table if not exists public.user_hydration_goals (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    target_ml integer not null check (target_ml > 0 and target_ml <= 20000),
    effective_date date not null,
    time_zone_id text not null default 'UTC',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);

comment on table public.user_hydration_goals is 'Effective-dated daily hydration targets scoped to authenticated identity.';

alter table public.user_hydration_goals enable row level security;

create policy "Users can manage their own hydration goals"
    on public.user_hydration_goals
    for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 2. Additive Synchronization Columns to Existing Health & Goal Tables
alter table public.user_step_goals
    add column if not exists time_zone_id text default 'UTC',
    add column if not exists updated_at timestamptz not null default now(),
    add column if not exists deleted_at timestamptz;

alter table public.user_hydration_entries
    add column if not exists time_zone_id text default 'UTC',
    add column if not exists updated_at timestamptz not null default now(),
    add column if not exists deleted_at timestamptz;

alter table public.user_body_weight_entries
    add column if not exists time_zone_id text default 'UTC',
    add column if not exists note text,
    add column if not exists updated_at timestamptz not null default now(),
    add column if not exists deleted_at timestamptz;

alter table public.user_workout_sessions
    add column if not exists deleted_at timestamptz;

-- 3. Workout Routines Table (Custom Routines Sync)
create table if not exists public.user_workout_routines (
    id text primary key,
    user_id uuid not null references auth.users(id) on delete cascade,
    name text not null,
    description text not null default '',
    target_muscles text not null default '',
    equipment text not null default '',
    difficulty text not null default '',
    estimated_minutes integer not null default 0,
    is_custom boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    deleted_at timestamptz
);

comment on table public.user_workout_routines is 'Custom workout routines authored by the user.';

alter table public.user_workout_routines enable row level security;

create policy "Users can manage their own workout routines"
    on public.user_workout_routines
    for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 4. Routine Exercises Table (Child Table)
create table if not exists public.user_routine_exercises (
    id text primary key,
    routine_id text not null references public.user_workout_routines(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    exercise_catalog_id text not null,
    exercise_name text not null,
    display_order integer not null,
    target_sets integer not null,
    target_reps_or_duration text not null,
    rest_seconds integer not null
);

alter table public.user_routine_exercises enable row level security;

create policy "Users can manage their own routine exercises"
    on public.user_routine_exercises
    for all
    using (
        auth.uid() = user_id
        and routine_id in (select r.id from public.user_workout_routines r where r.user_id = auth.uid())
    )
    with check (
        auth.uid() = user_id
        and routine_id in (select r.id from public.user_workout_routines r where r.user_id = auth.uid())
    );

-- 5. Routine Sets Table (Child Table)
create table if not exists public.user_routine_sets (
    id text primary key,
    routine_exercise_id text not null references public.user_routine_exercises(id) on delete cascade,
    user_id uuid not null references auth.users(id) on delete cascade,
    set_number integer not null,
    target_weight_grams integer,
    target_reps integer,
    target_duration_seconds integer
);

alter table public.user_routine_sets enable row level security;

create policy "Users can manage their own routine sets"
    on public.user_routine_sets
    for all
    using (
        auth.uid() = user_id
        and routine_exercise_id in (select e.id from public.user_routine_exercises e where e.user_id = auth.uid())
    )
    with check (
        auth.uid() = user_id
        and routine_exercise_id in (select e.id from public.user_routine_exercises e where e.user_id = auth.uid())
    );

-- 6. Account Deletion RPC (Authenticated Self-Service Purge)
create or replace function public.delete_user_account()
returns void
language plpgsql
security definer
set search_path = public, auth, pg_temp
as $$
begin
    -- Cascading foreign keys will delete profiles, workout sessions/exercises/sets,
    -- routines, step/hydration goals, hydration entries, and weight records.
    delete from public.profiles where id = auth.uid();
    delete from auth.users where id = auth.uid();
end;
$$;

comment on function public.delete_user_account() is 'Securely purges the authenticated caller identity and all cascading cloud data.';

-- 7. High-Performance Synchronization Indexes
create index if not exists idx_step_goals_sync on public.user_step_goals(user_id, updated_at);
create index if not exists idx_hydration_goals_sync on public.user_hydration_goals(user_id, updated_at);
create index if not exists idx_hydration_entries_sync on public.user_hydration_entries(user_id, updated_at);
create index if not exists idx_body_weight_sync on public.user_body_weight_entries(user_id, updated_at);
create index if not exists idx_workout_sessions_sync on public.user_workout_sessions(user_id, updated_at);
create index if not exists idx_workout_routines_sync on public.user_workout_routines(user_id, updated_at);
