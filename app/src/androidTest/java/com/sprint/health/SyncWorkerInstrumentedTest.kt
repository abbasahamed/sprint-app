package com.sprint.health

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.privacy.DeletionJournal
import com.sprint.health.data.privacy.DeletionStage
import com.sprint.health.data.sync.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Phase 9 R5 (F-11 / F-16) instrumented verification on real Room, WorkManager,
 * SessionStore and DeletionJournal. Never contacts any remote backend.
 */
class SyncWorkerInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val userId = "r5_worker_${UUID.randomUUID()}"
    private val otherUserId = "r5_other_${UUID.randomUUID()}"
    private val workManager = WorkManager.getInstance(context)

    private class FakeSyncService : SupabaseSyncService {
        override val isConfigured = true
        val upsertedIds = mutableListOf<String>()
        val graphPulls = mutableListOf<String>()
        val rows = mutableMapOf<String, JSONArray>()
        val graphs = mutableMapOf<String, JSONObject>()
        var failUpsert: Exception? = null
        var failPull: Exception? = null
        var onUpsert: suspend () -> Unit = {}
        var recordPulls = 0

        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> {
            failUpsert?.let { return Result.failure(it) }
            records.forEach { upsertedIds += it.getString("id") }
            onUpsert()
            return Result.success(JSONArray().apply { records.forEach { put(it) } })
        }

        override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String): Result<JSONArray> {
            recordPulls++
            failPull?.let { return Result.failure(it) }
            return Result.success(rows[tableName] ?: JSONArray())
        }

        override suspend fun pullTrainingGraph(type: String, id: String, accessToken: String): Result<JSONObject?> {
            graphPulls += id
            return Result.success(graphs[id])
        }

        override suspend fun deleteUserAccount(accessToken: String) = Result.success(Unit)
    }

    private class FakeAuthService(private val userId: String) : SupabaseAuthService {
        override val isConfigured = true
        var profileUpdates = 0
        var profileFetch = 0
        var beforeProfileFetch: suspend () -> Unit = {}
        var profileFailure: AuthError? = null
        var refreshFailure: AuthError? = null
        var refreshAttempts = 0
        override suspend fun register(email: String, password: String) = Result.failure<AuthRegistrationResult>(IllegalStateException("unused"))
        override suspend fun login(email: String, password: String) = Result.failure<AuthSession>(IllegalStateException("unused"))
        override suspend fun loginWithGoogleIdToken(idToken: String, nonce: String?) = Result.failure<AuthSession>(IllegalStateException("unused"))
        override suspend fun refreshToken(refreshToken: String): Result<AuthSession> {
            refreshAttempts++
            refreshFailure?.let { return Result.failure(it) }
            return Result.success(AuthSession(userId = userId, email = "r5@test.local", accessToken = "fresh-token", refreshToken = "fresh-refresh", expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600))
        }
        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)
        override suspend fun resetPassword(newPassword: String, accessToken: String) = Result.success(Unit)
        override suspend fun resendConfirmationEmail(email: String) = Result.success(Unit)
        override suspend fun getUser(accessToken: String) = Result.success(JSONObject().put("id", userId))
        override suspend fun signOut(accessToken: String) = Result.success(Unit)
        override suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> {
            profileFetch++
            beforeProfileFetch()
            return Result.success(UserProfile(userId, displayName = "Runner", onboardingCompleted = true, recordVersion = 1))
        }
        override suspend fun updateProfile(profile: UserProfile, accessToken: String): Result<UserProfile> =
            Result.success(profile.copy(recordVersion = profile.recordVersion + 1))
        override suspend fun updateProfileWithVersion(profile: UserProfile, expectedVersion: Int, accessToken: String): Result<ProfileUpdateOutcome> {
            profileUpdates++
            profileFailure?.let { return Result.failure(it) }
            return Result.success(ProfileUpdateOutcome.Acknowledged(profile.copy(recordVersion = expectedVersion + 1)))
        }
    }

    private lateinit var syncService: FakeSyncService
    private lateinit var authService: FakeAuthService
    private lateinit var sessionStore: InMemorySessionStore
    private lateinit var coordinator: AccountScopeCoordinator
    private lateinit var authRepo: AuthRepository

    @Before
    fun setup() {
        syncService = FakeSyncService()
        authService = FakeAuthService(userId)
        val validSession = AuthSession(userId = userId, email = "r5@test.local", accessToken = "tok-1", refreshToken = "ref-1", expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600)
        sessionStore = InMemorySessionStore().apply { saveSession(validSession) }
        coordinator = AccountScopeCoordinator(context, syncService)
        authRepo = AuthRepository(authService, sessionStore, coordinator)
        runBlocking { authRepo.awaitInitialization() }
    }

    @After
    fun teardown() {
        SyncWork.cancel(context, userId)
        SyncWork.cancel(context, otherUserId)
        context.getSharedPreferences("sprint_account_erasure_v1", Context.MODE_PRIVATE).edit()
            .remove(com.sprint.health.data.account.SharedPreferencesAccountProfileRepository.hashAccountId(userId)).commit()
        val scope = coordinator.currentScope()
        coordinator.signOut()
        runBlocking { scope?.lease?.closed?.await() }
        context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(userId)}.db")
    }

    @Test
    fun scheduleUsesConnectedNetworkAndCancelsOnSignOut() = runBlocking {
        SyncWork.schedule(context, userId)
        val oneShot = work(workName = SyncWork.workName(userId)) { it.isNotEmpty() }
        val recovery = work(workName = SyncWork.recoveryName(userId)) { it.isNotEmpty() }
        assertEquals(NetworkType.CONNECTED, oneShot.single().constraints.requiredNetworkType)
        assertEquals(NetworkType.CONNECTED, recovery.single().constraints.requiredNetworkType)
        assertNotNull(recovery.single().periodicityInfo)

        repeat(5) { SyncWork.schedule(context, userId) }
        val remaining = work(SyncWork.recoveryName(userId)) { it.isNotEmpty() }
        assertEquals(recovery.single().id, remaining.single().id)
        coordinator.signOut()
        work(SyncWork.workName(userId)) { it.isNotEmpty() && it.all { info -> info.state.isFinished } }
        work(SyncWork.recoveryName(userId)) { it.singleOrNull()?.state == WorkInfo.State.CANCELLED }
        Unit
    }

    private suspend fun work(workName: String, ready: (List<WorkInfo>) -> Boolean) =
        withTimeout(10_000) { workManager.getWorkInfosForUniqueWorkFlow(workName).first(ready) }

    private suspend fun deliver(owner: String = userId) =
        SyncWork.execute(context, owner, authRepositoryProvider = { authRepo }, sessionStoreProvider = { sessionStore })

    @Test
    fun workerContinuesBeyondTenPageBudgetWithoutDuplicateMutations() = runBlocking {
        val scope = coordinator.requireScope(userId)
        scope.profile.setSyncEnabled(true)

        val now = System.currentTimeMillis()
        val batch = (1..1005).map { idx ->
            val id = "hyd-$idx"
            val payload = JSONObject()
                .put("id", id)
                .put("user_id", userId)
                .put("volume_ml", 250)
                .put("local_date", "2026-11-28")
                .put("timestamp_epoch_ms", now + idx)
                .put("time_zone_id", "UTC")
                .put("created_at", Instant.ofEpochMilli(now + idx).toString())
                .put("updated_at", Instant.ofEpochMilli(now + idx).toString())
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = SyncEntityType.HYDRATION_ENTRY,
                entityId = id,
                mutationType = SyncMutationType.UPSERT,
                payloadJson = payload.toString(),
                createdAtEpochMs = now + idx
            )
        }
        scope.database.syncOutboxDao().insertAll(batch)
        assertEquals(1005, scope.sync.getPendingCount())
        assertEquals(ListenableWorker.Result.retry(), deliver())
        val delivered = syncService.upsertedIds.size
        assertTrue(delivered in 1..1000)
        assertEquals(1005 - delivered, scope.sync.getPendingCount())
        assertNull(scope.sync.getLastSyncTimestampEpochMs())
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertEquals(0, scope.sync.getPendingCount())
        assertEquals(1005, syncService.upsertedIds.size)
        assertEquals(1005, syncService.upsertedIds.distinct().size)
    }

    @Test
    fun workerSeparatesProfileDeliveryFromFitnessConsentGate() = runBlocking {
        val scope = coordinator.requireScope(userId)
        scope.profile.setSyncEnabled(false)
        scope.profile.savePendingProfile(UserProfile(userId, displayName = "OfflineName", onboardingCompleted = true, recordVersion = 1))
        scope.hydration.addEntry(300, Instant.now(), ZoneId.of("UTC"))

        val result = SyncWork.execute(context, userId, authRepositoryProvider = { authRepo }, sessionStoreProvider = { sessionStore })
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(1, authService.profileUpdates)
        assertNull(scope.profile.getPendingProfileMutation())
        assertTrue(syncService.upsertedIds.isEmpty())
        assertEquals(1, scope.sync.getPendingCount())
    }

    @Test
    fun workerRetriesOnNetworkOrRateLimitAndStopsOnAccountMismatchOrDeletion() = runBlocking {
        val scope = coordinator.requireScope(userId)
        scope.profile.setSyncEnabled(true)
        scope.hydration.addEntry(200, Instant.now(), ZoneId.of("UTC"))

        syncService.failUpsert = IOException("offline")
        assertEquals(
            ListenableWorker.Result.retry(),
            SyncWork.execute(context, userId, authRepositoryProvider = { authRepo }, sessionStoreProvider = { sessionStore })
        )

        syncService.failUpsert = SyncHttpException(429, retryAfterSeconds = 10)
        assertEquals(
            ListenableWorker.Result.retry(),
            SyncWork.execute(context, userId, authRepositoryProvider = { authRepo }, sessionStoreProvider = { sessionStore })
        )

        // Account mismatch stops immediately without touching remote
        syncService.failUpsert = null
        assertEquals(
            ListenableWorker.Result.success(),
            SyncWork.execute(context, otherUserId, authRepositoryProvider = { authRepo }, sessionStoreProvider = { sessionStore })
        )
        assertTrue(syncService.upsertedIds.isEmpty())

        // Deletion fence blocks execution
        DeletionJournal(context).set(userId, DeletionStage.REMOTE_PENDING)
        assertEquals(
            ListenableWorker.Result.success(),
            SyncWork.execute(context, userId, authRepositoryProvider = { authRepo }, sessionStoreProvider = { sessionStore })
        )
        assertTrue(syncService.upsertedIds.isEmpty())
    }

    @Test
    fun pullSkipsUnchangedTrainingGraphsAndFetchesUpdatedRevisions() = runBlocking {
        val scope = coordinator.requireScope(userId)
        scope.profile.setSyncEnabled(true)

        val routineId = "routine-1"
        val routineEntity = com.sprint.health.data.local.entity.WorkoutRoutineEntity(
            id = routineId,
            name = "Push",
            description = "",
            targetMuscles = "Chest",
            equipment = "Barbell",
            difficulty = "Intermediate",
            estimatedMinutes = 45,
            isCustom = true,
            createdAtEpochMs = System.currentTimeMillis(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        val header = SyncMappers.workoutRoutineToJson(routineEntity, userId)
            .put("graph_version", 1)
            .put("revision", 1)
            .put("deleted_at", JSONObject.NULL)
            .put("updated_at", "2026-11-28T10:00:00Z")

        val exercise = com.sprint.health.data.local.entity.RoutineExerciseEntity(
            "exercise-1", routineId, "squat", "Squat", 0, 1, "5", 60
        )
        val set = com.sprint.health.data.local.entity.RoutineSetEntity("set-1", exercise.id, 1, 21500, 5, null)
        val fullGraph = JSONObject(header.toString())
            .put("exercises", JSONArray().put(SyncMappers.routineExerciseToJson(exercise, userId)))
            .put("sets", JSONArray().put(SyncMappers.routineSetToJson(set, userId)))
        syncService.rows["user_workout_routines"] = JSONArray().put(header)
        syncService.graphs[routineId] = fullGraph

        // First pull: must fetch graph once
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isSuccess)
        assertEquals(listOf(routineId), syncService.graphPulls)

        // Second pull at same revision: must skip N+1 pullTrainingGraph
        syncService.graphPulls.clear()
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isSuccess)
        assertTrue(syncService.graphPulls.isEmpty())

        // The same revision alone is insufficient after local descendant or root loss.
        scope.database.workoutRoutineDao().deleteRoutineSetById(set.id)
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isSuccess)
        assertEquals(listOf(routineId), syncService.graphPulls)
        assertEquals(set, scope.database.workoutRoutineDao().getRoutineSetById(set.id))
        syncService.graphPulls.clear()
        scope.database.workoutRoutineDao().deleteRoutineById(routineId)
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isSuccess)
        assertEquals(listOf(routineId), syncService.graphPulls)
        assertEquals(set, scope.database.workoutRoutineDao().getRoutineSetById(set.id))

        syncService.graphPulls.clear()
        val graphKey = "applied_training_graph:${SyncEntityType.WORKOUT_ROUTINE}:$routineId"
        val applied = scope.database.syncStateDao().getState(graphKey)
        assertNotNull(applied)
        // Even an acknowledged newer revision cannot stand in for an applied graph.
        scope.database.syncStateDao().setState(com.sprint.health.data.local.entity.SyncStateEntity(
            "remote_revision:${SyncEntityType.WORKOUT_ROUTINE}:$routineId", "2", System.currentTimeMillis()
        ))
        header.put("revision", 2)
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isFailure) // earlier snapshot
        assertEquals(applied, scope.database.syncStateDao().getState(graphKey))
        assertEquals(set, scope.database.workoutRoutineDao().getRoutineSetById(set.id))
        fullGraph.put("revision", 2)
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isSuccess)
        assertEquals(listOf(routineId, routineId), syncService.graphPulls)
        assertTrue(scope.database.syncStateDao().getState(graphKey)?.value?.startsWith("2:") == true)
        syncService.graphPulls.clear()
        header.put("revision", 3).put("graph_version", 0)
        assertTrue(scope.sync.pullRemoteChanges(userId, "tok-1").isSuccess)
        assertTrue(syncService.graphPulls.isEmpty())
        assertNull(scope.database.syncStateDao().getState(graphKey))
        assertEquals(set, scope.database.workoutRoutineDao().getRoutineSetById(set.id))
    }

    @Test
    fun fitnessMutationSchedulesWorkOnlyWhenSyncEnabled() = runBlocking {
        val scope = coordinator.requireScope(userId)
        scope.profile.setSyncEnabled(false)
        scope.hydration.addEntry(250, Instant.now(), ZoneId.of("UTC"))
        val whileDisabled = workManager.getWorkInfosForUniqueWorkFlow(SyncWork.workName(userId)).first()
        assertTrue(whileDisabled.isEmpty() || whileDisabled.all { it.state == WorkInfo.State.CANCELLED })

        scope.profile.setSyncEnabled(true)
        scope.hydration.addEntry(250, Instant.now(), ZoneId.of("UTC"))
        val whileEnabled = work(SyncWork.workName(userId)) { it.isNotEmpty() }
        assertEquals(1, whileEnabled.size)
        assertNotNull(whileEnabled.single().id)
    }

    @Test
    fun recoveryDeliversCommittedEditAfterPreviousWorkerFinalCheck() = runBlocking {
        val account = coordinator.requireScope(userId)
        account.profile.setSyncEnabled(true)
        val periodic = work(SyncWork.recoveryName(userId)) { it.isNotEmpty() }.single()
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertEquals(0, syncService.recordPulls)

        // Commit after the worker's final idle check without invoking any enqueue hook.
        val entity = com.sprint.health.data.local.entity.HydrationEntryEntity(
            id = "late-edit", amountMl = 300, consumptionDate = "2026-11-28", consumedAt = 1L, createdAt = 1L, timeZoneId = "UTC"
        )
        account.database.withTransaction {
            account.database.hydrationEntryDao().insertEntry(entity)
            account.database.syncOutboxDao().insert(SyncOutboxEntity(
                id = "late-mutation", entityType = SyncEntityType.HYDRATION_ENTRY, entityId = entity.id,
                mutationType = SyncMutationType.UPSERT, payloadJson = SyncMappers.hydrationEntryToJson(entity, userId).toString(),
                createdAtEpochMs = 1L
            ))
        }
        assertEquals(periodic.id, work(SyncWork.recoveryName(userId)) { it.isNotEmpty() }.single().id)
        assertEquals(1, account.sync.getPendingCount())
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertEquals(listOf("late-edit"), syncService.upsertedIds)
        assertEquals(0, account.sync.getPendingCount())
    }

    @Test
    fun workerWaitsForSingleColdAuthInitializationAndRejectsForeignWorkBeforeConstruction() = runBlocking {
        coordinator.requireScope(userId).also { old ->
            coordinator.signOut()
            old.lease.closed.await()
        }
        val inFetch = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        authService.beforeProfileFetch = { inFetch.complete(Unit); release.await() }
        val before = authService.profileFetch
        val cold = AuthRepository(authService, sessionStore, coordinator)
        withTimeout(10_000) { inFetch.await() }
        val supplied = CompletableDeferred<Unit>()
        val waiting = async {
            SyncWork.execute(context, userId, authRepositoryProvider = { supplied.complete(Unit); cold },
                sessionStoreProvider = { sessionStore })
        }
        withTimeout(10_000) { supplied.await() }
        assertFalse(waiting.isCompleted)
        assertEquals(0, syncService.recordPulls)
        release.complete(Unit)
        assertEquals(ListenableWorker.Result.success(), waiting.await())
        assertEquals(before + 1, authService.profileFetch)
        assertEquals(ListenableWorker.Result.success(),
            SyncWork.execute(context, otherUserId, authRepositoryProvider = { error("Foreign request created auth") },
                sessionStoreProvider = { sessionStore }))
    }

    @Test
    fun revocationAfterFirstFitnessRequestMakesNoFurtherRequestsOrAcknowledgment() = runBlocking {
        val account = coordinator.requireScope(userId)
        account.profile.setSyncEnabled(true)
        account.hydration.addEntry(300, Instant.now(), ZoneId.of("UTC"))
        syncService.onUpsert = { account.profile.setSyncEnabled(false) }
        val result = deliver()
        assertNotEquals(ListenableWorker.Result.retry(), result)
        assertEquals(1, syncService.upsertedIds.size)
        assertEquals(0, syncService.recordPulls)
        assertEquals(1, account.sync.getPendingCount())
        assertNull(account.sync.getLastSyncTimestampEpochMs())
    }

    @Test
    fun transientPullRetriesEvenAfterLastPushSettlesAndLeavesNoIdleReplay() = runBlocking {
        val account = coordinator.requireScope(userId)
        account.profile.setSyncEnabled(true)
        account.hydration.addEntry(300, Instant.now(), ZoneId.of("UTC"))
        syncService.failPull = IOException("offline after upload")
        assertEquals(ListenableWorker.Result.retry(), deliver())
        assertEquals(0, account.sync.getPendingCount())
        assertNull(account.sync.getLastSyncTimestampEpochMs())
        assertEquals(1, syncService.upsertedIds.size)
        syncService.failPull = null
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertNotNull(account.sync.getLastSyncTimestampEpochMs())
        val pulls = syncService.recordPulls
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertEquals(pulls, syncService.recordPulls)
        assertEquals(1, syncService.upsertedIds.size)
    }

    @Test
    fun profileCooldownAndPermanentHoldPreserveLocalWorkWithoutFitnessConsent() = runBlocking {
        val account = coordinator.requireScope(userId)
        account.profile.setSyncEnabled(false)
        val first = UserProfile(userId, displayName = "Pending", onboardingCompleted = true, recordVersion = 1)
        account.profile.savePendingProfile(first).getOrThrow()
        authService.profileFailure = AuthError.RateLimited(retryAfterSeconds = 120)
        assertEquals(ListenableWorker.Result.retry(), deliver())
        val state = account.database.syncStateDao()
        val deadline = state.getState("background_profile_backoff_until")
        assertNotNull(deadline)
        assertEquals(ListenableWorker.Result.retry(), deliver())
        assertEquals(deadline, state.getState("background_profile_backoff_until"))
        assertEquals(1, authService.profileUpdates)
        state.deleteState("background_profile_backoff_until")
        authService.profileFailure = AuthError.Unknown("nonretryable response")
        val held = deliver()
        assertNotEquals(ListenableWorker.Result.retry(), held)
        assertNotEquals(ListenableWorker.Result.success(), held)
        assertEquals(2, authService.profileUpdates)
        assertEquals(held, deliver())
        assertEquals(2, authService.profileUpdates)
        assertNotNull(account.profile.getPendingProfileMutation())
        assertEquals(0, syncService.recordPulls)
    }

    @Test
    fun heldScalarDoesNotBlockOtherEntitiesOrRetryOnRecovery() = runBlocking {
        val account = coordinator.requireScope(userId)
        account.profile.setSyncEnabled(true)
        account.hydration.addEntry(250, Instant.now(), ZoneId.of("UTC"))
        val held = account.database.syncOutboxDao().getPendingMutations().single()
        account.database.syncOutboxDao().updateAttempt(held.id, 0, 1L, "Pending: COMPATIBILITY")
        account.hydration.addEntry(500, Instant.now(), ZoneId.of("UTC"))
        val result = deliver()
        assertNotEquals(ListenableWorker.Result.retry(), result)
        assertNotEquals(ListenableWorker.Result.success(), result)
        assertEquals(held.id, account.database.syncOutboxDao().getPendingMutations().single().id)
        assertEquals(1, syncService.upsertedIds.size)
        assertNotEquals(held.entityId, syncService.upsertedIds.single())
        val pulls = syncService.recordPulls
        assertEquals(result, deliver())
        assertEquals(pulls, syncService.recordPulls)
        assertNull(account.sync.getLastSyncTimestampEpochMs())
    }

    @Test
    fun expiredAccountLeaseRequiresSuccessfulRefreshBeforeFitnessDelivery() = runBlocking {
        val account = coordinator.requireScope(userId)
        account.profile.setSyncEnabled(true)
        account.hydration.addEntry(400, Instant.now(), ZoneId.of("UTC"))
        account.lease.bindSession(userId, "tok-1", expiresAt = 1L)
        authService.refreshFailure = AuthError.NetworkUnavailable()
        assertEquals(ListenableWorker.Result.retry(), deliver())
        assertEquals(1, authService.refreshAttempts)
        assertEquals(0, syncService.recordPulls)
        assertTrue(syncService.upsertedIds.isEmpty())
        assertEquals(1, account.sync.getPendingCount())

        authService.refreshFailure = null
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertEquals(2, authService.refreshAttempts)
        assertEquals(1, syncService.upsertedIds.size)
        assertEquals(0, account.sync.getPendingCount())
    }

    @Test
    fun closingInteractiveOwnerKeepsEstablishedApplicationLeaseForWorker() = runBlocking {
        val before = coordinator.requireScope(userId)
        authRepo.invalidateInFlightAuthentication(keepApplicationAccount = true)
        assertSame(before, coordinator.requireScope(userId))
        assertEquals(userId, authRepo.activeSessionSnapshot()?.userId)
        before.profile.setSyncEnabled(true)
        before.hydration.addEntry(250, Instant.now(), ZoneId.of("UTC"))
        assertEquals(ListenableWorker.Result.success(), deliver())
        assertEquals(1, syncService.upsertedIds.size)
    }
}
