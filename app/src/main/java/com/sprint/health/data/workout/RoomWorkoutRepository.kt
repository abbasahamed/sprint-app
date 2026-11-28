package com.sprint.health.data.workout

import androidx.room.withTransaction
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.WorkoutExerciseEntity
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.local.entity.WorkoutSetEntity
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.sync.SyncEntityType
import com.sprint.health.data.sync.SyncMappers
import com.sprint.health.data.sync.SyncMutationType
import com.sprint.health.data.local.relation.WorkoutExerciseWithSets
import com.sprint.health.data.local.relation.WorkoutSessionWithExercises
import com.sprint.health.feature.training.ExerciseCatalog
import com.sprint.health.feature.training.ExerciseMode
import com.sprint.health.feature.training.WorkoutRoutine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class RoomWorkoutRepository(
    private val database: SprintDatabase
) : WorkoutRepository {

    private val sessionDao = database.workoutSessionDao()
    private val exerciseDao = database.workoutExerciseDao()
    private val setDao = database.workoutSetDao()
    private val startWorkoutMutex = Mutex()

    override fun getActiveSession(): Flow<WorkoutSession?> {
        return sessionDao.observeActiveSessionWithExercises().map { it?.toDomain() }
    }

    override suspend fun getActiveSessionSnapshot(): WorkoutSession? {
        return sessionDao.getActiveSessionWithExercises()?.toDomain()
    }

    override suspend fun startEmptySession(
        title: String,
        date: LocalDate,
        timeZoneId: ZoneId
    ): WorkoutSession = startWorkoutMutex.withLock {
        database.withTransaction {
            // Enforce strict one-active-workout policy: return existing if active or paused
            val existing = sessionDao.getActiveSessionWithExercises()
            if (existing != null) return@withTransaction existing.toDomain()

            val now = System.currentTimeMillis()
            val sessionId = UUID.randomUUID().toString()

            val entity = WorkoutSessionEntity(
                id = sessionId,
                title = title.ifBlank { "Workout" },
                status = WorkoutStatus.ACTIVE.name,
                startTimeEpochMs = now,
                endTimeEpochMs = null,
                elapsedSeconds = 0L,
                lastActiveEpochMs = now,
                localDate = date.toString(),
                timeZoneId = timeZoneId.id,
                notes = null,
                routineId = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )

            sessionDao.insertSession(entity)
            sessionDao.getActiveSessionWithExercises()?.toDomain() ?: entity.toDomain(emptyList())
        }
    }

    override suspend fun startFromRoutine(
        routine: WorkoutRoutine,
        date: LocalDate,
        timeZoneId: ZoneId
    ): WorkoutSession = startWorkoutMutex.withLock {
        database.withTransaction {
            // One-active-workout policy
            val existing = sessionDao.getActiveSessionWithExercises()
            if (existing != null) return@withTransaction existing.toDomain()

            val now = System.currentTimeMillis()
            val sessionId = UUID.randomUUID().toString()

            val sessionEntity = WorkoutSessionEntity(
                id = sessionId,
                title = routine.name,
                status = WorkoutStatus.ACTIVE.name,
                startTimeEpochMs = now,
                endTimeEpochMs = null,
                elapsedSeconds = 0L,
                lastActiveEpochMs = now,
                localDate = date.toString(),
                timeZoneId = timeZoneId.id,
                notes = routine.description.takeIf { it.isNotBlank() },
                routineId = routine.id,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )

            sessionDao.insertSession(sessionEntity)

            // Snapshot copy of routine exercises and sets
            routine.exercises.forEachIndexed { exIndex, config ->
                val exerciseId = UUID.randomUUID().toString()
                val catalogEx = ExerciseCatalog.getById(config.exerciseId)
                val measurementType = when (catalogEx?.mode) {
                    ExerciseMode.Duration, ExerciseMode.Hold -> WorkoutMeasurementType.DURATION
                    ExerciseMode.Distance -> WorkoutMeasurementType.DISTANCE_AND_TIME
                    else -> if (catalogEx?.equipment.equals("Bodyweight", ignoreCase = true)) {
                        WorkoutMeasurementType.BODYWEIGHT_REPS
                    } else {
                        WorkoutMeasurementType.WEIGHT_AND_REPS
                    }
                }

                val exEntity = WorkoutExerciseEntity(
                    id = exerciseId,
                    sessionId = sessionId,
                    exerciseCatalogId = config.exerciseId,
                    exerciseNameSnapshot = catalogEx?.name ?: config.exerciseId,
                    displayOrder = exIndex,
                    measurementType = measurementType.name,
                    notes = null
                )
                exerciseDao.insertExercise(exEntity)

                // Populate planned sets
                val sets = (1..config.targetSets).map { setNum ->
                    WorkoutSetEntity(
                        id = UUID.randomUUID().toString(),
                        exerciseId = exerciseId,
                        setNumber = setNum,
                        setCategory = WorkoutSetCategory.NORMAL.name,
                        weightGrams = null,
                        reps = null,
                        durationSeconds = null,
                        distanceMeters = null,
                        isCompleted = false,
                        completedAtEpochMs = null,
                        rpe = null
                    )
                }
                setDao.insertSets(sets)
            }

            sessionDao.getActiveSessionWithExercises()?.toDomain() ?: sessionEntity.toDomain(emptyList())
        }
    }

    override suspend fun startFromCustomRoutine(
        routine: CustomWorkoutRoutine,
        date: LocalDate,
        timeZoneId: ZoneId
    ): WorkoutSession = startWorkoutMutex.withLock {
        database.withTransaction {
            // One-active-workout policy
            val existing = sessionDao.getActiveSessionWithExercises()
            if (existing != null) return@withTransaction existing.toDomain()

            val now = System.currentTimeMillis()
            val sessionId = UUID.randomUUID().toString()

            val sessionEntity = WorkoutSessionEntity(
                id = sessionId,
                title = routine.name,
                status = WorkoutStatus.ACTIVE.name,
                startTimeEpochMs = now,
                endTimeEpochMs = null,
                elapsedSeconds = 0L,
                lastActiveEpochMs = now,
                localDate = date.toString(),
                timeZoneId = timeZoneId.id,
                notes = routine.description.takeIf { it.isNotBlank() },
                routineId = routine.id,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )

            sessionDao.insertSession(sessionEntity)

            routine.exercises.forEachIndexed { exIndex, customEx ->
                val exerciseId = UUID.randomUUID().toString()
                val catalogEx = ExerciseCatalog.getById(customEx.exerciseCatalogId)
                val measurementType = when (catalogEx?.mode) {
                    ExerciseMode.Duration, ExerciseMode.Hold -> WorkoutMeasurementType.DURATION
                    ExerciseMode.Distance -> WorkoutMeasurementType.DISTANCE_AND_TIME
                    else -> if (catalogEx?.equipment.equals("Bodyweight", ignoreCase = true)) {
                        WorkoutMeasurementType.BODYWEIGHT_REPS
                    } else {
                        WorkoutMeasurementType.WEIGHT_AND_REPS
                    }
                }

                val exEntity = WorkoutExerciseEntity(
                    id = exerciseId,
                    sessionId = sessionId,
                    exerciseCatalogId = customEx.exerciseCatalogId,
                    exerciseNameSnapshot = customEx.exerciseName,
                    displayOrder = exIndex,
                    measurementType = measurementType.name,
                    notes = null
                )
                exerciseDao.insertExercise(exEntity)

                val setEntities = if (customEx.sets.isNotEmpty()) {
                    customEx.sets.map { setConfig ->
                        WorkoutSetEntity(
                            id = UUID.randomUUID().toString(),
                            exerciseId = exerciseId,
                            setNumber = setConfig.setNumber,
                            setCategory = WorkoutSetCategory.NORMAL.name,
                            weightGrams = setConfig.targetWeightGrams,
                            reps = setConfig.targetReps,
                            durationSeconds = setConfig.targetDurationSeconds,
                            distanceMeters = null,
                            isCompleted = false,
                            completedAtEpochMs = null,
                            rpe = null
                        )
                    }
                } else {
                    (1..customEx.targetSets).map { setNum ->
                        WorkoutSetEntity(
                            id = UUID.randomUUID().toString(),
                            exerciseId = exerciseId,
                            setNumber = setNum,
                            setCategory = WorkoutSetCategory.NORMAL.name,
                            weightGrams = null,
                            reps = null,
                            durationSeconds = null,
                            distanceMeters = null,
                            isCompleted = false,
                            completedAtEpochMs = null,
                            rpe = null
                        )
                    }
                }
                setDao.insertSets(setEntities)
            }

            sessionDao.getActiveSessionWithExercises()?.toDomain() ?: sessionEntity.toDomain(emptyList())
        }
    }

    override suspend fun addExerciseToSession(
        sessionId: String,
        exerciseCatalogId: String,
        name: String,
        measurementType: WorkoutMeasurementType
    ): WorkoutExercise = database.withTransaction {
        val syncSessionId=sessionId
        val existingExercises = exerciseDao.getExercisesForSession(sessionId)
        val nextOrder = existingExercises.size
        val exerciseId = UUID.randomUUID().toString()

        val entity = WorkoutExerciseEntity(
            id = exerciseId,
            sessionId = sessionId,
            exerciseCatalogId = exerciseCatalogId,
            exerciseNameSnapshot = name,
            displayOrder = nextOrder,
            measurementType = measurementType.name,
            notes = null
        )
        exerciseDao.insertExercise(entity)

        // Seed with 1 initial empty set
        val initialSet = WorkoutSetEntity(
            id = UUID.randomUUID().toString(),
            exerciseId = exerciseId,
            setNumber = 1,
            setCategory = WorkoutSetCategory.NORMAL.name,
            weightGrams = null,
            reps = null,
            durationSeconds = null,
            distanceMeters = null,
            isCompleted = false,
            completedAtEpochMs = null,
            rpe = null
        )
        setDao.insertSet(initialSet)

        queueCompleted(syncSessionId)
        return@withTransaction entity.toDomain(listOf(initialSet.toDomain()))
    }

    override suspend fun removeExerciseFromSession(exerciseId: String) = database.withTransaction {
        val syncSessionId=exerciseDao.getExerciseById(exerciseId)?.sessionId
        exerciseDao.deleteExerciseById(exerciseId)

        queueCompleted(syncSessionId)
    }

    override suspend fun reorderExercises(sessionId: String, orderedExerciseIds: List<String>) = database.withTransaction {
        val syncSessionId=sessionId
        orderedExerciseIds.forEachIndexed { index, id ->
            val ex = exerciseDao.getExerciseById(id) ?: return@forEachIndexed
            require(ex.sessionId == sessionId)
            exerciseDao.updateExercise(ex.copy(displayOrder = index))
        }

        queueCompleted(syncSessionId)
    }

    override suspend fun addSetToExercise(
        exerciseId: String,
        category: WorkoutSetCategory,
        weightGrams: Int?,
        reps: Int?,
        durationSeconds: Int?
    ): WorkoutSet = database.withTransaction {
        val syncSessionId=exerciseDao.getExerciseById(exerciseId)?.sessionId
        val existingSets = setDao.getSetsForExercise(exerciseId)
        val nextSetNum = existingSets.size + 1
        val setId = UUID.randomUUID().toString()

        val entity = WorkoutSetEntity(
            id = setId,
            exerciseId = exerciseId,
            setNumber = nextSetNum,
            setCategory = category.name,
            weightGrams = weightGrams,
            reps = reps,
            durationSeconds = durationSeconds,
            distanceMeters = null,
            isCompleted = false,
            completedAtEpochMs = null,
            rpe = null
        )
        setDao.insertSet(entity)
        queueCompleted(syncSessionId)
        return@withTransaction entity.toDomain()
    }

    override suspend fun updateSet(set: WorkoutSet) = database.withTransaction {
        val existing = setDao.getSetById(set.id) ?: return@withTransaction
        require(set.exerciseId == existing.exerciseId) { "Set parent is immutable" }
        val syncSessionId=exerciseDao.getExerciseById(existing.exerciseId)?.sessionId
        setDao.updateSet(
            existing.copy(
                setCategory = set.setCategory.name,
                weightGrams = set.weightGrams,
                reps = set.reps,
                durationSeconds = set.durationSeconds,
                distanceMeters = set.distanceMeters,
                isCompleted = set.isCompleted,
                completedAtEpochMs = set.completedAtEpochMs,
                rpe = set.rpe
            )
        )

        queueCompleted(syncSessionId)
    }

    override suspend fun removeSet(setId: String) = database.withTransaction {
        val syncSessionId=setDao.getSetById(setId)?.let { exerciseDao.getExerciseById(it.exerciseId)?.sessionId }
        setDao.deleteSetById(setId)

        queueCompleted(syncSessionId)
    }

    override suspend fun toggleSetCompletion(setId: String, completed: Boolean) = database.withTransaction {
        val syncSessionId=setDao.getSetById(setId)?.let { exerciseDao.getExerciseById(it.exerciseId)?.sessionId }
        val existing = setDao.getSetById(setId) ?: return@withTransaction
        val now = if (completed) System.currentTimeMillis() else null
        setDao.updateSet(
            existing.copy(
                isCompleted = completed,
                completedAtEpochMs = now
            )
        )

        queueCompleted(syncSessionId)
    }

    override suspend fun updateSessionStatus(
        sessionId: String,
        status: WorkoutStatus,
        elapsedSeconds: Long
    ) {
        val existing = sessionDao.getSessionById(sessionId) ?: return
        val now = System.currentTimeMillis()
        val lastActive = if (status == WorkoutStatus.ACTIVE) now else null

        sessionDao.updateSession(
            existing.copy(
                status = status.name,
                elapsedSeconds = elapsedSeconds,
                lastActiveEpochMs = lastActive,
                updatedAtEpochMs = now
            )
        )
    }

    override suspend fun updateSessionTitle(sessionId: String, title: String) = database.withTransaction {
        val syncSessionId=sessionId
        val existing = sessionDao.getSessionById(sessionId) ?: return@withTransaction
        sessionDao.updateSession(
            existing.copy(
                title = title.ifBlank { "Workout" },
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )

        queueCompleted(syncSessionId)
    }

    override suspend fun updateSessionNotes(sessionId: String, notes: String?) = database.withTransaction {
        val syncSessionId=sessionId
        val existing = sessionDao.getSessionById(sessionId) ?: return@withTransaction
        sessionDao.updateSession(
            existing.copy(
                notes = notes,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )

        queueCompleted(syncSessionId)
    }

    override suspend fun finishSession(
        sessionId: String,
        elapsedSeconds: Long,
        endEpochMs: Long
    ): Result<WorkoutSession> = database.withTransaction {
        val sessionWithEx = sessionDao.getSessionWithExercises(sessionId)
            ?: return@withTransaction Result.failure(IllegalArgumentException("Workout session $sessionId not found"))

        // Idempotent: if already finished, return immediately
        if (sessionWithEx.session.status == WorkoutStatus.COMPLETED.name) {
            return@withTransaction Result.success(sessionWithEx.toDomain())
        }

        if(sessionWithEx.exercises.flatMap { it.sets }.none { it.isCompleted }) {
            return@withTransaction Result.failure(IllegalStateException("Cannot finish workout without at least one completed set."))
        }
        // Prune uncompleted sets and empty exercises
        setDao.deleteIncompleteSetsForSession(sessionId)
        exerciseDao.deleteEmptyExercisesForSession(sessionId)

        // Reload to verify remaining sets
        val reloaded = sessionDao.getSessionWithExercises(sessionId)
            ?: return@withTransaction Result.failure(IllegalStateException("Workout session disappeared after pruning"))

        val allSets = reloaded.exercises.flatMap { it.sets }
        val completedCount = allSets.count { it.isCompleted }
        if (completedCount == 0) {
            return@withTransaction Result.failure(IllegalStateException("Cannot finish workout without at least one completed set."))
        }

        val updatedSession = reloaded.session.copy(
            status = WorkoutStatus.COMPLETED.name,
            endTimeEpochMs = endEpochMs,
            elapsedSeconds = elapsedSeconds,
            lastActiveEpochMs = null,
            updatedAtEpochMs = endEpochMs
        )

        sessionDao.updateSession(updatedSession)
        com.sprint.health.data.sync.TrainingGraph.enqueue(database, SyncEntityType.WORKOUT_SESSION, sessionId)
        val finalized = sessionDao.getSessionWithExercises(sessionId)?.toDomain()
            ?: return@withTransaction Result.failure(IllegalStateException("Failed to load finalized workout"))

        Result.success(finalized)
    }

    override suspend fun discardSession(sessionId: String) {
        sessionDao.deleteSessionById(sessionId)
    }

    override suspend fun deleteCompletedWorkout(sessionId: String) = database.withTransaction {
        val existing = sessionDao.getSessionById(sessionId) ?: return@withTransaction
        sessionDao.deleteSessionById(sessionId)
        database.syncOutboxDao().insert(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = SyncEntityType.WORKOUT_SESSION,
                entityId = sessionId,
                mutationType = SyncMutationType.DELETE,
                payloadJson = SyncMappers.workoutSessionToJson(existing, "", isDeleted = true).toString(),
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun updateCompletedWorkout(session: WorkoutSession, exercises: List<WorkoutExercise>) = database.withTransaction {
        val syncSessionId=session.id
        val existing = sessionDao.getSessionById(session.id) ?: return@withTransaction
        sessionDao.updateSession(
            existing.copy(
                title = session.title,
                notes = session.notes,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        require(existing.status == "COMPLETED")
        // Update sets
        exercises.forEach { ex ->
            require(ex.sessionId == session.id)
            require(exerciseDao.getExerciseById(ex.id)?.sessionId == session.id)
            ex.sets.forEach { s ->
                require(s.exerciseId == ex.id)
                updateSet(s)
            }
        }

        queueCompleted(syncSessionId)
    }

    override suspend fun updateHistoricalSet(
        sessionId: String,
        setId: String,
        weightGrams: Int?,
        reps: Int?,
        durationSeconds: Int?,
        distanceMeters: Int?
    ): Result<WorkoutSet> = database.withTransaction {
        if ((weightGrams != null && weightGrams < 0) ||
            (reps != null && reps < 0) ||
            (durationSeconds != null && durationSeconds < 0) ||
            (distanceMeters != null && distanceMeters < 0)
        ) {
            return@withTransaction Result.failure(IllegalArgumentException("Measurement values cannot be negative"))
        }

        val existing = setDao.getSetById(setId)
            ?: return@withTransaction Result.failure(IllegalArgumentException("Set $setId not found"))

        require(exerciseDao.getExerciseById(existing.exerciseId)?.sessionId == sessionId) { "Set is not in this workout" }
        val updated = existing.copy(
            weightGrams = weightGrams,
            reps = reps,
            durationSeconds = durationSeconds,
            distanceMeters = distanceMeters
        )
        setDao.updateSet(updated)

        // Update session's updatedAt timestamp
        val session = sessionDao.getSessionById(sessionId)
        if (session != null) {
            sessionDao.updateSession(session.copy(updatedAtEpochMs = System.currentTimeMillis()))
        }

        queueCompleted(sessionId)
        Result.success(updated.toDomain())
    }

    override suspend fun deleteHistoricalSet(
        sessionId: String,
        setId: String
    ): Result<Unit> = database.withTransaction {
        val sessionWithEx = sessionDao.getSessionWithExercises(sessionId)
            ?: return@withTransaction Result.failure(IllegalArgumentException("Workout session $sessionId not found"))

        val allCompletedSets = sessionWithEx.exercises.flatMap { it.sets }.filter { it.isCompleted }
        if (allCompletedSets.size <= 1 && allCompletedSets.any { it.id == setId }) {
            return@withTransaction Result.failure(
                IllegalStateException("Cannot delete the only completed set. Delete the entire workout instead.")
            )
        }

        require(sessionWithEx.exercises.flatMap { it.sets }.any { it.id == setId }) { "Set is not in this workout" }
        setDao.deleteSetById(setId)
        exerciseDao.deleteEmptyExercisesForSession(sessionId)

        val session = sessionDao.getSessionById(sessionId)
        if (session != null) {
            sessionDao.updateSession(session.copy(updatedAtEpochMs = System.currentTimeMillis()))
        }

        queueCompleted(sessionId)
        Result.success(Unit)
    }

    private suspend fun queueCompleted(id: String?) {
        val entity=id?.let { sessionDao.getSessionById(it) } ?: return
        if(entity.status != "COMPLETED") return
        val graph=checkNotNull(sessionDao.getSessionWithExercises(entity.id))
        require(graph.exercises.flatMap { it.sets }.any { it.isCompleted }) { "Delete the workout instead of its last completed set" }
        sessionDao.updateSession(entity.copy(updatedAtEpochMs=maxOf(System.currentTimeMillis(),entity.updatedAtEpochMs+1)))
        com.sprint.health.data.sync.TrainingGraph.enqueue(database,SyncEntityType.WORKOUT_SESSION,entity.id)
    }

    override fun getCompletedWorkouts(): Flow<List<WorkoutSession>> {
        return sessionDao.observeCompletedSessionsWithExercises().map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun getCompletedWorkoutById(id: String): Flow<WorkoutSession?> {
        return sessionDao.observeSessionWithExercises(id).map { it?.toDomain() }
    }

    override suspend fun getCompletedWorkoutSnapshot(id: String): WorkoutSession? {
        return sessionDao.getSessionWithExercises(id)?.toDomain()
    }

    override suspend fun getPreviousPerformance(exerciseCatalogId: String): List<PreviousSetPerformance> {
        val sets = setDao.getPreviousCompletedSets(exerciseCatalogId)
        return sets.map { s ->
            PreviousSetPerformance(
                setNumber = s.setNumber,
                weightGrams = s.weightGrams,
                reps = s.reps,
                durationSeconds = s.durationSeconds
            )
        }
    }

    override suspend fun getExerciseProgression(
        exerciseCatalogId: String,
        exerciseName: String
    ): ExerciseProgression {
        val maxWeight = setDao.getMaxWeightGrams(exerciseCatalogId)
        val maxReps = setDao.getMaxReps(exerciseCatalogId)
        val maxVolume = setDao.getMaxSetVolume(exerciseCatalogId)?.toLong()

        // Get completed sessions containing this exercise
        val allCompleted = sessionDao.getCompletedSessionsWithExercises()
        val historyRecords = mutableListOf<ExerciseHistoryRecord>()
        var totalSets = 0

        for (sessionWithEx in allCompleted) {
            val matchingEx = sessionWithEx.exercises.firstOrNull { it.exercise.exerciseCatalogId == exerciseCatalogId }
                ?: continue
            val completedSets = matchingEx.sets.filter { it.isCompleted }.map { it.toDomain() }
            if (completedSets.isNotEmpty()) {
                totalSets += completedSets.size
                val maxSetWeight = completedSets.mapNotNull { it.weightGrams }.maxOrNull()
                val totalReps = completedSets.mapNotNull { it.reps }.sum()

                historyRecords.add(
                    ExerciseHistoryRecord(
                        workoutId = sessionWithEx.session.id,
                        workoutTitle = sessionWithEx.session.title,
                        date = LocalDate.parse(sessionWithEx.session.localDate),
                        sets = completedSets,
                        maxWeightGrams = maxSetWeight,
                        totalReps = totalReps
                    )
                )
            }
        }

        return ExerciseProgression(
            exerciseCatalogId = exerciseCatalogId,
            exerciseName = exerciseName,
            heaviestWeightGrams = maxWeight,
            maxReps = maxReps,
            bestSetVolumeGrams = maxVolume,
            totalCompletedSets = totalSets,
            history = historyRecords.sortedByDescending { it.date }
        )
    }

    override suspend fun getWorkoutMetricsForPeriod(
        startDate: LocalDate,
        endDate: LocalDate
    ): WorkoutPeriodMetrics {
        val sessions = sessionDao.getCompletedSessionsBetweenDates(startDate.toString(), endDate.toString())
        val distinctDates = sessionDao.getCompletedDatesBetweenDates(startDate.toString(), endDate.toString())

        val totalDuration = sessions.sumOf { it.elapsedSeconds }

        // Compute volume
        var totalVolumeKg = 0.0
        for (sess in sessions) {
            val sets = setDao.getSetsForSession(sess.id)
            totalVolumeKg += WorkoutVolumeCalculator.calculateSessionVolumeKg(sets.map { it.toDomain() })
        }

        return WorkoutPeriodMetrics(
            totalWorkouts = sessions.size,
            totalDurationSeconds = totalDuration,
            workoutDaysCount = distinctDates.size,
            totalVolumeKg = totalVolumeKg
        )
    }

    // Mapping helpers
    private fun WorkoutSessionWithExercises.toDomain(): WorkoutSession {
        val domainExercises = exercises.sortedBy { it.exercise.displayOrder }.map { exWithSets ->
            exWithSets.exercise.toDomain(exWithSets.sets.sortedBy { it.setNumber }.map { it.toDomain() })
        }
        return session.toDomain(domainExercises)
    }

    private fun WorkoutSessionEntity.toDomain(exercises: List<WorkoutExercise>): WorkoutSession {
        return WorkoutSession(
            id = id,
            title = title,
            status = try { WorkoutStatus.valueOf(status) } catch (_: Exception) { WorkoutStatus.ACTIVE },
            startTimeEpochMs = startTimeEpochMs,
            endTimeEpochMs = endTimeEpochMs,
            elapsedSeconds = elapsedSeconds,
            lastActiveEpochMs = lastActiveEpochMs,
            localDate = LocalDate.parse(localDate),
            timeZoneId = try { ZoneId.of(timeZoneId) } catch (_: Exception) { ZoneId.systemDefault() },
            notes = notes,
            routineId = routineId,
            exercises = exercises,
            createdAtEpochMs = createdAtEpochMs,
            updatedAtEpochMs = updatedAtEpochMs
        )
    }

    private fun WorkoutExerciseEntity.toDomain(sets: List<WorkoutSet>): WorkoutExercise {
        return WorkoutExercise(
            id = id,
            sessionId = sessionId,
            exerciseCatalogId = exerciseCatalogId,
            exerciseNameSnapshot = exerciseNameSnapshot,
            displayOrder = displayOrder,
            measurementType = try { WorkoutMeasurementType.valueOf(measurementType) } catch (_: Exception) { WorkoutMeasurementType.WEIGHT_AND_REPS },
            notes = notes,
            sets = sets
        )
    }

    private fun WorkoutSetEntity.toDomain(): WorkoutSet {
        return WorkoutSet(
            id = id,
            exerciseId = exerciseId,
            setNumber = setNumber,
            setCategory = try { WorkoutSetCategory.valueOf(setCategory) } catch (_: Exception) { WorkoutSetCategory.NORMAL },
            weightGrams = weightGrams,
            reps = reps,
            durationSeconds = durationSeconds,
            distanceMeters = distanceMeters,
            isCompleted = isCompleted,
            completedAtEpochMs = completedAtEpochMs,
            rpe = rpe
        )
    }
}
