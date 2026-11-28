package com.sprint.health

import com.sprint.health.data.auth.UserProfile
import com.sprint.health.data.workout.*
import com.sprint.health.feature.training.TrainingUiState
import com.sprint.health.feature.training.TrainingViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TrainingWeeklyGoalTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun weeklyGoalSummary_nullOrZeroTarget_returnsNull() {
        val stateNull = TrainingUiState(weeklyCompletedWorkouts = 2, weeklyWorkoutTarget = null)
        assertNull(stateNull.weeklyGoalSummary)

        val stateZero = TrainingUiState(weeklyCompletedWorkouts = 2, weeklyWorkoutTarget = 0)
        assertNull(stateZero.weeklyGoalSummary)

        val stateNegative = TrainingUiState(weeklyCompletedWorkouts = 2, weeklyWorkoutTarget = -1)
        assertNull(stateNegative.weeklyGoalSummary)
    }

    @Test
    fun weeklyGoalSummary_progressBelowTarget() {
        val state = TrainingUiState(weeklyCompletedWorkouts = 1, weeklyWorkoutTarget = 4)
        assertEquals("1 of 4 workouts this week", state.weeklyGoalSummary)

        val stateZeroWorkouts = TrainingUiState(weeklyCompletedWorkouts = 0, weeklyWorkoutTarget = 3)
        assertEquals("0 of 3 workouts this week", stateZeroWorkouts.weeklyGoalSummary)
    }

    @Test
    fun weeklyGoalSummary_goalReached() {
        val state = TrainingUiState(weeklyCompletedWorkouts = 3, weeklyWorkoutTarget = 3)
        assertEquals("3 of 3 workouts this week · Goal reached", state.weeklyGoalSummary)
    }

    @Test
    fun weeklyGoalSummary_goalExceeded() {
        val state = TrainingUiState(weeklyCompletedWorkouts = 5, weeklyWorkoutTarget = 3)
        assertEquals("5 of 3 workouts this week · Goal exceeded", state.weeklyGoalSummary)
    }

    @Test
    fun trainingViewModel_calculatesWeeklySessionsFromMondayToSunday() = runTest(testDispatcher) {
        val today = LocalDate.now()
        val mondayOfThisWeek = today.minusDays(today.dayOfWeek.value.toLong() - 1)
        val sundayOfThisWeek = mondayOfThisWeek.plusDays(6)

        val fakeWorkoutRepo = MinimalFakeWorkoutRepository()
        val profileRepo = InMemoryAccountProfileRepository()
        profileRepo.saveProfile(
            UserProfile(
                id = "u1",
                displayName = "Runner",
                weeklyWorkoutTarget = 3
            )
        )

        // Add sessions:
        // 1. Monday of this week (completed)
        fakeWorkoutRepo.completedWorkouts.add(createCompletedSession("w1", mondayOfThisWeek))
        // 2. Today (completed)
        fakeWorkoutRepo.completedWorkouts.add(createCompletedSession("w2", today))
        // 3. Second session on Today (completed - multiple sessions on same day should count individually)
        fakeWorkoutRepo.completedWorkouts.add(createCompletedSession("w3", today))
        // 4. Past week session (should be excluded)
        fakeWorkoutRepo.completedWorkouts.add(createCompletedSession("w_past", mondayOfThisWeek.minusDays(1)))
        // 5. Future week session (should be excluded)
        fakeWorkoutRepo.completedWorkouts.add(createCompletedSession("w_future", sundayOfThisWeek.plusDays(1)))

        val viewModel = TrainingViewModel(
            workoutRepository = fakeWorkoutRepo,
            profileRepository = profileRepo,
            customScope = testScope
        )

        testScheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(3, state.weeklyCompletedWorkouts)
        assertEquals(3, state.weeklyWorkoutTarget)
        assertEquals("3 of 3 workouts this week · Goal reached", state.weeklyGoalSummary)
    }

    private fun createCompletedSession(id: String, date: LocalDate): WorkoutSession {
        return WorkoutSession(
            id = id,
            title = "Training Session",
            status = WorkoutStatus.COMPLETED,
            startTimeEpochMs = System.currentTimeMillis() - 3600_000,
            endTimeEpochMs = System.currentTimeMillis(),
            elapsedSeconds = 3600L,
            localDate = date,
            timeZoneId = ZoneId.systemDefault()
        )
    }

    private class MinimalFakeWorkoutRepository : WorkoutRepository {
        val completedWorkouts = mutableListOf<WorkoutSession>()

        override fun getCompletedWorkouts(): Flow<List<WorkoutSession>> = flowOf(completedWorkouts)
        override fun getActiveSession(): Flow<WorkoutSession?> = flowOf(null)
        override suspend fun getActiveSessionSnapshot(): WorkoutSession? = null
        override suspend fun startEmptySession(title: String, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = error("Unused")
        override suspend fun startFromRoutine(routine: com.sprint.health.feature.training.WorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = error("Unused")
        override suspend fun startFromCustomRoutine(routine: CustomWorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = error("Unused")
        override suspend fun addExerciseToSession(sessionId: String, exerciseCatalogId: String, name: String, measurementType: WorkoutMeasurementType): WorkoutExercise = error("Unused")
        override suspend fun removeExerciseFromSession(exerciseId: String) {}
        override suspend fun reorderExercises(sessionId: String, orderedExerciseIds: List<String>) {}
        override suspend fun addSetToExercise(exerciseId: String, category: WorkoutSetCategory, weightGrams: Int?, reps: Int?, durationSeconds: Int?): WorkoutSet = error("Unused")
        override suspend fun updateSet(set: WorkoutSet) {}
        override suspend fun removeSet(setId: String) {}
        override suspend fun toggleSetCompletion(setId: String, completed: Boolean) {}
        override suspend fun updateSessionStatus(sessionId: String, status: WorkoutStatus, elapsedSeconds: Long) {}
        override suspend fun updateSessionTitle(sessionId: String, title: String) {}
        override suspend fun updateSessionNotes(sessionId: String, notes: String?) {}
        override suspend fun finishSession(sessionId: String, elapsedSeconds: Long, endEpochMs: Long): Result<WorkoutSession> = error("Unused")
        override suspend fun discardSession(sessionId: String) {}
        override suspend fun deleteCompletedWorkout(sessionId: String) {}
        override suspend fun updateCompletedWorkout(session: WorkoutSession, exercises: List<WorkoutExercise>) {}
        override suspend fun updateHistoricalSet(sessionId: String, setId: String, weightGrams: Int?, reps: Int?, durationSeconds: Int?, distanceMeters: Int?): Result<WorkoutSet> = error("Unused")
        override suspend fun deleteHistoricalSet(sessionId: String, setId: String): Result<Unit> = Result.success(Unit)
        override fun getCompletedWorkoutById(id: String): Flow<WorkoutSession?> = flowOf(null)
        override suspend fun getCompletedWorkoutSnapshot(id: String): WorkoutSession? = null
        override suspend fun getPreviousPerformance(exerciseCatalogId: String): List<PreviousSetPerformance> = emptyList()
        override suspend fun getExerciseProgression(exerciseCatalogId: String, exerciseName: String): ExerciseProgression =
            ExerciseProgression(exerciseCatalogId, exerciseName, null, null, null, 0, emptyList())
        override suspend fun getWorkoutMetricsForPeriod(startDate: LocalDate, endDate: LocalDate): WorkoutPeriodMetrics =
            WorkoutPeriodMetrics(0, 0L, 0, 0.0)
    }
}
