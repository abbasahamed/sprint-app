package com.sprint.health.feature.training

import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.workout.CustomWorkoutRoutine
import com.sprint.health.data.workout.PreviousSetPerformance
import com.sprint.health.data.workout.WorkoutSession

data class CompletedSet(
    val exerciseId: String,
    val exerciseName: String,
    val setNumber: Int,
    val reps: Int,
    val weightKg: Double?
)

data class WorkoutSummary(
    val routineName: String,
    val totalDurationSeconds: Long,
    val totalSetsCompleted: Int,
    val totalReps: Int,
    val totalVolumeKg: Double,
    val exerciseCount: Int,
    val workoutSessionId: String? = null
)

data class ActiveWorkoutSession(
    val routine: WorkoutRoutine,
    val currentExerciseIndex: Int = 0,
    val currentSetNumber: Int = 1,
    val totalSetsForCurrentExercise: Int = 3,
    val completedSets: List<CompletedSet> = emptyList(),
    val elapsedSeconds: Long = 0L,
    val isPaused: Boolean = false,
    val restTimerRemainingSeconds: Int? = null
)

data class TrainingUiState(
    val selectedMuscle: MuscleGroup = MuscleGroup.All,
    val searchQuery: String = "",
    val workoutTitleDraft: String? = null,
    val summaryNotesDraft: String = "",
    val filteredExercises: List<Exercise> = ExerciseCatalog.allExercises,
    val routines: List<WorkoutRoutine> = WorkoutRoutines.allRoutines,
    val featuredRoutine: WorkoutRoutine? = WorkoutRoutines.allRoutines.firstOrNull(),
    val customRoutines: List<CustomWorkoutRoutine> = emptyList(),
    val activeSession: ActiveWorkoutSession? = null,
    val activeWorkoutSession: WorkoutSession? = null,
    val previousPerformances: Map<String, List<PreviousSetPerformance>> = emptyMap(),
    val lastSummary: WorkoutSummary? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val restTimerRemainingSeconds: Int? = null,
    val weeklyCompletedWorkouts: Int = 0,
    val weeklyWorkoutTarget: Int? = null
) {
    val weeklyGoalSummary: String?
        get() {
            val target = weeklyWorkoutTarget ?: return null
            if (target <= 0) return null
            return if (weeklyCompletedWorkouts >= target) {
                if (weeklyCompletedWorkouts > target) {
                    "$weeklyCompletedWorkouts of $target workouts this week · Goal exceeded"
                } else {
                    "$weeklyCompletedWorkouts of $target workouts this week · Goal reached"
                }
            } else {
                "$weeklyCompletedWorkouts of $target workouts this week"
            }
        }
}
