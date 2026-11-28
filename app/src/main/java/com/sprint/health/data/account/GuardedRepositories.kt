package com.sprint.health.data.account

import com.sprint.health.data.repository.*
import com.sprint.health.data.workout.*
import com.sprint.health.feature.training.WorkoutRoutine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import java.time.*

// Every operation captures one immutable owner, checks results after suspension,
// and runs under a revocable account job. Flow validation runs on every emission.

internal class GuardedStepGoalRepository(private val delegate: StepGoalRepository, private val lease: AccountLease, private val onMutated: () -> Unit = {}) : StepGoalRepository {
    override fun observeCurrentGoal(today: LocalDate): Flow<Long> { lease.requireActive(); return lease.guardFlow(delegate.observeCurrentGoal(today)) }
    override fun observeGoalForDate(date: LocalDate): Flow<Long> { lease.requireActive(); return lease.guardFlow(delegate.observeGoalForDate(date)) }
    override fun observeGoalMap(dates: Collection<LocalDate>): Flow<Map<LocalDate, Long>> { lease.requireActive(); return lease.guardFlow(delegate.observeGoalMap(dates)) }
    override suspend fun getGoalForDate(date: LocalDate): Long = lease.run { delegate.getGoalForDate(date) }
    override suspend fun setGoal(targetSteps: Long, effectiveDate: LocalDate, zone: ZoneId): Result<Unit> = lease.run { delegate.setGoal(targetSteps, effectiveDate, zone).also { if (it.isSuccess) onMutated() } }
}

internal class GuardedHydrationRepository(private val delegate: HydrationRepository, private val lease: AccountLease, private val onMutated: () -> Unit = {}) : HydrationRepository {
    override fun observeTodayIntake(today: LocalDate): Flow<Int?> { lease.requireActive(); return lease.guardFlow(delegate.observeTodayIntake(today)) }
    override fun observeTotalIntakeForDate(date: LocalDate): Flow<Int?> { lease.requireActive(); return lease.guardFlow(delegate.observeTotalIntakeForDate(date)) }
    override fun observeEntriesForDate(date: LocalDate): Flow<List<HydrationEntry>> { lease.requireActive(); return lease.guardFlow(delegate.observeEntriesForDate(date)) }
    override fun observeWeeklyIntake(weekDates: List<LocalDate>): Flow<Map<LocalDate, Int>> { lease.requireActive(); return lease.guardFlow(delegate.observeWeeklyIntake(weekDates)) }
    override fun observeHydrationGoal(today: LocalDate): Flow<Int> { lease.requireActive(); return lease.guardFlow(delegate.observeHydrationGoal(today)) }
    override suspend fun getEntriesForDate(date: LocalDate): List<HydrationEntry> = lease.run { delegate.getEntriesForDate(date) }
    override suspend fun addEntry(amountMl: Int, consumedAt: Instant, zone: ZoneId, id: String): Result<String> = lease.run { delegate.addEntry(amountMl, consumedAt, zone, id).also { if (it.isSuccess) onMutated() } }
    override suspend fun deleteEntry(id: String): Result<HydrationEntry?> = lease.run { delegate.deleteEntry(id).also { if (it.isSuccess) onMutated() } }
    override suspend fun restoreEntry(entry: HydrationEntry): Result<Unit> = lease.run { delegate.restoreEntry(entry).also { if (it.isSuccess) onMutated() } }
    override suspend fun setHydrationGoal(targetMl: Int, effectiveDate: LocalDate, zone: ZoneId): Result<Unit> = lease.run { delegate.setHydrationGoal(targetMl, effectiveDate, zone).also { if (it.isSuccess) onMutated() } }
}

internal class GuardedBodyWeightRepository(private val delegate: BodyWeightRepository, private val lease: AccountLease, private val onMutated: () -> Unit = {}) : BodyWeightRepository {
    override fun observeLatestRecord(): Flow<BodyWeightRecord?> { lease.requireActive(); return lease.guardFlow(delegate.observeLatestRecord()) }
    override suspend fun getLatestRecord(): BodyWeightRecord? = lease.run { delegate.getLatestRecord() }
    override fun observeAllRecords(): Flow<List<BodyWeightRecord>> { lease.requireActive(); return lease.guardFlow(delegate.observeAllRecords()) }
    override suspend fun getAllRecords(): List<BodyWeightRecord> = lease.run { delegate.getAllRecords() }
    override fun observeRecordsBetween(startDate: LocalDate, endDate: LocalDate): Flow<List<BodyWeightRecord>> { lease.requireActive(); return lease.guardFlow(delegate.observeRecordsBetween(startDate, endDate)) }
    override suspend fun getRecordsBetween(startDate: LocalDate, endDate: LocalDate): List<BodyWeightRecord> = lease.run { delegate.getRecordsBetween(startDate, endDate) }
    override fun observeRecordsForDate(date: LocalDate): Flow<List<BodyWeightRecord>> { lease.requireActive(); return lease.guardFlow(delegate.observeRecordsForDate(date)) }
    override suspend fun getRecordsForDate(date: LocalDate): List<BodyWeightRecord> = lease.run { delegate.getRecordsForDate(date) }
    override suspend fun addRecord(weightGrams: Int, measuredAt: Instant, note: String?, zone: ZoneId, id: String): Result<String> = lease.run { delegate.addRecord(weightGrams, measuredAt, note, zone, id).also { if (it.isSuccess) onMutated() } }
    override suspend fun updateRecord(id: String, weightGrams: Int, measuredAt: Instant, note: String?, zone: ZoneId): Result<Unit> = lease.run { delegate.updateRecord(id, weightGrams, measuredAt, note, zone).also { if (it.isSuccess) onMutated() } }
    override suspend fun deleteRecord(id: String): Result<BodyWeightRecord> = lease.run { delegate.deleteRecord(id).also { if (it.isSuccess) onMutated() } }
    override suspend fun restoreRecord(record: BodyWeightRecord): Result<Unit> = lease.run { delegate.restoreRecord(record).also { if (it.isSuccess) onMutated() } }
}

