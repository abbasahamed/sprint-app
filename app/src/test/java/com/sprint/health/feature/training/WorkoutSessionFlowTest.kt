package com.sprint.health.feature.training

import com.sprint.health.data.workout.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class WorkoutSessionFlowTest {

    private class FakeWorkoutRepository : WorkoutRepository {
        val sessions = mutableListOf<WorkoutSession>()
        private val activeSessionFlow = MutableStateFlow<WorkoutSession?>(null)

        private fun notifyChange() {
            activeSessionFlow.value = sessions.find { it.status != WorkoutStatus.COMPLETED }
        }

        override fun getActiveSession(): Flow<WorkoutSession?> = activeSessionFlow

        override suspend fun getActiveSessionSnapshot(): WorkoutSession? =
            sessions.find { it.status != WorkoutStatus.COMPLETED }

        override suspend fun startEmptySession(title: String, date: LocalDate, timeZoneId: ZoneId): WorkoutSession {
            getActiveSessionSnapshot()?.let { return it }
            val now = System.currentTimeMillis()
            val session = WorkoutSession(
                id = UUID.randomUUID().toString(),
                title = title,
                status = WorkoutStatus.ACTIVE,
                startTimeEpochMs = now,
                elapsedSeconds = 0L,
                localDate = date,
                timeZoneId = timeZoneId
            )
            sessions.add(session)
            notifyChange()
            return session
        }

        override suspend fun startFromRoutine(routine: WorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession {
            getActiveSessionSnapshot()?.let { return it }
            val session = startEmptySession(routine.name, date, timeZoneId)
            val updatedExercises = routine.exercises.mapIndexed { idx, config ->
                WorkoutExercise(
                    id = UUID.randomUUID().toString(),
                    sessionId = session.id,
                    exerciseCatalogId = config.exerciseId,
                    exerciseNameSnapshot = config.exerciseId,
                    displayOrder = idx
                )
            }
            val withExercises = session.copy(exercises = updatedExercises)
            sessions.removeAll { it.id == session.id }
            sessions.add(withExercises)
            notifyChange()
            return withExercises
        }

        override suspend fun startFromCustomRoutine(routine: CustomWorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession {
            return startEmptySession(routine.name, date, timeZoneId)
        }

        override suspend fun addExerciseToSession(sessionId: String, exerciseCatalogId: String, name: String, measurementType: WorkoutMeasurementType): WorkoutExercise {
            val session = sessions.find { it.id == sessionId } ?: error("Session not found")
            val exercise = WorkoutExercise(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                exerciseCatalogId = exerciseCatalogId,
                exerciseNameSnapshot = name,
                displayOrder = session.exercises.size,
                measurementType = measurementType
            )
            val updated = session.copy(exercises = session.exercises + exercise)
            sessions.removeAll { it.id == sessionId }
            sessions.add(updated)
            notifyChange()
            return exercise
        }

        override suspend fun removeExerciseFromSession(exerciseId: String) {
            val session = sessions.find { it.exercises.any { e -> e.id == exerciseId } } ?: return
            val updated = session.copy(exercises = session.exercises.filterNot { it.id == exerciseId })
            sessions.removeAll { it.id == session.id }
            sessions.add(updated)
            notifyChange()
        }

        override suspend fun reorderExercises(sessionId: String, orderedExerciseIds: List<String>) {}

        override suspend fun addSetToExercise(exerciseId: String, category: WorkoutSetCategory, weightGrams: Int?, reps: Int?, durationSeconds: Int?): WorkoutSet {
            val session = sessions.find { it.exercises.any { e -> e.id == exerciseId } } ?: error("Exercise not found")
            val exercise = session.exercises.find { it.id == exerciseId }!!
            val newSet = WorkoutSet(
                id = UUID.randomUUID().toString(),
                exerciseId = exerciseId,
                setNumber = exercise.sets.size + 1,
                setCategory = category,
                weightGrams = weightGrams,
                reps = reps,
                isCompleted = false
            )
            val updatedExercises = session.exercises.map { ex ->
                if (ex.id == exerciseId) ex.copy(sets = ex.sets + newSet) else ex
            }
            sessions.removeAll { it.id == session.id }
            sessions.add(session.copy(exercises = updatedExercises))
            notifyChange()
            return newSet
        }

        override suspend fun updateSet(set: WorkoutSet) {
            val session = sessions.find { it.exercises.any { e -> e.sets.any { s -> s.id == set.id } } } ?: return
            val updatedExercises = session.exercises.map { ex ->
                ex.copy(sets = ex.sets.map { if (it.id == set.id) set else it })
            }
            sessions.removeAll { it.id == session.id }
            sessions.add(session.copy(exercises = updatedExercises))
            notifyChange()
        }

        override suspend fun removeSet(setId: String) {
            val session = sessions.find { it.exercises.any { e -> e.sets.any { s -> s.id == setId } } } ?: return
            val updatedExercises = session.exercises.map { ex ->
                ex.copy(sets = ex.sets.filterNot { it.id == setId })
            }
            sessions.removeAll { it.id == session.id }
            sessions.add(session.copy(exercises = updatedExercises))
            notifyChange()
        }

        override suspend fun toggleSetCompletion(setId: String, completed: Boolean) {
            val session = sessions.find { it.exercises.any { e -> e.sets.any { s -> s.id == setId } } } ?: return
            val target = session.exercises.flatMap { it.sets }.find { it.id == setId } ?: return
            updateSet(target.copy(isCompleted = completed, completedAtEpochMs = if (completed) System.currentTimeMillis() else null))
        }

        override suspend fun updateSessionStatus(sessionId: String, status: WorkoutStatus, elapsedSeconds: Long) {
            val session = sessions.find { it.id == sessionId } ?: return
            val updated = session.copy(status = status, elapsedSeconds = elapsedSeconds)
            sessions.removeAll { it.id == sessionId }
            sessions.add(updated)
            notifyChange()
        }

        override suspend fun updateSessionTitle(sessionId: String, title: String) {
            val session = sessions.find { it.id == sessionId } ?: return
            val updated = session.copy(title = title)
            sessions.removeAll { it.id == sessionId }
            sessions.add(updated)
            notifyChange()
        }

        override suspend fun updateSessionNotes(sessionId: String, notes: String?) {
            val session = sessions.find { it.id == sessionId } ?: return
            val updated = session.copy(notes = notes)
            sessions.removeAll { it.id == sessionId }
            sessions.add(updated)
            notifyChange()
        }

        override suspend fun finishSession(sessionId: String, elapsedSeconds: Long, endEpochMs: Long): Result<WorkoutSession> {
            val session = sessions.find { it.id == sessionId } ?: return Result.failure(Exception("Session not found"))
            val completedSets = session.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
            if (completedSets == 0) return Result.failure(IllegalStateException("No completed sets"))
            val finished = session.copy(
                status = WorkoutStatus.COMPLETED,
                elapsedSeconds = elapsedSeconds,
                endTimeEpochMs = endEpochMs
            )
            sessions.removeAll { it.id == sessionId }
            sessions.add(finished)
            notifyChange()
            return Result.success(finished)
        }

        override suspend fun discardSession(sessionId: String) {
            sessions.removeAll { it.id == sessionId }
            notifyChange()
        }

        override suspend fun deleteCompletedWorkout(sessionId: String) {
            sessions.removeAll { it.id == sessionId }
            notifyChange()
        }

        override suspend fun updateCompletedWorkout(session: WorkoutSession, exercises: List<WorkoutExercise>) {}

        override suspend fun updateHistoricalSet(
            sessionId: String,
            setId: String,
            weightGrams: Int?,
            reps: Int?,
            durationSeconds: Int?,
            distanceMeters: Int?
        ): Result<WorkoutSet> {
            if ((weightGrams != null && weightGrams < 0) || (reps != null && reps < 0)) {
                return Result.failure(IllegalArgumentException("Negative values not permitted"))
            }
            val session = sessions.find { it.id == sessionId } ?: return Result.failure(Exception("Session not found"))
            var updatedSet: WorkoutSet? = null
            val updatedEx = session.exercises.map { ex ->
                val newSets = ex.sets.map { s ->
                    if (s.id == setId) {
                        val u = s.copy(
                            weightGrams = weightGrams,
                            reps = reps,
                            durationSeconds = durationSeconds,
                            distanceMeters = distanceMeters
                        )
                        updatedSet = u
                        u
                    } else s
                }
                ex.copy(sets = newSets)
            }
            if (updatedSet == null) return Result.failure(Exception("Set not found"))
            sessions.removeAll { it.id == sessionId }
            sessions.add(session.copy(exercises = updatedEx))
            notifyChange()
            return Result.success(updatedSet!!)
        }

        override suspend fun deleteHistoricalSet(sessionId: String, setId: String): Result<Unit> {
            val session = sessions.find { it.id == sessionId } ?: return Result.failure(Exception("Session not found"))
            val allCompleted = session.exercises.flatMap { it.sets }.filter { it.isCompleted }
            if (allCompleted.size <= 1 && allCompleted.any { it.id == setId }) {
                return Result.failure(IllegalStateException("Cannot delete only completed set"))
            }
            val updatedEx = session.exercises.map { ex ->
                ex.copy(sets = ex.sets.filterNot { it.id == setId })
            }.filter { it.sets.isNotEmpty() }
            sessions.removeAll { it.id == sessionId }
            sessions.add(session.copy(exercises = updatedEx))
            notifyChange()
            return Result.success(Unit)
        }

        override fun getCompletedWorkouts(): Flow<List<WorkoutSession>> =
            flowOf(sessions.filter { it.status == WorkoutStatus.COMPLETED })

        override fun getCompletedWorkoutById(id: String): Flow<WorkoutSession?> =
            flowOf(sessions.find { it.id == id && it.status == WorkoutStatus.COMPLETED })

        override suspend fun getCompletedWorkoutSnapshot(id: String): WorkoutSession? =
            sessions.find { it.id == id && it.status == WorkoutStatus.COMPLETED }

        override suspend fun getPreviousPerformance(exerciseCatalogId: String): List<PreviousSetPerformance> {
            val lastCompleted = sessions.filter { it.status == WorkoutStatus.COMPLETED }
                .sortedByDescending { it.endTimeEpochMs ?: it.startTimeEpochMs }
                .firstOrNull { session -> session.exercises.any { it.exerciseCatalogId == exerciseCatalogId } } ?: return emptyList()

            val exercise = lastCompleted.exercises.find { it.exerciseCatalogId == exerciseCatalogId } ?: return emptyList()
            return exercise.sets.filter { it.isCompleted }.map {
                PreviousSetPerformance(it.setNumber, it.weightGrams, it.reps, it.durationSeconds)
            }
        }

        override suspend fun getExerciseProgression(exerciseCatalogId: String, exerciseName: String): ExerciseProgression {
            val completed = sessions.filter { it.status == WorkoutStatus.COMPLETED }
            val matchingExercises = completed.flatMap { it.exercises }.filter { it.exerciseCatalogId == exerciseCatalogId }
            val allWorkingSets = matchingExercises.flatMap { it.sets }
                .filter { it.isCompleted && it.setCategory != WorkoutSetCategory.WARMUP }

            val maxWeight = allWorkingSets.mapNotNull { it.weightGrams }.maxOrNull()
            val maxReps = allWorkingSets.mapNotNull { it.reps }.maxOrNull()
            val bestVolume = allWorkingSets.map { (it.weightGrams ?: 0).toLong() * (it.reps ?: 0) }.maxOrNull()

            val historyRecords = completed.mapNotNull { sess ->
                val ex = sess.exercises.find { it.exerciseCatalogId == exerciseCatalogId } ?: return@mapNotNull null
                val compSets = ex.sets.filter { it.isCompleted }
                if (compSets.isEmpty()) return@mapNotNull null
                ExerciseHistoryRecord(
                    workoutId = sess.id,
                    workoutTitle = sess.title,
                    date = sess.localDate,
                    sets = compSets,
                    maxWeightGrams = compSets.mapNotNull { it.weightGrams }.maxOrNull(),
                    totalReps = compSets.mapNotNull { it.reps }.sum()
                )
            }

            return ExerciseProgression(
                exerciseCatalogId = exerciseCatalogId,
                exerciseName = exerciseName,
                heaviestWeightGrams = maxWeight,
                maxReps = maxReps,
                bestSetVolumeGrams = bestVolume,
                totalCompletedSets = allWorkingSets.size,
                history = historyRecords
            )
        }

        override suspend fun getWorkoutMetricsForPeriod(startDate: LocalDate, endDate: LocalDate): WorkoutPeriodMetrics {
            val matching = sessions.filter { it.status == WorkoutStatus.COMPLETED && it.localDate in startDate..endDate }
            val totalSecs = matching.sumOf { it.elapsedSeconds }
            val totalGrams = matching.sumOf { s ->
                s.exercises.flatMap { it.sets }.filter { it.isCompleted }.sumOf { (it.weightGrams ?: 0).toLong() * (it.reps ?: 0) }
            }
            val days = matching.map { it.localDate }.distinct().size
            return WorkoutPeriodMetrics(
                totalWorkouts = matching.size,
                totalDurationSeconds = totalSecs,
                workoutDaysCount = days,
                totalVolumeKg = totalGrams / 1000.0
            )
        }
    }

    private class FakeRoutineRepository : RoutineRepository {
        val routines = mutableListOf<CustomWorkoutRoutine>()
        private val flow = MutableStateFlow<List<CustomWorkoutRoutine>>(emptyList())

        override fun getCustomRoutines(): Flow<List<CustomWorkoutRoutine>> = flow
        override fun getCustomRoutineById(id: String): Flow<CustomWorkoutRoutine?> = flow.map { it.find { r -> r.id == id } }
        override suspend fun getCustomRoutineSnapshot(id: String): CustomWorkoutRoutine? = routines.find { it.id == id }
        override suspend fun saveCustomRoutine(routine: CustomWorkoutRoutine): String {
            routines.removeAll { it.id == routine.id }
            routines.add(routine)
            flow.value = routines.toList()
            return routine.id
        }
        override suspend fun deleteCustomRoutine(id: String) {
            routines.removeAll { it.id == id }
            flow.value = routines.toList()
        }
    }

    @Test
    fun fullWorkoutSessionLifecycleAndOneActivePolicy() = runBlocking {
        val repo = FakeWorkoutRepository()
        val routineRepo = FakeRoutineRepository()
        val scope = CoroutineScope(Dispatchers.Default)
        val vm = TrainingViewModel(workoutRepository = repo, routineRepository = routineRepo, customScope = scope)

        // 1. Start empty workout
        vm.startEmptyWorkout("Leg Day Test")
        kotlinx.coroutines.delay(50)

        val active = vm.uiState.value.activeWorkoutSession
        assertNotNull(active)
        assertEquals("Leg Day Test", active!!.title)
        assertEquals(WorkoutStatus.ACTIVE, active.status)

        // 2. One-active-workout policy: starting second workout returns existing active session
        vm.startEmptyWorkout("Another Workout")
        kotlinx.coroutines.delay(50)
        assertEquals("Leg Day Test", vm.uiState.value.activeWorkoutSession!!.title)

        // 3. Add exercise and sets
        val squat = ExerciseCatalog.getById("goblet_squat")!!
        vm.addExerciseToActiveWorkout(squat)
        kotlinx.coroutines.delay(50)

        val sessionWithEx = vm.uiState.value.activeWorkoutSession!!
        assertEquals(1, sessionWithEx.exercises.size)
        val ex = sessionWithEx.exercises[0]
        assertEquals("goblet_squat", ex.exerciseCatalogId)

        // Add an extra set
        vm.addSet(ex.id)
        kotlinx.coroutines.delay(50)
        val exWithSets = vm.uiState.value.activeWorkoutSession!!.exercises[0]
        assertTrue(exWithSets.sets.size >= 2)

        // 4. Update set weight and reps
        val firstSet = exWithSets.sets[0]
        vm.updateSet(firstSet.copy(weightGrams = 100000, reps = 8))
        kotlinx.coroutines.delay(50)

        val updatedSet = vm.uiState.value.activeWorkoutSession!!.exercises[0].sets[0]
        assertEquals(100000, updatedSet.weightGrams)
        assertEquals(8, updatedSet.reps)

        // 5. Complete set and verify rest timer triggers
        vm.toggleSetComplete(updatedSet, true, restSeconds = 45)
        kotlinx.coroutines.delay(50)
        assertTrue(vm.uiState.value.activeWorkoutSession!!.exercises[0].sets[0].isCompleted)
        assertEquals(45, vm.uiState.value.restTimerRemainingSeconds)

        // Skip rest timer
        vm.skipRestTimer()
        assertNull(vm.uiState.value.restTimerRemainingSeconds)

        // 6. Pause and resume
        vm.togglePause()
        kotlinx.coroutines.delay(50)
        assertEquals(WorkoutStatus.PAUSED, vm.uiState.value.activeWorkoutSession!!.status)

        vm.togglePause()
        kotlinx.coroutines.delay(50)
        assertEquals(WorkoutStatus.ACTIVE, vm.uiState.value.activeWorkoutSession!!.status)

        // 7. Finish workout
        var finished = false
        vm.finishWorkout { success, _ -> finished = success }
        kotlinx.coroutines.delay(50)
        assertTrue(finished)
        assertNull(vm.uiState.value.activeWorkoutSession)

        val summary = vm.uiState.value.lastSummary
        assertNotNull(summary)
        assertEquals("Leg Day Test", summary!!.routineName)
        assertEquals(1, summary.totalSetsCompleted)
        assertEquals(8, summary.totalReps)
        assertEquals(800.0, summary.totalVolumeKg, 0.01) // 100kg × 8 reps = 800 kg

        // 8. Completed workouts in repo
        assertEquals(1, repo.sessions.size)
        assertEquals(WorkoutStatus.COMPLETED, repo.sessions[0].status)
    }

    @Test
    fun cannotFinishWorkoutWithoutAnyCompletedSets() = runBlocking {
        val repo = FakeWorkoutRepository()
        val routineRepo = FakeRoutineRepository()
        val scope = CoroutineScope(Dispatchers.Default)
        val vm = TrainingViewModel(workoutRepository = repo, routineRepository = routineRepo, customScope = scope)

        vm.startEmptyWorkout("Empty Workout")
        kotlinx.coroutines.delay(50)

        var finished = false
        var errorMsg: String? = null
        vm.finishWorkout { success, err ->
            finished = success
            errorMsg = err
        }
        kotlinx.coroutines.delay(50)

        assertFalse(finished)
        assertNotNull(errorMsg)
        assertNotNull(vm.uiState.value.activeWorkoutSession)
    }

    @Test
    fun discardWorkoutPermanentlyDeletesSession() = runBlocking {
        val repo = FakeWorkoutRepository()
        val routineRepo = FakeRoutineRepository()
        val scope = CoroutineScope(Dispatchers.Default)
        val vm = TrainingViewModel(workoutRepository = repo, routineRepository = routineRepo, customScope = scope)

        vm.startEmptyWorkout("Discard Test")
        kotlinx.coroutines.delay(50)
        assertEquals(1, repo.sessions.size)

        vm.discardWorkout()
        kotlinx.coroutines.delay(50)
        assertNull(vm.uiState.value.activeWorkoutSession)
        assertEquals(0, repo.sessions.size)
    }

    @Test
    fun customRoutineBuilderAndSaving() = runBlocking {
        val routineRepo = FakeRoutineRepository()
        val scope = CoroutineScope(Dispatchers.Default)
        val vm = CustomRoutineViewModel(routineRepository = routineRepo, customScope = scope)

        vm.setName("Push Heavy")
        vm.setDescription("Chest, shoulders and triceps focus")

        val bench = ExerciseCatalog.getById("barbell_bench_press")!!
        val press = ExerciseCatalog.getById("dumbbell_shoulder_press")!!
        vm.addExercise(bench)
        vm.addExercise(press)

        assertEquals(2, vm.uiState.value.exercises.size)
        assertEquals("Push Heavy", vm.uiState.value.name)

        var savedId: String? = null
        vm.saveRoutine { id -> savedId = id }
        kotlinx.coroutines.delay(50)

        assertNotNull(savedId)
        assertEquals(1, routineRepo.routines.size)
        assertEquals("Push Heavy", routineRepo.routines[0].name)
        assertEquals(2, routineRepo.routines[0].exercises.size)
    }

    @Test
    fun workoutMetricsAggregationAcrossPeriod() = runBlocking {
        val repo = FakeWorkoutRepository()
        val today = LocalDate.now()

        // Create completed workout today with 1000 kg volume
        val s1 = repo.startEmptySession("Workout 1", today)
        val ex1 = repo.addExerciseToSession(s1.id, "bench", "Bench Press", WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set1 = repo.addSetToExercise(ex1.id, weightGrams = 100000, reps = 10) // 100kg × 10 = 1000kg
        repo.toggleSetCompletion(set1.id, true)
        repo.finishSession(s1.id, elapsedSeconds = 3600L)

        val metrics = repo.getWorkoutMetricsForPeriod(today.minusDays(6), today)
        assertEquals(1, metrics.totalWorkouts)
        assertEquals(3600L, metrics.totalDurationSeconds)
        assertEquals(1000.0, metrics.totalVolumeKg, 0.01)
        assertEquals(1, metrics.workoutDaysCount)
    }

    @Test
    fun testPreserveExactCanonicalGramsWhenEditingRepsOnly() = runBlocking {
        val repo = FakeWorkoutRepository()
        val session = repo.startEmptySession("Chest Day")
        val ex = repo.addExerciseToSession(session.id, "barbell_bench_press", "Bench Press", WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set = repo.addSetToExercise(ex.id, WorkoutSetCategory.NORMAL, weightGrams = 74550, reps = 10)
        repo.toggleSetCompletion(set.id, true)
        repo.finishSession(session.id, 1800L)

        // Historical edit: reps changed from 10 to 12, weight untouched
        val editResult = repo.updateHistoricalSet(
            sessionId = session.id,
            setId = set.id,
            weightGrams = 74550, // exact canonical integer grams preserved
            reps = 12,
            durationSeconds = null,
            distanceMeters = null
        )
        assertTrue(editResult.isSuccess)
        val updated = editResult.getOrThrow()
        assertEquals(74550, updated.weightGrams)
        assertEquals(12, updated.reps)
    }

    @Test
    fun testOneActiveWorkoutConcurrency() = runBlocking {
        val repo = FakeWorkoutRepository()
        val s1 = repo.startEmptySession("Workout 1")
        val s2 = repo.startEmptySession("Workout 2")
        val routine = WorkoutRoutines.allRoutines.first()
        val s3 = repo.startFromRoutine(routine)

        assertEquals(s1.id, s2.id)
        assertEquals(s1.id, s3.id)
        assertEquals(1, repo.sessions.size)
    }

    @Test
    fun testWarmupSetsExcludedFromPRs() = runBlocking {
        val repo = FakeWorkoutRepository()
        val session = repo.startEmptySession("PR Test")
        val ex = repo.addExerciseToSession(session.id, "barbell_bench_press", "Bench Press", WorkoutMeasurementType.WEIGHT_AND_REPS)

        // Warmup set with 120kg (120,000g)
        val warmupSet = repo.addSetToExercise(ex.id, WorkoutSetCategory.WARMUP, weightGrams = 120000, reps = 5)
        repo.toggleSetCompletion(warmupSet.id, true)

        // Working set with 100kg (100,000g)
        val workingSet = repo.addSetToExercise(ex.id, WorkoutSetCategory.NORMAL, weightGrams = 100000, reps = 8)
        repo.toggleSetCompletion(workingSet.id, true)

        repo.finishSession(session.id, 1800L)

        val progression = repo.getExerciseProgression("barbell_bench_press", "Bench Press")
        // Must be 100,000g, NOT 120,000g
        assertEquals(100000, progression.heaviestWeightGrams)
        assertEquals(8, progression.maxReps)
    }

    @Test
    fun testEstimated1RMFormulaAndRange() = runBlocking {
        val repo = FakeWorkoutRepository()
        val session = repo.startEmptySession("1RM Test")
        val ex = repo.addExerciseToSession(session.id, "barbell_bench_press", "Bench Press", WorkoutMeasurementType.WEIGHT_AND_REPS)

        // Working set: 100kg for 5 reps -> Epley 1RM = 100 * (1 + 5/30) = 116.666... kg
        val set = repo.addSetToExercise(ex.id, WorkoutSetCategory.NORMAL, weightGrams = 100000, reps = 5)
        repo.toggleSetCompletion(set.id, true)
        repo.finishSession(session.id, 1800L)

        val scope = CoroutineScope(Dispatchers.Default)
        val vm = ExerciseProgressionViewModel(repo, customScope = scope)
        vm.loadProgression("barbell_bench_press", "Bench Press")
        kotlinx.coroutines.delay(50)

        val state = vm.uiState.value
        assertNotNull(state.estimated1RMKg)
        assertEquals(116.67, state.estimated1RMKg!!, 0.05)

        // Bodyweight exercise should have null 1RM
        val s2 = repo.startEmptySession("Pullup Test")
        val exPullup = repo.addExerciseToSession(s2.id, "pull_up", "Pull-up", WorkoutMeasurementType.BODYWEIGHT_REPS)
        val setPullup = repo.addSetToExercise(exPullup.id, WorkoutSetCategory.NORMAL, weightGrams = null, reps = 10)
        repo.toggleSetCompletion(setPullup.id, true)
        repo.finishSession(s2.id, 1200L)

        val vmPullup = ExerciseProgressionViewModel(repo, customScope = scope)
        vmPullup.loadProgression("pull_up", "Pull-up")
        kotlinx.coroutines.delay(50)
        assertNull(vmPullup.uiState.value.estimated1RMKg)
    }

    @Test
    fun testHistoricalSetEditUpdatesPRDownward() = runBlocking {
        val repo = FakeWorkoutRepository()
        val session = repo.startEmptySession("Squat Day")
        val ex = repo.addExerciseToSession(session.id, "barbell_back_squat", "Squat", WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set = repo.addSetToExercise(ex.id, WorkoutSetCategory.NORMAL, weightGrams = 140000, reps = 5)
        repo.toggleSetCompletion(set.id, true)
        repo.finishSession(session.id, 2400L)

        var progression = repo.getExerciseProgression("barbell_back_squat", "Squat")
        assertEquals(140000, progression.heaviestWeightGrams)

        // Edit set downward from 140kg to 120kg
        repo.updateHistoricalSet(session.id, set.id, weightGrams = 120000, reps = 5, durationSeconds = null, distanceMeters = null)

        progression = repo.getExerciseProgression("barbell_back_squat", "Squat")
        assertEquals(120000, progression.heaviestWeightGrams)
    }

    @Test
    fun testDeletePRWorkoutUpdatesSummary() = runBlocking {
        val repo = FakeWorkoutRepository()

        // Workout 1: 100kg
        val s1 = repo.startEmptySession("Squat 1")
        val ex1 = repo.addExerciseToSession(s1.id, "barbell_back_squat", "Squat", WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set1 = repo.addSetToExercise(ex1.id, WorkoutSetCategory.NORMAL, weightGrams = 100000, reps = 5)
        repo.toggleSetCompletion(set1.id, true)
        repo.finishSession(s1.id, 1800L)

        // Workout 2: 140kg (New PR)
        val s2 = repo.startEmptySession("Squat 2")
        val ex2 = repo.addExerciseToSession(s2.id, "barbell_back_squat", "Squat", WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set2 = repo.addSetToExercise(ex2.id, WorkoutSetCategory.NORMAL, weightGrams = 140000, reps = 5)
        repo.toggleSetCompletion(set2.id, true)
        repo.finishSession(s2.id, 1800L)

        var prog = repo.getExerciseProgression("barbell_back_squat", "Squat")
        assertEquals(140000, prog.heaviestWeightGrams)

        // Delete Workout 2
        repo.deleteCompletedWorkout(s2.id)

        prog = repo.getExerciseProgression("barbell_back_squat", "Squat")
        assertEquals(100000, prog.heaviestWeightGrams)
    }

    @Test
    fun testRestTimerTargetDeadlineAndSkip() = runBlocking {
        val repo = FakeWorkoutRepository()
        val routineRepo = FakeRoutineRepository()
        val scope = CoroutineScope(Dispatchers.Default)
        val vm = TrainingViewModel(workoutRepository = repo, routineRepository = routineRepo, customScope = scope)

        vm.startRestTimer(60)
        assertEquals(60, vm.uiState.value.restTimerRemainingSeconds)

        vm.skipRestTimer()
        assertNull(vm.uiState.value.restTimerRemainingSeconds)
    }

    @Test
    fun testImmutableRoutineSnapshotIsolation() = runBlocking {
        val routineRepo = FakeRoutineRepository()
        val workoutRepo = FakeWorkoutRepository()

        val squatEx = ExerciseCatalog.getById("goblet_squat")!!
        val routine = CustomWorkoutRoutine(
            id = "leg_routine",
            name = "Leg Day",
            description = "Quads focus",
            targetMuscles = listOf(MuscleGroup.Legs),
            equipment = "Kettlebell",
            difficulty = Difficulty.Beginner,
            estimatedMinutes = 30,
            isCustom = true,
            exercises = listOf(
                CustomRoutineExercise(
                    id = "cre-1",
                    routineId = "leg_routine",
                    exerciseCatalogId = squatEx.id,
                    exerciseName = squatEx.name,
                    displayOrder = 0,
                    targetSets = 3,
                    targetRepsOrDuration = "10 reps",
                    restSeconds = 60,
                    sets = emptyList()
                )
            )
        )
        routineRepo.saveCustomRoutine(routine)

        // Start workout from routine
        val session = workoutRepo.startFromCustomRoutine(routine)
        val addedEx = workoutRepo.addExerciseToSession(session.id, squatEx.id, squatEx.name, WorkoutMeasurementType.WEIGHT_AND_REPS)
        val set1 = workoutRepo.addSetToExercise(addedEx.id, WorkoutSetCategory.NORMAL, weightGrams = 24000, reps = 10)
        workoutRepo.toggleSetCompletion(set1.id, true)

        // Now edit routine in repository
        val modifiedRoutine = routine.copy(name = "Extreme Legs", description = "New description")
        routineRepo.saveCustomRoutine(modifiedRoutine)

        // Active session title and snapshot remain isolated
        val activeSnapshot = workoutRepo.getActiveSessionSnapshot()!!
        assertEquals("Leg Day", activeSnapshot.title)

        // Finish workout
        workoutRepo.finishSession(session.id, 1800L)

        // Now delete custom routine completely
        routineRepo.deleteCustomRoutine(routine.id)
        assertNull(routineRepo.getCustomRoutineSnapshot(routine.id))

        // Completed workout remains intact in workout history
        val completed = workoutRepo.getCompletedWorkoutSnapshot(session.id)
        assertNotNull(completed)
        assertEquals("Leg Day", completed!!.title)
        assertEquals(1, completed.exercises.size)
    }
}
