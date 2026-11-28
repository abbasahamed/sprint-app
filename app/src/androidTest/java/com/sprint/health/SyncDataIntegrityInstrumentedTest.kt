package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountLease
import com.sprint.health.data.account.AccountScope
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.local.RoomTransactionRunner
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.dao.SyncOutboxDao
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.repository.RoomHydrationRepository
import com.sprint.health.data.sync.*
import com.sprint.health.data.workout.CustomRoutineExercise
import com.sprint.health.data.workout.CustomRoutineSet
import com.sprint.health.data.workout.CustomWorkoutRoutine
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Phase 9 R4 (F-08/F-09/F-10/F-17) with real Room transactions, SQLite failure triggers and an
 * in-process fake backend. Never contacts any Supabase instance.
 */
class SyncDataIntegrityInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val user = "r4_integrity_${UUID.randomUUID()}"
    private val utc = ZoneId.of("UTC")

    private class Service : SupabaseSyncService {
        override val isConfigured = true
        val stored = mutableMapOf<String, JSONObject>()
        val sentIds = mutableListOf<String>()
        var rejectIds = setOf<String>()
        var failAll: Exception? = null
        var lostResponseOnce = false
        var gate: CompletableDeferred<Unit>? = null
        var entered: CompletableDeferred<Unit>? = null
        val rows = mutableMapOf<String, JSONArray>()
        // Graph server model: authoritative revision per root, idempotent per mutation id.
        var firstRevision = 1
        val revisions = mutableMapOf<String, Int>()
        val lastMutation = mutableMapOf<String, String>()
        var graphWrites = 0
        var graphResponseLostOnce = false

        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> {
            entered?.let { entered = null; it.complete(Unit); gate?.await() }
            sentIds += records.map { it.getString("id") }
            failAll?.let { return Result.failure(it) }
            if (records.any { it.getString("id") in rejectIds })
                return Result.failure(SyncHttpException.from(400, """{"code":"23514","message":"weight_grams 73500","details":"eyJsecret"}"""))
            records.forEach { stored[it.getString("id")] = JSONObject(it.toString()) }
            if (lostResponseOnce) { lostResponseOnce = false; return Result.failure(java.net.SocketTimeoutException("lost")) }
            return Result.success(JSONArray().apply { records.forEach { put(it) } })
        }
        override suspend fun commitTrainingGraph(type: String, graph: JSONObject, accessToken: String, mutationId: String): Result<GraphCommit> {
            val id = graph.getString("id"); val current = revisions[id]
            if (current != null && lastMutation[id] == mutationId) return Result.success(GraphCommit(current, true))
            val expected = if (graph.has("expected_revision")) graph.getInt("expected_revision") else null
            if (current != null && expected != current) return Result.failure(SyncHttpException(409, "23505"))
            val next = if (current == null) firstRevision else current + 1
            revisions[id] = next; lastMutation[id] = mutationId; graphWrites++
            if (graphResponseLostOnce) { graphResponseLostOnce = false; return Result.failure(IOException("lost response")) }
            return Result.success(GraphCommit(next, false))
        }
        override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String) =
            Result.success(rows[tableName] ?: JSONArray())
        override suspend fun deleteUserAccount(accessToken: String) = Result.success(Unit)
    }

    private val service = Service()
    private val coordinator = AccountScopeCoordinator(context, service)
    private lateinit var account: AccountScope
    private val db get() = account.database
    private fun sql(statement: String) = db.openHelper.writableDatabase.execSQL(statement)
    private fun failOutboxInserts() = sql("CREATE TRIGGER r4_fail_outbox BEFORE INSERT ON sync_outbox BEGIN SELECT RAISE(ABORT,'controlled'); END")
    private fun allowOutboxInserts() = sql("DROP TRIGGER IF EXISTS r4_fail_outbox")
    private suspend fun outbox() = db.syncOutboxDao().getPendingMutations(Int.MAX_VALUE)

    @Before fun setup() {
        coordinator.switchToAccount(user)
        account = coordinator.requireScope(user)
        account.profile.setSyncEnabled(true)
        account.lease.bindSession(user, "test-token")
    }

    @After fun cleanup() = runBlocking {
        coordinator.currentScope()?.let { coordinator.signOut(); it.lease.closed.await() }
        SprintDatabase.closeAccount(user)
        context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db")
        Unit
    }

    // ---------------------------------------------------------------- F-10 atomicity
    @Test(timeout = 30000) fun entityWriteRollsBackWhenOutboxInsertFails() = runBlocking {
        failOutboxInserts()
        assertTrue(account.hydration.addEntry(300, Instant.now(), utc, "").isFailure)
        assertTrue(account.stepGoal.setGoal(12000, LocalDate.now(), utc).isFailure)
        assertTrue(account.hydration.setHydrationGoal(2600, LocalDate.now(), utc).isFailure)
        assertTrue(runCatching { account.bodyWeight.addRecord(70000, Instant.now(), null, utc, UUID.randomUUID().toString()) }
            .let { it.isFailure || it.getOrThrow().isFailure })
        assertTrue(db.hydrationEntryDao().getAllEntries().isEmpty())
        assertTrue(db.stepGoalDao().getAllGoals().isEmpty())
        assertTrue(db.hydrationGoalDao().getAllGoals().isEmpty())
        assertTrue(db.bodyWeightEntryDao().getAllEntries().isEmpty())
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun outboxRollsBackWhenEntityPersistenceFails() = runBlocking {
        val id = account.bodyWeight.addRecord(70000, Instant.now(), null, utc, UUID.randomUUID().toString()).getOrThrow()
        val before = outbox().size
        // The outbox row is written, then the transaction aborts: neither change may survive.
        sql("CREATE TRIGGER r4_abort_after_outbox AFTER INSERT ON sync_outbox BEGIN SELECT RAISE(ABORT,'controlled'); END")
        assertTrue(runCatching { account.bodyWeight.updateRecord(id, 71000, Instant.now(), "edit", utc) }.let { it.isFailure || it.getOrThrow().isFailure })
        assertEquals(70000, db.bodyWeightEntryDao().getEntryById(id)!!.weightGrams)
        assertEquals(before, outbox().size)
        sql("DROP TRIGGER r4_abort_after_outbox")
        sql("CREATE TRIGGER r4_fail_weight BEFORE UPDATE ON body_weight_entries BEGIN SELECT RAISE(ABORT,'controlled'); END")
        assertTrue(runCatching { account.bodyWeight.updateRecord(id, 72000, Instant.now(), null, utc) }.let { it.isFailure || it.getOrThrow().isFailure })
        assertEquals(before, outbox().size)
    }

    @Test(timeout = 30000) fun deleteAndTombstoneAreAtomic() = runBlocking {
        val id = account.bodyWeight.addRecord(70000, Instant.now(), null, utc, UUID.randomUUID().toString()).getOrThrow()
        failOutboxInserts()
        assertTrue(runCatching { account.bodyWeight.deleteRecord(id) }.let { it.isFailure || it.getOrThrow().isFailure })
        assertNotNull("delete must roll back without its tombstone", db.bodyWeightEntryDao().getEntryById(id))
        assertEquals(listOf(SyncMutationType.UPSERT), outbox().map { it.mutationType })
        allowOutboxInserts()
        account.bodyWeight.deleteRecord(id).getOrThrow()
        assertNull(db.bodyWeightEntryDao().getEntryById(id))
        assertEquals(SyncMutationType.DELETE, outbox().last { it.entityId == id }.mutationType)
        val hydrationId = account.hydration.addEntry(250, Instant.now(), utc, "").getOrThrow()
        failOutboxInserts()
        assertTrue(account.hydration.deleteEntry(hydrationId).isFailure)
        assertNotNull(db.hydrationEntryDao().getEntryById(hydrationId))
    }

    @Test(timeout = 30000) fun undoAndRestoreStayConsistent() = runBlocking {
        val id = account.hydration.addEntry(400, Instant.now(), utc, "").getOrThrow()
        val removed = checkNotNull(account.hydration.deleteEntry(id).getOrThrow())
        failOutboxInserts()
        assertTrue(account.hydration.restoreEntry(removed).isFailure)
        assertTrue(db.hydrationEntryDao().getAllEntries().isEmpty())
        allowOutboxInserts()
        account.hydration.restoreEntry(removed).getOrThrow()
        val restored = db.hydrationEntryDao().getAllEntries().single()
        assertNotEquals("a synchronized deleted ID is never resurrected", id, restored.id)
        assertEquals(setOf(SyncMutationType.UPSERT to id, SyncMutationType.DELETE to id, SyncMutationType.UPSERT to restored.id),
            outbox().map { it.mutationType to it.entityId }.toSet())
        assertEquals(3, outbox().size)
    }

    @Test(timeout = 30000) fun leaseRevocationRollsBackTheMutation() = runBlocking {
        val lease = AccountLease(user, 99)
        val real = db.syncOutboxDao()
        val revoking = object : SyncOutboxDao by real {
            override suspend fun insert(entity: SyncOutboxEntity) { real.insert(entity); lease.invalidate() }
        }
        val repo = RoomHydrationRepository(db.hydrationEntryDao(), db.hydrationGoalDao(), syncOutboxDao = revoking,
            transactions = RoomTransactionRunner(db) { lease.requireActive() })
        assertTrue(runCatching { repo.addEntry(300, Instant.now(), utc, "") }.let { it.isFailure || it.getOrThrow().isFailure })
        assertTrue(db.hydrationEntryDao().getAllEntries().isEmpty())
        assertTrue(outbox().isEmpty())
    }

    // ---------------------------------------------------------------- F-08 outbox
    @Test(timeout = 30000) fun oneInvalidRecordDoesNotQuarantineValidRecords() = runBlocking {
        val ids = (1..3).map { account.hydration.addEntry(100 * it, Instant.now(), utc, "").getOrThrow() }
        service.rejectIds = setOf(ids[1])
        assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure)
        assertEquals(setOf(ids[0], ids[2]), service.stored.keys)
        val held = outbox().single()
        assertEquals(ids[1], held.entityId)
        assertEquals(SyncRepository.MAX_OUTBOX_ATTEMPTS, held.attemptCount)
        assertEquals(1, account.sync.getQuarantinedCount())
        // Sanitized, structured diagnosis; no response body content.
        assertEquals("Quarantined: VALIDATION (HTTP 400, 23514)", held.errorMessage)
        for (leak in listOf("73500", "eyJ", "weight")) assertFalse(held.errorMessage!!.contains(leak))
        // Explicit recovery path.
        service.rejectIds = emptySet()
        assertEquals(1, account.sync.retryQuarantined(user))
        assertEquals(1, account.sync.pushPendingMutations(user, "test-token").getOrThrow())
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun transientServerAndNetworkFailuresRetainWorkWithoutAttemptCost() = runBlocking {
        repeat(2) { account.hydration.addEntry(200, Instant.now(), utc, "").getOrThrow() }
        for (failure in listOf(SyncHttpException(503), IOException("reset"), SyncHttpException(500))) {
            service.failAll = failure
            repeat(3) { assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure) }
            assertEquals(2, outbox().size)
            assertTrue(outbox().all { it.attemptCount == 0 && it.errorMessage!!.startsWith("Pending") })
        }
        assertEquals(0, account.sync.getQuarantinedCount())
    }

    @Test(timeout = 30000) fun rateLimitingNeverQuarantines() = runBlocking {
        account.stepGoal.setGoal(11000, LocalDate.now(), utc).getOrThrow()
        service.failAll = SyncHttpException(429, retryAfterSeconds = 30)
        repeat(SyncRepository.MAX_OUTBOX_ATTEMPTS + 2) { assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure) }
        assertEquals(0, account.sync.getQuarantinedCount())
        assertEquals("Pending: RATE_LIMITED (HTTP 429)", outbox().single().errorMessage)
        service.failAll = null
        assertEquals(1, account.sync.pushPendingMutations(user, "test-token").getOrThrow())
    }

    @Test(timeout = 30000) fun genuineConflictRetainsResolutionMetadata() = runBlocking {
        val id = account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        service.failAll = SyncHttpException(409, "23505")
        assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure)
        val conflict = account.sync.getConflicts(user).single()
        assertEquals(id, conflict.entityId)
        assertTrue(conflict.errorMessage.startsWith("Conflict"))
        assertEquals(0, outbox().single().attemptCount)
    }

    @Test(timeout = 30000) fun lostResponseRetryDoesNotDuplicateRemoteRecords() = runBlocking {
        val id = account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        service.lostResponseOnce = true
        assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure)
        assertEquals(1, outbox().size)
        assertEquals(1, account.sync.pushPendingMutations(user, "test-token").getOrThrow())
        assertEquals(listOf(id, id), service.sentIds)
        assertEquals(1, service.stored.size)
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun cancellationLeavesPendingWorkRecoverable() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        val entered = CompletableDeferred<Unit>(); val gate = CompletableDeferred<Unit>()
        service.entered = entered; service.gate = gate
        val captured = account
        val running = async(Dispatchers.Default) { runCatching { captured.sync.pushPendingMutations(user, "test-token") } }
        entered.await()
        coordinator.signOut()
        gate.complete(Unit)
        assertTrue(running.await().exceptionOrNull() is CancellationException)
        captured.lease.closed.await()
        val reopened = SprintDatabase.forAccount(context, user)
        try {
            val pending = reopened.syncOutboxDao().getPendingMutations(Int.MAX_VALUE).single()
            assertEquals(0, pending.attemptCount)
        } finally { SprintDatabase.closeAccount(user) }
    }

    // ---------------------------------------------------------------- F-09 revisions / F-17
    private suspend fun saveRoutine(id: String, name: String) = account.routine.saveCustomRoutine(
        CustomWorkoutRoutine(id, name, exercises = listOf(CustomRoutineExercise("$id-ex", id, "squat", "Squat", 0, 1, "5", 60,
            listOf(CustomRoutineSet("$id-set", "$id-ex", 1, 60000, 5, null))))))
    private suspend fun storedRevision(id: String) = db.syncStateDao().getState("remote_revision:WORKOUT_ROUTINE:$id")?.value

    @Test(timeout = 30000) fun newGraphRecordsTheServerCommittedRevision() = runBlocking {
        val id = "r4-routine-${UUID.randomUUID()}"
        service.firstRevision = 7 // anything but the old client guess (2)
        saveRoutine(id, "Created")
        account.sync.pushPendingMutations(user, "test-token").getOrThrow()
        assertEquals("7", storedRevision(id))
    }

    @Test(timeout = 30000) fun createEditPushWithoutPullSucceeds() = runBlocking {
        val id = "r4-routine-${UUID.randomUUID()}"
        saveRoutine(id, "Created")
        account.sync.pushPendingMutations(user, "test-token").getOrThrow()
        saveRoutine(id, "Edited before any pull")
        account.sync.pushPendingMutations(user, "test-token").getOrThrow()
        assertEquals(2, service.revisions[id]); assertEquals("2", storedRevision(id))
        assertTrue(outbox().isEmpty())
        assertTrue(account.sync.getConflicts(user).isEmpty())
    }

    @Test(timeout = 30000) fun idempotentRetryDoesNotAdvanceRevision() = runBlocking {
        val id = "r4-routine-${UUID.randomUUID()}"
        saveRoutine(id, "Created")
        service.graphResponseLostOnce = true
        assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure)
        assertEquals(0, outbox().single().attemptCount)
        account.sync.pushPendingMutations(user, "test-token").getOrThrow()
        assertEquals(1, service.graphWrites)
        assertEquals(1, service.revisions[id]); assertEquals("1", storedRevision(id))
    }

    @Test(timeout = 30000) fun concurrentEditConflictsAndKeepLocalRebasesSafely() = runBlocking {
        val id = "r4-routine-${UUID.randomUUID()}"
        saveRoutine(id, "Created")
        account.sync.pushPendingMutations(user, "test-token").getOrThrow()
        service.revisions[id] = 2 // another device committed meanwhile
        saveRoutine(id, "Local edit")
        assertTrue(account.sync.pushPendingMutations(user, "test-token").isFailure)
        assertTrue(account.sync.getConflicts(user).single().errorMessage.startsWith("Conflict"))
        // A pull reports the server revision but must not overwrite the pending local edit.
        service.rows["user_workout_routines"] = JSONArray().put(JSONObject().put("id", id).put("user_id", user)
            .put("graph_version", 0).put("revision", 2).put("updated_at", "2026-11-28T09:00:00.123456+00:00"))
        account.sync.pullRemoteChanges(user, "test-token").getOrThrow()
        assertEquals("Local edit", db.workoutRoutineDao().getRoutineById(id)!!.name)
        // KEEP_LOCAL rebases onto the reported revision; no infinite conflict loop, no clock guess.
        account.sync.resolveConflict(user, SyncEntityType.WORKOUT_ROUTINE, id, ConflictResolution.KEEP_LOCAL).getOrThrow()
        account.sync.pushPendingMutations(user, "test-token").getOrThrow()
        assertEquals(3, service.revisions[id]); assertEquals("3", storedRevision(id))
        assertTrue(account.sync.getConflicts(user).isEmpty())
    }
}
