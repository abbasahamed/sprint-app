package com.sprint.health.data.workout

import com.sprint.health.feature.training.WorkoutRoutine
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface WorkoutRepository {
    fun getActiveSession(): Flow<WorkoutSession?>
    suspend fun getActiveSessionSnapshot(): WorkoutSession?
    suspend fun startEmptySession(title: String = "Workout", date: LocalDate = LocalDate.now(), timeZoneId: ZoneId = ZoneId.systemDefault()): WorkoutSession
    suspend fun startFromRoutine(routine: WorkoutRoutine, date: LocalDate = LocalDate.now(), timeZoneId: ZoneId = ZoneId.systemDefault()): WorkoutSession
    suspend fun startFromCustomRoutine(routine: CustomWorkoutRoutine, date: LocalDate = LocalDate.now(), timeZoneId: ZoneId = ZoneId.systemDefault()): WorkoutSession
    suspend fun addExerciseToSession(sessionId: String, exerciseCatalogId: String, name: String, measurementType: WorkoutMeasurementType): WorkoutExercise
    suspend fun removeExerciseFromSession(exerciseId: String)
    suspend fun reorderExercises(sessionId: String, orderedExerciseIds: List<String>)
    suspend fun addSetToExercise(exerciseId: String, category: WorkoutSetCategory = WorkoutSetCategory.NORMAL, weightGrams: Int? = null, reps: Int? = null, durationSeconds: Int? = null): WorkoutSet
    suspend fun updateSet(set: WorkoutSet)
    suspend fun removeSet(setId: String)
    suspend fun toggleSetCompletion(setId: String, completed: Boolean)
    suspend fun updateSessionStatus(sessionId: String, status: WorkoutStatus, elapsedSeconds: Long)
    suspend fun updateSessionTitle(sessionId: String, title: String)
    suspend fun updateSessionNotes(sessionId: String, notes: String?)
    suspend fun finishSession(sessionId: String, elapsedSeconds: Long, endEpochMs: Long = System.currentTimeMillis()): Result<WorkoutSession>
    suspend fun discardSession(sessionId: String)
    suspend fun deleteCompletedWorkout(sessionId: String)
    suspend fun updateCompletedWorkout(session: WorkoutSession, exercises: List<WorkoutExercise>)
    suspend fun updateHistoricalSet(
        sessionId: String,
        setId: String,
        weightGrams: Int?,
        reps: Int?,
        durationSeconds: Int?,
        distanceMeters: Int?
    ): Result<WorkoutSet>
    suspend fun deleteHistoricalSet(sessionId: String, setId: String): Result<Unit>
    fun getCompletedWorkouts(): Flow<List<WorkoutSession>>
    fun getCompletedWorkoutById(id: String): Flow<WorkoutSession?>
    suspend fun getCompletedWorkoutSnapshot(id: String): WorkoutSession?
    suspend fun getPreviousPerformance(exerciseCatalogId: String): List<PreviousSetPerformance>
    suspend fun getExerciseProgression(exerciseCatalogId: String, exerciseName: String): ExerciseProgression
    suspend fun getWorkoutMetricsForPeriod(startDate: LocalDate, endDate: LocalDate): WorkoutPeriodMetrics
}