internal class GuardedWorkoutRepository(private val delegate: WorkoutRepository, private val lease: AccountLease, private val onMutated: () -> Unit = {}) : WorkoutRepository {
    override fun getActiveSession(): Flow<WorkoutSession?> { lease.requireActive(); return lease.guardFlow(delegate.getActiveSession()) }
    override suspend fun getActiveSessionSnapshot(): WorkoutSession? = lease.run { delegate.getActiveSessionSnapshot() }
    override suspend fun startEmptySession(title: String, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = lease.run { delegate.startEmptySession(title, date, timeZoneId) }
    override suspend fun startFromRoutine(routine: WorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = lease.run { delegate.startFromRoutine(routine, date, timeZoneId) }
    override suspend fun startFromCustomRoutine(routine: CustomWorkoutRoutine, date: LocalDate, timeZoneId: ZoneId): WorkoutSession = lease.run { delegate.startFromCustomRoutine(routine, date, timeZoneId) }
    override suspend fun addExerciseToSession(sessionId: String, exerciseCatalogId: String, name: String, measurementType: WorkoutMeasurementType): WorkoutExercise = lease.run { delegate.addExerciseToSession(sessionId, exerciseCatalogId, name, measurementType) }
    override suspend fun removeExerciseFromSession(exerciseId: String): Unit = lease.run { delegate.removeExerciseFromSession(exerciseId) }
    override suspend fun reorderExercises(sessionId: String, orderedExerciseIds: List<String>): Unit = lease.run { delegate.reorderExercises(sessionId, orderedExerciseIds) }
    override suspend fun addSetToExercise(exerciseId: String, category: WorkoutSetCategory, weightGrams: Int?, reps: Int?, durationSeconds: Int?): WorkoutSet = lease.run { delegate.addSetToExercise(exerciseId, category, weightGrams, reps, durationSeconds) }
    override suspend fun updateSet(set: WorkoutSet): Unit = lease.run { delegate.updateSet(set) }
    override suspend fun removeSet(setId: String): Unit = lease.run { delegate.removeSet(setId) }
    override suspend fun toggleSetCompletion(setId: String, completed: Boolean): Unit = lease.run { delegate.toggleSetCompletion(setId, completed) }
    override suspend fun updateSessionStatus(sessionId: String, status: WorkoutStatus, elapsedSeconds: Long): Unit = lease.run { delegate.updateSessionStatus(sessionId, status, elapsedSeconds) }
    override suspend fun updateSessionTitle(sessionId: String, title: String): Unit = lease.run { delegate.updateSessionTitle(sessionId, title) }
    override suspend fun updateSessionNotes(sessionId: String, notes: String?): Unit = lease.run { delegate.updateSessionNotes(sessionId, notes) }
    override suspend fun finishSession(sessionId: String, elapsedSeconds: Long, endEpochMs: Long): Result<WorkoutSession> = lease.run { delegate.finishSession(sessionId, elapsedSeconds, endEpochMs).also { if (it.isSuccess) onMutated() } }
    override suspend fun discardSession(sessionId: String): Unit = lease.run { delegate.discardSession(sessionId) }
    override suspend fun deleteCompletedWorkout(sessionId: String): Unit = lease.run { delegate.deleteCompletedWorkout(sessionId); onMutated() }
    override suspend fun updateCompletedWorkout(session: WorkoutSession, exercises: List<WorkoutExercise>): Unit = lease.run { delegate.updateCompletedWorkout(session, exercises); onMutated() }
    override suspend fun updateHistoricalSet(sessionId: String, setId: String, weightGrams: Int?, reps: Int?, durationSeconds: Int?, distanceMeters: Int?): Result<WorkoutSet> = lease.run { delegate.updateHistoricalSet(sessionId, setId, weightGrams, reps, durationSeconds, distanceMeters).also { if (it.isSuccess) onMutated() } }
    override suspend fun deleteHistoricalSet(sessionId: String, setId: String): Result<Unit> = lease.run { delegate.deleteHistoricalSet(sessionId, setId).also { if (it.isSuccess) onMutated() } }
    override fun getCompletedWorkouts(): Flow<List<WorkoutSession>> { lease.requireActive(); return lease.guardFlow(delegate.getCompletedWorkouts()) }
    override fun getCompletedWorkoutById(id: String): Flow<WorkoutSession?> { lease.requireActive(); return lease.guardFlow(delegate.getCompletedWorkoutById(id)) }
    override suspend fun getCompletedWorkoutSnapshot(id: String): WorkoutSession? = lease.run { delegate.getCompletedWorkoutSnapshot(id) }
    override suspend fun getPreviousPerformance(exerciseCatalogId: String): List<PreviousSetPerformance> = lease.run { delegate.getPreviousPerformance(exerciseCatalogId) }
    override suspend fun getExerciseProgression(exerciseCatalogId: String, exerciseName: String): ExerciseProgression = lease.run { delegate.getExerciseProgression(exerciseCatalogId, exerciseName) }
    override suspend fun getWorkoutMetricsForPeriod(startDate: LocalDate, endDate: LocalDate): WorkoutPeriodMetrics = lease.run { delegate.getWorkoutMetricsForPeriod(startDate, endDate) }
}

internal class GuardedRoutineRepository(private val delegate: RoutineRepository, private val lease: AccountLease, private val onMutated: () -> Unit = {}) : RoutineRepository {
    override fun getCustomRoutines(): Flow<List<CustomWorkoutRoutine>> { lease.requireActive(); return lease.guardFlow(delegate.getCustomRoutines()) }
    override fun getCustomRoutineById(id: String): Flow<CustomWorkoutRoutine?> { lease.requireActive(); return lease.guardFlow(delegate.getCustomRoutineById(id)) }
    override suspend fun getCustomRoutineSnapshot(id: String): CustomWorkoutRoutine? = lease.run { delegate.getCustomRoutineSnapshot(id) }
    override suspend fun saveCustomRoutine(routine: CustomWorkoutRoutine): String = lease.run { delegate.saveCustomRoutine(routine).also { onMutated() } }
    override suspend fun deleteCustomRoutine(id: String): Unit = lease.run { delegate.deleteCustomRoutine(id); onMutated() }
}

internal class GuardedAccountProfileRepository(private val delegate: AccountProfileRepository, private val lease: AccountLease) : AccountProfileRepository {
    @OptIn(kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi::class)
    override val profile = object : kotlinx.coroutines.flow.StateFlow<com.sprint.health.data.auth.UserProfile?> {
        override val value get() = checked { delegate.profile.value }
        override val replayCache get() = listOf(value)
        override suspend fun collect(collector: kotlinx.coroutines.flow.FlowCollector<com.sprint.health.data.auth.UserProfile?>): Nothing {
            lease.guardFlow(delegate.profile).collect(collector)
            error("Profile state unexpectedly completed")
        }
    }
    override suspend fun getProfile() = lease.run { delegate.getProfile() }
    override suspend fun saveProfile(profile: com.sprint.health.data.auth.UserProfile) = lease.run {
        lease.requireActive(profile.id)
        delegate.saveProfile(profile)
    }
    override suspend fun savePendingProfile(profile: com.sprint.health.data.auth.UserProfile) = lease.run {
        lease.requireActive(profile.id)
        delegate.savePendingProfile(profile)
    }
    override suspend fun getPendingProfileMutation() = lease.run {
        delegate.getPendingProfileMutation()
    }
    override suspend fun acknowledgePendingProfile(sequence: Long, serverProfile: com.sprint.health.data.auth.UserProfile) = lease.run {
        lease.requireActive(serverProfile.id)
        delegate.acknowledgePendingProfile(sequence, serverProfile)
    }
    override suspend fun rebasePendingProfile(remoteProfile: com.sprint.health.data.auth.UserProfile) = lease.run {
        lease.requireActive(remoteProfile.id)
        delegate.rebasePendingProfile(remoteProfile)
    }
    override suspend fun reconcileRemoteProfile(remoteProfile: com.sprint.health.data.auth.UserProfile) = lease.run {
        lease.requireActive(remoteProfile.id)
        delegate.reconcileRemoteProfile(remoteProfile)
    }
    override suspend fun clearProfile() = lease.run { delegate.clearProfile() }
    override fun getDraft() = checked { delegate.getDraft() }
    override fun saveDraft(draft: com.sprint.health.data.auth.OnboardingDraft) = checked { delegate.saveDraft(draft) }
    override fun clearDraft() = checked { delegate.clearDraft() }
    override fun isSyncEnabled() = checked { delegate.isSyncEnabled() }
    override fun setSyncEnabled(enabled: Boolean) = checked { delegate.setSyncEnabled(enabled) }
    override fun isLegacyDataAdopted() = checked { delegate.isLegacyDataAdopted() }
    override fun setLegacyDataAdopted(adopted: Boolean) = checked { delegate.setLegacyDataAdopted(adopted) }
    private inline fun <T> checked(block: () -> T): T { lease.requireActive(); return block().also { lease.requireActive() } }
}
