package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.sync.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import java.time.LocalDate
import java.time.Instant
import java.util.UUID

class SyncIntegrityRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val user = "sync_integrity_${UUID.randomUUID()}"
    private class Service : SupabaseSyncService {
        override val isConfigured = true
        val rows = mutableMapOf<String,JSONArray>()
        val written = mutableMapOf<String,JSONObject>()
        var failPull: String? = null
        var failPush = false
        var failPushWith401 = false
        var failPushWith400 = false
        var failTrainingConflict = false
        var customUpsertResponse: JSONArray? = null
        val tokensReceived = mutableListOf<String>()
        var largestBatch = 0
        var entered: CompletableDeferred<Unit>? = null
        var release: CompletableDeferred<Unit>? = null
        var calls = 0
        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> {
            tokensReceived.add(accessToken)
            if (failPushWith401) {
                failPushWith401 = false
                return Result.failure(UnauthorizedException("HTTP 401 Unauthorized"))
            }
            if (failPushWith400) {
                return Result.failure(SyncHttpException(400, "22023")) // structured contract of RealSupabaseSyncService
            }
            largestBatch = maxOf(largestBatch,records.size)
            val arr = JSONArray()
            records.forEach {
                written[it.getString("id")] = it
                arr.put(it)
            }
            if (failPush) { failPush = false; return Result.failure(Exception("Interrupted response")) }
            return Result.success(customUpsertResponse ?: arr)
        }
        var graphRevision = 0
        override suspend fun commitTrainingGraph(type: String, graph: JSONObject, accessToken: String, mutationId: String) =
            pushTrainingGraph(type, graph, accessToken).map { GraphCommit(++graphRevision, false) }
        override suspend fun pushTrainingGraph(type: String, graph: JSONObject, accessToken: String): Result<Unit> {
            if (failTrainingConflict) {
                return Result.failure(SyncHttpException(409, "23505")) // structured contract of RealSupabaseSyncService
            }
            return super.pushTrainingGraph(type, graph, accessToken)
        }
        override suspend fun pullRecords(tableName: String,userId: String,updatedAfterIso: String?,accessToken: String): Result<JSONArray> {
            check(updatedAfterIso == null)
            calls++
            entered?.let { entered = null; it.complete(Unit); release?.await() }
            return if (tableName == failPull) Result.failure(Exception("Interrupted pull")) else Result.success(rows[tableName] ?: JSONArray())
        }
        override suspend fun deleteUserAccount(accessToken: String) = Result.success(Unit)
    }
    private val service = Service()
    private val coordinator = AccountScopeCoordinator(context,service)
    private val id = UUID.randomUUID().toString()
    private fun goal(target: Int=12000,version: String="2031-01-01T00:00:00Z") = JSONObject()
        .put("id",id).put("user_id",user).put("target_steps",target).put("effective_date",LocalDate.now().toString())
        .put("created_at",version).put("updated_at",version).put("time_zone_id","UTC")
    @Before fun setup() { coordinator.switchToAccount(user); coordinator.requireScope(user).profile.setSyncEnabled(true); coordinator.requireScope(user).lease.bindSession(user,"test-token") }
    @After fun cleanup() = runBlocking {
        val account=coordinator.requireScope(user); coordinator.signOut(); account.lease.closed.await()
        context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db")
        Unit
    }
    @Test(timeout = 20000) fun failedPullAppliesNothingAndDoesNotAdvanceCompletion() = runBlocking {
        val account=coordinator.requireScope(user)
        service.rows["user_step_goals"]=JSONArray().put(goal())
        service.failPull="user_body_weight_entries"
        assertTrue(account.sync.pullRemoteChanges(user,"test-token").isFailure)
        assertTrue(account.database.stepGoalDao().getAllGoals().isEmpty())
        assertNull(account.sync.getLastSyncTimestampEpochMs())
        service.failPull=null
        account.sync.pullRemoteChanges(user,"test-token").getOrThrow()
        assertEquals(1,account.database.stepGoalDao().getAllGoals().size)
    }
    @Test(timeout = 20000) fun malformedLaterFamilyRollsBackEarlierRows() = runBlocking {
        val account=coordinator.requireScope(user)
        service.rows["user_step_goals"]=JSONArray().put(goal())
        service.rows["user_workout_routines"]=JSONArray().put(JSONObject().put("user_id","other").put("id","bad"))
        assertTrue(runCatching { account.sync.pullRemoteChanges(user,"test-token").getOrThrow() }.isFailure)
        assertTrue(account.database.stepGoalDao().getAllGoals().isEmpty())
        assertNull(account.sync.getLastSyncTimestampEpochMs())
    }
    @Test(timeout = 20000) fun repeatedAndOutOfOrderDeliveryIsIdempotent() = runBlocking {
        val account=coordinator.requireScope(user)
        service.rows["user_step_goals"]=JSONArray().put(goal())
        repeat(2) { account.sync.pullRemoteChanges(user,"test-token").getOrThrow() }
        service.rows["user_step_goals"]=JSONArray().put(goal(9000,"2030-01-01T00:00:00Z"))
        account.sync.pullRemoteChanges(user,"test-token").getOrThrow()
        assertEquals(12000,account.database.stepGoalDao().getAllGoals().single().targetSteps.toInt())
        service.rows["user_step_goals"]=JSONArray().put(goal(13000))
        account.sync.pullRemoteChanges(user,"test-token").getOrThrow()
        assertEquals(13000,account.database.stepGoalDao().getAllGoals().single().targetSteps.toInt())
    }
    @Test(timeout = 20000) fun pendingLocalWriteIsNotOverwrittenByPull() = runBlocking {
        val account=coordinator.requireScope(user)
        account.stepGoal.setGoal(15000,LocalDate.now()).getOrThrow()
        val local=account.database.stepGoalDao().getAllGoals().single()
        service.rows["user_step_goals"]=JSONArray().put(goal(9000).put("id",local.id))
        account.sync.pullRemoteChanges(user,"test-token").getOrThrow()
        assertEquals(15000,account.stepGoal.getGoalForDate(LocalDate.now()).toInt())
        assertEquals(1,account.sync.getPendingCount())
    }
    @Test(timeout = 20000) fun deletionReceiptWinsOverQueuedWriteAndDelayedResponse() = runBlocking {
        val account=coordinator.requireScope(user)
        account.stepGoal.setGoal(15000,LocalDate.now()).getOrThrow()
        val local=account.database.stepGoalDao().getAllGoals().single()
        service.rows["sync_deleted_ids"]=JSONArray().put(JSONObject().put("id",UUID.randomUUID().toString()).put("user_id",user)
            .put("entity_table","user_step_goals").put("entity_id",local.id).put("updated_at","2020-01-01T00:00:00Z"))
        service.rows["user_step_goals"]=JSONArray().put(goal().put("id",local.id))
        account.sync.pullRemoteChanges(user,"test-token").getOrThrow()
        assertTrue(account.database.stepGoalDao().getAllGoals().isEmpty()); assertEquals(0,account.sync.getPendingCount())
        service.rows.remove("sync_deleted_ids")
        account.sync.pullRemoteChanges(user,"test-token").getOrThrow()
        assertTrue(account.database.stepGoalDao().getAllGoals().isEmpty())
    }
    @Test(timeout = 20000) fun duplicateQueuedIdsAreCoalescedAndLostAckRetriesSafely() = runBlocking {
        val account=coordinator.requireScope(user)
        repeat(2) { account.sync.enqueueMutation(SyncEntityType.STEP_GOAL,id,SyncMutationType.UPSERT,goal().put("user_id","")) }
        service.failPush=true
        assertTrue(account.sync.pushPendingMutations(user,"test-token").isFailure)
        assertEquals(2,account.sync.getPendingCount())
        assertEquals(2,account.sync.pushPendingMutations(user,"test-token").getOrThrow())
        assertEquals(1,service.largestBatch); assertEquals(1,service.written.size)
        assertEquals(user,service.written[id]!!.getString("user_id")); assertEquals(0,account.sync.getPendingCount())
    }
    @Test(timeout = 20000) fun completeSyncCyclesAreSerialized() = runBlocking {
        val account=coordinator.requireScope(user)
        val entered=CompletableDeferred<Unit>(); val release=CompletableDeferred<Unit>()
        service.entered=entered; service.release=release
        val first=async { account.sync.syncAll(user,"test-token") }
        entered.await()
        val second=async(start=CoroutineStart.UNDISPATCHED) { account.sync.syncAll(user,"test-token") }
        assertEquals(1,service.calls)
        release.complete(Unit)
        assertTrue(first.await() is SyncResult.Success); assertTrue(second.await() is SyncResult.Success)
    }
    @Test(timeout = 20000) fun allRootFamiliesReplayAndDeleteAtomically() = runBlocking {
        val account=coordinator.requireScope(user)
        fun base() = JSONObject().put("id",UUID.randomUUID().toString()).put("user_id",user)
            .put("created_at","2031-01-01T00:00:00Z").put("updated_at","2031-01-01T00:00:00Z")
        service.rows["user_step_goals"]=JSONArray().put(goal())
        service.rows["user_hydration_goals"]=JSONArray().put(base().put("target_ml",2500).put("effective_date",LocalDate.now().toString()))
        service.rows["user_hydration_entries"]=JSONArray().put(base().put("volume_ml",250).put("local_date",LocalDate.now().toString()).put("timestamp_epoch_ms",System.currentTimeMillis()))
        service.rows["user_body_weight_entries"]=JSONArray().put(base().put("weight_grams",72000).put("local_date",LocalDate.now().toString()).put("timestamp_epoch_ms",System.currentTimeMillis()))
        service.rows["user_workout_sessions"]=JSONArray().put(base().put("title","Completed").put("status","COMPLETED").put("start_time_epoch_ms",0)
            .put("elapsed_seconds",60).put("local_date",LocalDate.now().toString()).put("time_zone_id","UTC"))
        service.rows["user_workout_routines"]=JSONArray().put(base().put("name","Routine").put("description","").put("target_muscles","").put("equipment","")
            .put("difficulty","").put("estimated_minutes",10).put("is_custom",true))
        repeat(2) { account.sync.pullRemoteChanges(user,"test-token").getOrThrow() }
        assertEquals(1,account.database.stepGoalDao().getAllGoals().size)
        assertEquals(1,account.database.hydrationGoalDao().getAllGoals().size)
        assertEquals(1,account.database.hydrationEntryDao().getAllEntries().size)
        assertEquals(1,account.database.bodyWeightEntryDao().getAllEntries().size)
        assertEquals(1,account.database.workoutSessionDao().getCompletedSessions().size)
        assertEquals(1,account.database.workoutRoutineDao().getAllRoutines().size)
        val receipts=JSONArray()
        service.rows.forEach { (table,rows) -> receipts.put(base().put("entity_table",table).put("entity_id",rows.getJSONObject(0).getString("id"))) }
        service.rows["sync_deleted_ids"]=receipts
        repeat(2) { account.sync.pullRemoteChanges(user,"test-token").getOrThrow() }
        assertTrue(account.database.stepGoalDao().getAllGoals().isEmpty())
        assertTrue(account.database.hydrationGoalDao().getAllGoals().isEmpty())
        assertTrue(account.database.hydrationEntryDao().getAllEntries().isEmpty())
        assertTrue(account.database.bodyWeightEntryDao().getAllEntries().isEmpty())
        assertTrue(account.database.workoutSessionDao().getCompletedSessions().isEmpty())
        assertTrue(account.database.workoutRoutineDao().getAllRoutines().isEmpty())
    }
    @Test(timeout = 20000) fun intentionalUndoRecreatesOnceWithNewIdentity() = runBlocking {
        val account=coordinator.requireScope(user)
        account.hydration.addEntry(250).getOrThrow()
        val original=account.hydration.getEntriesForDate(LocalDate.now()).single()
        account.hydration.deleteEntry(original.id).getOrThrow()
        repeat(2) { account.hydration.restoreEntry(original).getOrThrow() }
        val restored=account.hydration.getEntriesForDate(LocalDate.now()).single()
        assertNotEquals(original.id,restored.id); assertEquals(original.amountMl,restored.amountMl)
        account.sync.pushPendingMutations(user,"test-token").getOrThrow()
        assertTrue(service.written[original.id]!!.has("deleted_at"))
        assertEquals(JSONObject.NULL, service.written[restored.id]!!.get("deleted_at"))
        assertEquals(0,account.sync.getPendingCount())
    }
    @Test(timeout = 20000) fun duplicateMutationIdentityDoesNotDuplicateOutbox() = runBlocking {
        val account=coordinator.requireScope(user)
        val mutation=com.sprint.health.data.local.entity.SyncOutboxEntity("same-mutation",SyncEntityType.STEP_GOAL,id,SyncMutationType.UPSERT,goal().toString(),0)
        repeat(2) { account.database.syncOutboxDao().insert(mutation) }
        assertEquals(1,account.sync.getPendingCount())
        account.sync.pushPendingMutations(user,"test-token").getOrThrow()
        assertEquals(1,service.written.size)
    }

    @Test(timeout = 20000) fun conflictingOutboxOwnerNeverReachesTransport() = runBlocking {
        val account=coordinator.requireScope(user)
        account.sync.enqueueMutation(SyncEntityType.STEP_GOAL,id,SyncMutationType.UPSERT,goal().put("user_id","other"))
        assertTrue(runCatching { account.sync.pushPendingMutations(user,"test-token").getOrThrow() }.isFailure)
        assertTrue(service.written.isEmpty()); assertEquals(1,account.sync.getPendingCount())
    }

    @Test(timeout = 20000) fun unauthorizedPushRefreshesTokenAndRetriesSuccessfully() = runBlocking {
        val account = coordinator.requireScope(user)
        account.lease.bindSession(user, "initial-token")
        coordinator.tokenRefresher = {
            account.lease.bindSession(user, "refreshed-token")
            Result.success("refreshed-token")
        }
        service.failPushWith401 = true
        account.hydration.addEntry(500).getOrThrow()
        val res = account.sync.syncAll(user, "initial-token")
        assertTrue(res is SyncResult.Success)
        assertTrue(service.tokensReceived.contains("initial-token"))
        assertTrue(service.tokensReceived.contains("refreshed-token"))
        assertEquals(0, account.sync.getPendingCount())
    }

    @Test(timeout = 20000) fun permanent400ErrorQuarantinesMutationAndDoesNotBlockSubsequentMutations() = runBlocking {
        val account = coordinator.requireScope(user)
        service.failPushWith400 = true
        account.hydration.addEntry(250).getOrThrow()
        val firstPush = account.sync.pushPendingMutations(user, "test-token")
        assertTrue(firstPush.isFailure)

        // Verify quarantined
        val mutations = account.database.syncOutboxDao().getPendingMutations(10)
        assertEquals(1, mutations.size)
        assertEquals(SyncRepository.MAX_OUTBOX_ATTEMPTS, mutations[0].attemptCount)
        assertTrue(mutations[0].errorMessage?.contains("Quarantined") == true)

        // Add second valid mutation and restore service
        service.failPushWith400 = false
        account.hydration.addEntry(500).getOrThrow()
        val secondPush = account.sync.pushPendingMutations(user, "test-token")
        assertTrue(secondPush.isSuccess)
        assertEquals(1, secondPush.getOrThrow())
    }

    @Test(timeout = 20000) fun remoteNewerConflictRejectsPushRetainsOutboxAndDoesNotQuarantine() = runBlocking {
        val account = coordinator.requireScope(user)
        account.hydration.addEntry(250).getOrThrow()
        val entry = account.hydration.getEntriesForDate(LocalDate.now()).single()

        // Simulate remote representation where updated_at is newer and volume is different (remote conflict)
        val conflictRow = JSONObject().apply {
            put("id", entry.id)
            put("user_id", user)
            put("volume_ml", 750)
            put("local_date", LocalDate.now().toString())
            put("timestamp_epoch_ms", System.currentTimeMillis())
            put("time_zone_id", entry.timeZoneId)
            put("deleted_at", JSONObject.NULL)
            put("created_at", "2026-11-16T10:00:00Z")
            put("updated_at", "2026-11-17T12:00:00Z") // newer than client
        }
        service.customUpsertResponse = JSONArray().put(conflictRow)

        val pushRes = account.sync.pushPendingMutations(user, "test-token")
        assertTrue(pushRes.isFailure)

        // Mutation remains in outbox and is NOT quarantined (attemptCount not MAX)
        val mutations = account.database.syncOutboxDao().getPendingMutations(10)
        assertEquals(1, mutations.size)
        assertTrue(mutations[0].attemptCount < SyncRepository.MAX_OUTBOX_ATTEMPTS)
        assertTrue(mutations[0].errorMessage?.contains("Conflict") == true)

        // Remote pull does not overwrite local entry because pending outbox mutation protects it
        service.rows["user_hydration_entries"] = JSONArray().put(conflictRow)
        account.sync.pullRemoteChanges(user, "test-token").getOrThrow()
        val localAfterPull = account.hydration.getEntriesForDate(LocalDate.now()).single()
        assertEquals(250, localAfterPull.amountMl) // Local edit preserved!
    }

    @Test(timeout = 20000) fun trainingGraph409ConflictRetainsRoutineOutboxAndDoesNotQuarantine() = runBlocking {
        val account = coordinator.requireScope(user)
        service.failTrainingConflict = true
        account.sync.enqueueMutation(
            SyncEntityType.WORKOUT_ROUTINE,
            "conflict-routine-id",
            SyncMutationType.UPSERT,
            JSONObject().apply {
                put("id", "conflict-routine-id")
                put("user_id", user)
                put("name", "Local Edits")
                put("description", "")
                put("target_muscles", "")
                put("equipment", "")
                put("difficulty", "Intermediate")
                put("estimated_minutes", 30)
                put("is_custom", true)
                put("created_at", "2026-11-16T10:00:00Z")
                put("updated_at", "2026-11-16T10:00:00Z")
                put("graph_version", 1)
                put("exercises", JSONArray())
                put("sets", JSONArray())
            }
        )

        val pushRes = account.sync.pushPendingMutations(user, "test-token")
        assertTrue(pushRes.isFailure)

        // Routine mutation is retained in outbox and NOT quarantined
        val mutations = account.database.syncOutboxDao().getPendingMutations(10)
        assertEquals(1, mutations.size)
        assertTrue(mutations[0].attemptCount < SyncRepository.MAX_OUTBOX_ATTEMPTS)
        assertTrue(mutations[0].errorMessage?.contains("Conflict") == true)

        // Verify getConflicts reports this entity
        val conflicts = account.sync.getConflicts(user)
        assertEquals(1, conflicts.size)
        assertEquals("conflict-routine-id", conflicts[0].entityId)
    }

    @Test(timeout = 20000) fun userConflictRecoveryKeepRemoteDiscardsOutboxAndPullsRemote() = runBlocking {
        val account = coordinator.requireScope(user)
        account.hydration.addEntry(250).getOrThrow()
        val entry = account.hydration.getEntriesForDate(LocalDate.now()).single()

        val conflictRow = JSONObject().apply {
            put("id", entry.id)
            put("user_id", user)
            put("volume_ml", 800)
            put("local_date", LocalDate.now().toString())
            put("timestamp_epoch_ms", System.currentTimeMillis())
            put("time_zone_id", entry.timeZoneId)
            put("deleted_at", JSONObject.NULL)
            put("created_at", "2026-11-16T10:00:00Z")
            put("updated_at", "2026-11-17T14:00:00Z")
        }
        service.customUpsertResponse = JSONArray().put(conflictRow)
        account.sync.pushPendingMutations(user, "test-token")

        val conflictsBefore = account.sync.getConflicts(user)
        assertEquals(1, conflictsBefore.size)

        // Resolve conflict with KEEP_REMOTE
        service.rows["user_hydration_entries"] = JSONArray().put(conflictRow)
        account.sync.resolveConflict(user, SyncEntityType.HYDRATION_ENTRY, entry.id, ConflictResolution.KEEP_REMOTE, "test-token").getOrThrow()

        // Outbox cleared of conflict
        assertEquals(0, account.sync.getConflicts(user).size)
        assertEquals(0, account.sync.getPendingCount())

        // Remote record pulled into Room
        val updatedLocal = account.hydration.getEntriesForDate(LocalDate.now()).single()
        assertEquals(800, updatedLocal.amountMl)
    }

    @Test(timeout = 20000) fun userConflictRecoveryKeepLocalRefreshesTimestampAndPushesSuccessfully() = runBlocking {
        val account = coordinator.requireScope(user)
        account.hydration.addEntry(350).getOrThrow()
        val entry = account.hydration.getEntriesForDate(LocalDate.now()).single()

        val conflictRow = JSONObject().apply {
            put("id", entry.id)
            put("user_id", user)
            put("volume_ml", 100)
            put("local_date", LocalDate.now().toString())
            put("timestamp_epoch_ms", System.currentTimeMillis())
            put("time_zone_id", entry.timeZoneId)
            put("deleted_at", JSONObject.NULL)
            put("created_at", "2026-11-16T10:00:00Z")
            put("updated_at", "2026-11-17T14:00:00Z")
        }
        service.customUpsertResponse = JSONArray().put(conflictRow)
        account.sync.pushPendingMutations(user, "test-token")
        assertEquals(1, account.sync.getConflicts(user).size)

        // Resolve conflict with KEEP_LOCAL: updates timestamp to now
        account.sync.resolveConflict(user, SyncEntityType.HYDRATION_ENTRY, entry.id, ConflictResolution.KEEP_LOCAL).getOrThrow()

        // Mutation error cleared and ready for retry
        assertEquals(0, account.sync.getConflicts(user).size)
        assertEquals(1, account.sync.getPendingCount())

        // Next push succeeds with fresh local timestamp
        // A faithful server representation of the persisted row (R4.1/B1: values, not timestamps, prove persistence).
        val freshResponse = JSONObject().apply {
            put("id", entry.id)
            put("user_id", user)
            put("volume_ml", 350)
            put("local_date", entry.consumptionDate.toString())
            put("timestamp_epoch_ms", entry.consumedAt.toEpochMilli())
            put("time_zone_id", entry.timeZoneId)
            put("deleted_at", JSONObject.NULL)
            put("created_at", "2026-11-16T10:00:00Z")
            put("updated_at", Instant.now().toString())
        }
        service.customUpsertResponse = JSONArray().put(freshResponse)
        val pushRes = account.sync.pushPendingMutations(user, "test-token")
        assertTrue(pushRes.isSuccess)
        assertEquals(0, account.sync.getPendingCount())
    }
}
