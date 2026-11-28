package com.sprint.health.data.workout

import com.sprint.health.feature.training.Difficulty
import com.sprint.health.feature.training.MuscleGroup
import java.time.LocalDate
import java.time.ZoneId

enum class WorkoutStatus {
    ACTIVE,
    PAUSED,
    COMPLETED
}

enum class WorkoutSetCategory(val displayName: String) {
    NORMAL("Normal"),
    WARMUP("Warm-up"),
    DROPSET("Drop set"),
    FAILURE("Failure")
}

enum class WorkoutMeasurementType(val displayName: String) {
    WEIGHT_AND_REPS("Weight & Reps"),
    BODYWEIGHT_REPS("Bodyweight Reps"),
    DURATION("Duration"),
    DISTANCE_AND_TIME("Distance & Time")
}

data class WorkoutSet(
    val id: String,
    val exerciseId: String,
    val setNumber: Int,
    val setCategory: WorkoutSetCategory = WorkoutSetCategory.NORMAL,
    val weightGrams: Int? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val distanceMeters: Int? = null,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val rpe: Double? = null
)

data class WorkoutExercise(
    val id: String,
    val sessionId: String,
    val exerciseCatalogId: String,
    val exerciseNameSnapshot: String,
    val displayOrder: Int,
    val measurementType: WorkoutMeasurementType = WorkoutMeasurementType.WEIGHT_AND_REPS,
    val notes: String? = null,
    val sets: List<WorkoutSet> = emptyList()
)

data class WorkoutSession(
    val id: String,
    val title: String,
    val status: WorkoutStatus = WorkoutStatus.ACTIVE,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long? = null,
    val elapsedSeconds: Long = 0L,
    val lastActiveEpochMs: Long? = null,
    val localDate: LocalDate,
    val timeZoneId: ZoneId,
    val notes: String? = null,
    val routineId: String? = null,
    val exercises: List<WorkoutExercise> = emptyList(),
    val createdAtEpochMs: Long = startTimeEpochMs,
    val updatedAtEpochMs: Long = startTimeEpochMs
)

data class CustomRoutineSet(
    val id: String,
    val routineExerciseId: String,
    val setNumber: Int,
    val targetWeightGrams: Int? = null,
    val targetReps: Int? = null,
    val targetDurationSeconds: Int? = null
)

data class CustomRoutineExercise(
    val id: String,
    val routineId: String,
    val exerciseCatalogId: String,
    val exerciseName: String,
    val displayOrder: Int,
    val targetSets: Int = 3,
    val targetRepsOrDuration: String = "10–12 reps",
    val restSeconds: Int = 60,
    val sets: List<CustomRoutineSet> = emptyList()
)

data class CustomWorkoutRoutine(
    val id: String,
    val name: String,
    val description: String = "",
    val targetMuscles: List<MuscleGroup> = emptyList(),
    val equipment: String = "Gym equipment",
    val difficulty: Difficulty = Difficulty.Intermediate,
    val estimatedMinutes: Int = 45,
    val isCustom: Boolean = true,
    val exercises: List<CustomRoutineExercise> = emptyList(),
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class PreviousSetPerformance(
    val setNumber: Int,
    val weightGrams: Int?,
    val reps: Int?,
    val durationSeconds: Int?
)

data class ExerciseHistoryRecord(
    val workoutId: String,
    val workoutTitle: String,
    val date: LocalDate,
    val sets: List<WorkoutSet>,
    val maxWeightGrams: Int?,
    val totalReps: Int
)

data class ExerciseProgression(
    val exerciseCatalogId: String,
    val exerciseName: String,
    val heaviestWeightGrams: Int?,
    val maxReps: Int?,
    val bestSetVolumeGrams: Long?,
    val totalCompletedSets: Int,
    val history: List<ExerciseHistoryRecord>
)

data class WorkoutPeriodMetrics(
    val totalWorkouts: Int,
    val totalDurationSeconds: Long,
    val workoutDaysCount: Int,
    val totalVolumeKg: Double
)
