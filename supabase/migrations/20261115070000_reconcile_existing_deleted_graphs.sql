-- Existing parents may already be tombstoned by pre-hardening clients while
-- their children remained live. Preserve all payloads and IDs; extend the
-- parent's existing deletion intent to same-owner children, then grandchildren.
-- The installed receipt/cascade triggers record and propagate these markers.
update public.user_workout_exercises child
set deleted_at=parent.deleted_at, updated_at=greatest(child.updated_at,parent.updated_at)
from public.user_workout_sessions parent
where child.session_id=parent.id and child.user_id=parent.user_id
  and parent.deleted_at is not null and child.deleted_at is null;
update public.user_workout_sets child
set deleted_at=parent.deleted_at, updated_at=greatest(child.updated_at,parent.updated_at)
from public.user_workout_exercises parent
where child.exercise_id=parent.id and child.user_id=parent.user_id
  and parent.deleted_at is not null and child.deleted_at is null;
update public.user_routine_exercises child
set deleted_at=parent.deleted_at, updated_at=greatest(child.updated_at,parent.updated_at)
from public.user_workout_routines parent
where child.routine_id=parent.id and child.user_id=parent.user_id
  and parent.deleted_at is not null and child.deleted_at is null;
update public.user_routine_sets child
set deleted_at=parent.deleted_at, updated_at=greatest(child.updated_at,parent.updated_at)
from public.user_routine_exercises parent
where child.routine_exercise_id=parent.id and child.user_id=parent.user_id
  and parent.deleted_at is not null and child.deleted_at is null;
