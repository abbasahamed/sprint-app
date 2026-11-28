-- ==============================================================================
-- Sprint Health — Phase 4 Package 2: Add Fitness Goals & Weekly Workout Target
-- ==============================================================================

-- 1. Additive columns on public.profiles
alter table public.profiles
    add column if not exists fitness_goals text[] default '{}'::text[],
    add column if not exists weekly_workout_target integer check (weekly_workout_target is null or (weekly_workout_target >= 0 and weekly_workout_target <= 14));

comment on column public.profiles.fitness_goals is 'Array of stable fitness goal identifiers chosen by the user during onboarding.';
comment on column public.profiles.weekly_workout_target is 'Weekly workout target in completed sessions per week.';
