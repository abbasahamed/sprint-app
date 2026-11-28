package com.sprint.health.data.local

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.local.dao.BodyWeightEntryDao
import com.sprint.health.data.local.dao.HydrationEntryDao
import com.sprint.health.data.local.dao.HydrationGoalDao
import com.sprint.health.data.local.dao.StepGoalDao
import com.sprint.health.data.local.dao.WorkoutExerciseDao
import com.sprint.health.data.local.dao.WorkoutRoutineDao
import com.sprint.health.data.local.dao.WorkoutSessionDao
import com.sprint.health.data.local.dao.WorkoutSetDao
import com.sprint.health.data.local.entity.BodyWeightEntryEntity
import com.sprint.health.data.local.entity.HydrationEntryEntity
import com.sprint.health.data.local.entity.HydrationGoalEntity
import com.sprint.health.data.local.entity.StepGoalEntity
import com.sprint.health.data.local.entity.WorkoutExerciseEntity
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.local.entity.WorkoutSetEntity
import com.sprint.health.data.local.entity.RoutineExerciseEntity
import com.sprint.health.data.local.entity.RoutineSetEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class SprintDatabaseTest {

    private lateinit var database: SprintDatabase
    private lateinit var stepGoalDao: StepGoalDao
    private lateinit var hydrationEntryDao: HydrationEntryDao
    private lateinit var hydrationGoalDao: HydrationGoalDao
    private lateinit var bodyWeightEntryDao: BodyWeightEntryDao
    private lateinit var workoutSessionDao: WorkoutSessionDao
    private lateinit var workoutExerciseDao: WorkoutExerciseDao
    private lateinit var workoutSetDao: WorkoutSetDao
    private lateinit var workoutRoutineDao: WorkoutRoutineDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = SprintDatabase.createInMemory(context)
        stepGoalDao = database.stepGoalDao()
        hydrationEntryDao = database.hydrationEntryDao()
        hydrationGoalDao = database.hydrationGoalDao()
        bodyWeightEntryDao = database.bodyWeightEntryDao()
        workoutSessionDao = database.workoutSessionDao()
        workoutExerciseDao = database.workoutExerciseDao()
        workoutSetDao = database.workoutSetDao()
        workoutRoutineDao = database.workoutRoutineDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        database.close()
    }

    @Test
    fun testStepGoalEffectiveDateAndDeterministicResolution() = runBlocking {
        // Goal on 2024-11-10
        stepGoalDao.insertGoal(
            StepGoalEntity(
                id = "goal-1",
                targetSteps = 8000L,
                effectiveDate = "2024-11-10",
                createdAt = 1000L,
                timeZoneId = "UTC"
            )
        )

        // Goal on 2024-11-12
        stepGoalDao.insertGoal(
            StepGoalEntity(
                id = "goal-2",
                targetSteps = 12000L,
                effectiveDate = "2024-11-12",
                createdAt = 2000L,
                timeZoneId = "UTC"
            )
        )

        // Date before first goal -> null
        assertNull(stepGoalDao.getLatestGoalForDate("2024-11-09"))

        // Date between -> 8000
        assertEquals(8000L, stepGoalDao.getLatestGoalForDate("2024-11-10")?.targetSteps)
        assertEquals(8000L, stepGoalDao.getLatestGoalForDate("2024-11-11")?.targetSteps)

        // Date after -> 12000
        assertEquals(12000L, stepGoalDao.getLatestGoalForDate("2024-11-12")?.targetSteps)
        assertEquals(12000L, stepGoalDao.getLatestGoalForDate("2024-11-15")?.targetSteps)

        // Multiple goals on SAME day: later createdAt takes precedence
        stepGoalDao.insertGoal(
            StepGoalEntity(
                id = "goal-3-override",
                targetSteps = 15000L,
                effectiveDate = "2024-11-12",
                createdAt = 3000L,
                timeZoneId = "UTC"
            )
        )
        assertEquals(15000L, stepGoalDao.getLatestGoalForDate("2024-11-12")?.targetSteps)
    }

    @Test
    fun testHydrationEntryInsertDeleteAndVolumeSum() = runBlocking {
        val date = "2024-11-13"

        // Initially no records -> null sum
        assertNull(hydrationEntryDao.getTotalVolumeForDate(date))

        // Insert first entry
        hydrationEntryDao.insertEntry(
            HydrationEntryEntity(
                id = "entry-1",
                amountMl = 250,
                consumedAt = 1000L,
                createdAt = 1000L,
                consumptionDate = date,
                timeZoneId = "UTC"
            )
        )

        assertEquals(250, hydrationEntryDao.getTotalVolumeForDate(date))
        assertEquals(1, hydrationEntryDao.getEntriesForDate(date).size)

        // Insert second entry
        hydrationEntryDao.insertEntry(
            HydrationEntryEntity(
                id = "entry-2",
                amountMl = 500,
                consumedAt = 2000L,
                createdAt = 2000L,
                consumptionDate = date,
                timeZoneId = "UTC"
            )
        )

        assertEquals(750, hydrationEntryDao.getTotalVolumeForDate(date))
        assertEquals(2, hydrationEntryDao.getEntriesForDate(date).size)

        // Delete entry-1
        val deletedRows = hydrationEntryDao.deleteEntryById("entry-1")
        assertEquals(1, deletedRows)

        assertEquals(500, hydrationEntryDao.getTotalVolumeForDate(date))
        val remaining = hydrationEntryDao.getEntriesForDate(date)
        assertEquals(1, remaining.size)
        assertEquals("entry-2", remaining[0].id)

        // Delete entry-2 -> returns to null sum
        hydrationEntryDao.deleteEntryById("entry-2")
        assertNull(hydrationEntryDao.getTotalVolumeForDate(date))
        assertEquals(0, hydrationEntryDao.getEntriesForDate(date).size)
    }

    @Test
    fun testHydrationGoalEffectiveDatedObservation() = runBlocking {
        hydrationGoalDao.insertGoal(
            HydrationGoalEntity(
                id = "h-goal-1",
                targetMl = 3000,
                effectiveDate = "2024-11-10",
                createdAt = 1000L,
                timeZoneId = "UTC"
            )
        )

        val goal = hydrationGoalDao.observeLatestGoalForDate("2024-11-12").first()
        assertNotNull(goal)
        assertEquals(3000, goal?.targetMl)
    }

    @Test
    fun testBodyWeightEntryInsertUpdateDeleteAndQueries() = runBlocking {
        val date1 = "2024-11-13"
        val date2 = "2024-11-14"

        // Initially empty
        assertNull(bodyWeightEntryDao.getLatestEntry())
        assertEquals(0, bodyWeightEntryDao.getAllEntries().size)

        // Insert first entry
        val entry1 = BodyWeightEntryEntity(
            id = "bw-1",
            weightGrams = 74500,
            measuredAt = 1000L,
            measurementDate = date1,
            createdAt = 1000L,
            note = "Morning weigh-in",
            timeZoneId = "UTC"
        )
        bodyWeightEntryDao.insertEntry(entry1)

        val latest = bodyWeightEntryDao.getLatestEntry()
        assertNotNull(latest)
        assertEquals("bw-1", latest?.id)
        assertEquals(74500, latest?.weightGrams)

        // Insert second entry on next date
        val entry2 = BodyWeightEntryEntity(
            id = "bw-2",
            weightGrams = 74200,
            measuredAt = 2000L,
            measurementDate = date2,
            createdAt = 2000L,
            note = "Post-workout",
            timeZoneId = "UTC"
        )
        bodyWeightEntryDao.insertEntry(entry2)

        assertEquals("bw-2", bodyWeightEntryDao.getLatestEntry()?.id)
        assertEquals(2, bodyWeightEntryDao.getAllEntries().size)

        // Query date range
        val rangeEntries = bodyWeightEntryDao.getEntriesBetweenDates(date1, date2)
        assertEquals(2, rangeEntries.size)

        // Update entry1
        val updatedEntry1 = entry1.copy(weightGrams = 74800, note = "Corrected weight")
        bodyWeightEntryDao.updateEntry(updatedEntry1)
        val fetched = bodyWeightEntryDao.getEntryById("bw-1")
        assertEquals(74800, fetched?.weightGrams)
        assertEquals("Corrected weight", fetched?.note)

        // Delete entry1
        val deleted = bodyWeightEntryDao.deleteEntryById("bw-1")
        assertEquals(1, deleted)
        assertEquals(1, bodyWeightEntryDao.getAllEntries().size)
        assertEquals("bw-2", bodyWeightEntryDao.getLatestEntry()?.id)
    }

    @Test
    fun testWorkoutSessionLifecycleAndCascadeDeletion() = runBlocking {
        val now = System.currentTimeMillis()
        val session = WorkoutSessionEntity(
            id = "ws-1",
            title = "Push Workout",
            status = "ACTIVE",
            startTimeEpochMs = now,
            endTimeEpochMs = null,
            elapsedSeconds = 1200L,
            lastActiveEpochMs = now,
            localDate = "2024-11-14",
            timeZoneId = "UTC",
            notes = "Test notes",
            routineId = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        workoutSessionDao.insertSession(session)

        val active = workoutSessionDao.getActiveSession()
        assertNotNull(active)
        assertEquals("ws-1", active?.id)
        assertEquals("Push Workout", active?.title)

        // Insert Exercise
        val exercise = WorkoutExerciseEntity(
            id = "we-1",
            sessionId = "ws-1",
            exerciseCatalogId = "barbell_bench_press",
            exerciseNameSnapshot = "Barbell Bench Press",
            displayOrder = 0,
            measurementType = "WEIGHT_AND_REPS",
            notes = null
        )
        workoutExerciseDao.insertExercise(exercise)

        // Insert Sets
        val set1 = WorkoutSetEntity(
            id = "wset-1",
            exerciseId = "we-1",
            setNumber = 1,
            setCategory = "NORMAL",
            weightGrams = 80000,
            reps = 10,
            durationSeconds = null,
            distanceMeters = null,
            isCompleted = true,
            completedAtEpochMs = now,
            rpe = null
        )
        val set2 = WorkoutSetEntity(
            id = "wset-2",
            exerciseId = "we-1",
            setNumber = 2,
            setCategory = "NORMAL",
            weightGrams = 85000,
            reps = 8,
            durationSeconds = null,
            distanceMeters = null,
            isCompleted = true,
            completedAtEpochMs = now + 120000,
            rpe = null
        )
        workoutSetDao.insertSets(listOf(set1, set2))

        // Verify session with exercises and sets relation
        val fullSession = workoutSessionDao.getSessionWithExercises("ws-1")
        assertNotNull(fullSession)
        assertEquals(1, fullSession?.exercises?.size)
        assertEquals(2, fullSession?.exercises?.get(0)?.sets?.size)

        // Verify foreign key cascade deletion
        workoutSessionDao.deleteSessionById("ws-1")
        assertNull(workoutSessionDao.getSessionById("ws-1"))
        assertEquals(0, workoutExerciseDao.getExercisesForSession("ws-1").size)
        assertEquals(0, workoutSetDao.getSetsForExercise("we-1").size)
    }

    @Test
    fun testCustomRoutineAndCascadeDeletion() = runBlocking {
        val now = System.currentTimeMillis()
        val routine = WorkoutRoutineEntity(
            id = "routine-1",
            name = "Custom Upper",
            description = "Upper body focus",
            targetMuscles = "Chest,Shoulders,Triceps",
            equipment = "Barbell,Dumbbell",
            difficulty = "Intermediate",
            estimatedMinutes = 45,
            isCustom = true,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        workoutRoutineDao.insertRoutine(routine)

        val routineEx = RoutineExerciseEntity(
            id = "rex-1",
            routineId = "routine-1",
            exerciseCatalogId = "barbell_bench_press",
            exerciseName = "Barbell Bench Press",
            displayOrder = 0,
            targetSets = 4,
            targetRepsOrDuration = "8-10 reps",
            restSeconds = 90
        )
        workoutRoutineDao.insertRoutineExercises(listOf(routineEx))

        val routineWithEx = workoutRoutineDao.getRoutineWithExercises("routine-1")
        assertNotNull(routineWithEx)
        assertEquals("Custom Upper", routineWithEx?.routine?.name)
        assertEquals(1, routineWithEx?.exercises?.size)

        // Delete routine cascades to routine exercises
        workoutRoutineDao.deleteRoutineById("routine-1")
        assertNull(workoutRoutineDao.getRoutineById("routine-1"))
        assertEquals(0, workoutRoutineDao.getRoutineExercises("routine-1").size)
    }

    @Test
    fun testWarmupSetsExcludedFromPRQueries() = runBlocking {
        val now = System.currentTimeMillis()
        val session = WorkoutSessionEntity(
            id = "sess-pr",
            title = "Chest Workout",
            status = "COMPLETED",
            startTimeEpochMs = now - 3600000,
            endTimeEpochMs = now,
            elapsedSeconds = 3600,
            lastActiveEpochMs = null,
            localDate = "2026-11-15",
            timeZoneId = "UTC",
            notes = null,
            routineId = null,
            createdAtEpochMs = now - 3600000,
            updatedAtEpochMs = now
        )
        workoutSessionDao.insertSession(session)

        val exercise = WorkoutExerciseEntity(
            id = "we-pr",
            sessionId = "sess-pr",
            exerciseCatalogId = "barbell_bench_press",
            exerciseNameSnapshot = "Barbell Bench Press",
            displayOrder = 0,
            measurementType = "WEIGHT_AND_REPS",
            notes = null
        )
        workoutExerciseDao.insertExercise(exercise)

        // Warmup set with 120kg (120,000g)
        val warmup = WorkoutSetEntity(
            id = "wset-warmup",
            exerciseId = "we-pr",
            setNumber = 1,
            setCategory = "WARMUP",
            weightGrams = 120000,
            reps = 3,
            isCompleted = true
        )
        // Normal set with 100kg (100,000g)
        val normal = WorkoutSetEntity(
            id = "wset-normal",
            exerciseId = "we-pr",
            setNumber = 2,
            setCategory = "NORMAL",
            weightGrams = 100000,
            reps = 8,
            isCompleted = true
        )
        workoutSetDao.insertSets(listOf(warmup, normal))

        // Assert PR queries strictly exclude WARMUP sets
        val maxWeight = workoutSetDao.getMaxWeightGrams("barbell_bench_press")
        assertEquals(100000, maxWeight) // 100kg, not 120kg

        val maxReps = workoutSetDao.getMaxReps("barbell_bench_press")
        assertEquals(8, maxReps)

        val maxVolume = workoutSetDao.getMaxSetVolume("barbell_bench_press")
        assertEquals(800000.0, maxVolume!!, 0.01) // 100,000g * 8 = 800,000
    }

    @Test
    fun testPruningIncompleteSetsAndEmptyExercisesOnFinish() = runBlocking {
        val now = System.currentTimeMillis()
        val session = WorkoutSessionEntity(
            id = "sess-prune",
            title = "Pruning Test",
            status = "ACTIVE",
            startTimeEpochMs = now,
            endTimeEpochMs = null,
            elapsedSeconds = 0,
            lastActiveEpochMs = now,
            localDate = "2026-11-15",
            timeZoneId = "UTC",
            notes = null,
            routineId = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        workoutSessionDao.insertSession(session)

        val ex1 = WorkoutExerciseEntity(
            id = "we-1",
            sessionId = "sess-prune",
            exerciseCatalogId = "barbell_bench_press",
            exerciseNameSnapshot = "Bench Press",
            displayOrder = 0,
            measurementType = "WEIGHT_AND_REPS"
        )
        val ex2 = WorkoutExerciseEntity(
            id = "we-2",
            sessionId = "sess-prune",
            exerciseCatalogId = "incline_press",
            exerciseNameSnapshot = "Incline Press",
            displayOrder = 1,
            measurementType = "WEIGHT_AND_REPS"
        )
        workoutExerciseDao.insertExercises(listOf(ex1, ex2))

        // ex1 has 1 completed set and 1 incomplete set
        val s1 = WorkoutSetEntity(id = "s-1", exerciseId = "we-1", setNumber = 1, isCompleted = true, weightGrams = 80000, reps = 10)
        val s2 = WorkoutSetEntity(id = "s-2", exerciseId = "we-1", setNumber = 2, isCompleted = false)
        // ex2 has only 1 incomplete set
        val s3 = WorkoutSetEntity(id = "s-3", exerciseId = "we-2", setNumber = 1, isCompleted = false)
        workoutSetDao.insertSets(listOf(s1, s2, s3))

        // Execute pruning queries
        workoutSetDao.deleteIncompleteSetsForSession("sess-prune")
        workoutExerciseDao.deleteEmptyExercisesForSession("sess-prune")

        // Incomplete sets s-2 and s-3 must be deleted; s-1 remains
        val remainingSets = workoutSetDao.getSetsForSession("sess-prune")
        assertEquals(1, remainingSets.size)
        assertEquals("s-1", remainingSets[0].id)

        // ex2 has no sets left, so ex2 must be deleted; ex1 remains
        val remainingExercises = workoutExerciseDao.getExercisesForSession("sess-prune")
        assertEquals(1, remainingExercises.size)
        assertEquals("we-1", remainingExercises[0].id)
    }

    @Test
    fun testWorkoutProcessRecoveryAndFrozenDurationOnRestart() = runBlocking {
        val now = System.currentTimeMillis()
        val session = WorkoutSessionEntity(
            id = "sess-recovery-1",
            title = "Bench & Core",
            status = "ACTIVE",
            startTimeEpochMs = now,
            endTimeEpochMs = null,
            elapsedSeconds = 0L,
            lastActiveEpochMs = now,
            localDate = "2026-11-15",
            timeZoneId = "UTC",
            notes = null,
            routineId = null,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        workoutSessionDao.insertSession(session)

        val ex = WorkoutExerciseEntity(
            id = "ex-rec-1",
            sessionId = "sess-recovery-1",
            exerciseCatalogId = "barbell_bench_press",
            exerciseNameSnapshot = "Barbell Bench Press",
            displayOrder = 0,
            measurementType = "WEIGHT_AND_REPS"
        )
        workoutExerciseDao.insertExercise(ex)

        val set1 = WorkoutSetEntity(
            id = "set-rec-1",
            exerciseId = "ex-rec-1",
            setNumber = 1,
            setCategory = "NORMAL",
            weightGrams = 80000,
            reps = 10,
            isCompleted = false
        )
        workoutSetDao.insertSets(listOf(set1))

        // Complete Set 1
        val completedAt = System.currentTimeMillis()
        workoutSetDao.updateSet(set1.copy(isCompleted = true, completedAtEpochMs = completedAt))

        // Pause session after exactly 125 seconds
        val pausedDuration = 125L
        workoutSessionDao.updateSession(
            session.copy(
                status = "PAUSED",
                elapsedSeconds = pausedDuration,
                lastActiveEpochMs = null,
                updatedAtEpochMs = completedAt
            )
        )

        // Simulate process death & cold relaunch: query fresh from database
        val recovered = workoutSessionDao.getActiveSession()
        assertNotNull(recovered)
        assertEquals("sess-recovery-1", recovered?.id)
        assertEquals("PAUSED", recovered?.status)
        assertEquals(125L, recovered?.elapsedSeconds)
        assertNull(recovered?.lastActiveEpochMs)

        val fullSession = workoutSessionDao.getSessionWithExercises("sess-recovery-1")
        assertNotNull(fullSession)
        assertEquals(1, fullSession?.exercises?.size)
        val recoveredEx = fullSession!!.exercises[0]
        assertEquals(1, recoveredEx.sets.size)
        val recoveredSet = recoveredEx.sets[0]
        assertTrue(recoveredSet.isCompleted)
        assertEquals(80000, recoveredSet.weightGrams)
        assertEquals(10, recoveredSet.reps)
        assertEquals(completedAt, recoveredSet.completedAtEpochMs)
    }
}

