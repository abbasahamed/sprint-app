package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountScope
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.sync.*
import com.sprint.health.data.workout.CustomRoutineExercise
import com.sprint.health.data.workout.CustomRoutineSet
import com.sprint.health.data.workout.CustomWorkoutRoutine
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Phase 9 R4.1 regression tests on real Room. They cover blocking findings B1 and B2 and the
 * secondary corrections. An in-process fake models the transport contract only. Server SQL
 * semantics are verified separately against local PostgreSQL and PostgREST.
 */
class SyncAcknowledgmentInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val user = "r41_ack_${UUID.randomUUID()}"
    private val utc = ZoneId.of("UTC")

    private class Service : SupabaseSyncService {
        override val isConfigured = true
        /** Returns the representation for a live upsert; default is a faithful echo. */
        var representation: (List<JSONObject>) -> JSONArray = { records -> JSONArray().apply { records.forEach { put(JSONObject(it.toString())) } } }
        var upsertError: Exception? = null
        var rejectIds = setOf<String>()
        var upsertCalls = 0; var pullCalls = 0
        var entered: CompletableDeferred<Unit>? = null; var gate: CompletableDeferred<Unit>? = null
        var capability = true
        var dropGraphResponse = false
        val graphRequests = mutableListOf<Pair<String, String>>()
        val revisions = mutableMapOf<String, Int>(); val receipts = mutableMapOf<String, Int>()
        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> {
            upsertCalls++
            entered?.let { entered = null; it.complete(Unit); gate?.await() }
            upsertError?.let { return Result.failure(it) }
            if (records.any { it.getString("id") in rejectIds }) return Result.failure(SyncHttpException(400, "23514"))
            return Result.success(representation(records.filter { it.isNull("deleted_at") }))
        }
        override suspend fun commitTrainingGraph(type: String, graph: JSONObject, accessToken: String, mutationId: String): Result<GraphCommit> {
            graphRequests += mutationId to graph.toString()
            if (!capability) return Result.failure(SyncCapabilityException("put_training_graph_v3"))
            receipts[mutationId]?.let { return Result.success(GraphCommit(it, true)) }
            val id = graph.getString("id"); val current = revisions[id]
            val expected = if (graph.has("expected_revision")) graph.getInt("expected_revision") else null
            if (current != null && expected != current) return Result.failure(SyncHttpException(409, "23505"))
            val next = (current ?: 0) + 1
            revisions[id] = next; receipts[mutationId] = next
            if (dropGraphResponse) return Result.failure(java.io.IOException("Synthetic lost response"))
            return Result.success(GraphCommit(next, false))
        }
        override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String): Result<JSONArray> {
            pullCalls++; return Result.success(JSONArray())
        }
        override suspend fun deleteUserAccount(accessToken: String) = Result.success(Unit)
    }

    private val service = Service()
    private val coordinator = AccountScopeCoordinator(context, service)
    private lateinit var account: AccountScope
    private val db get() = account.database
    private suspend fun outbox() = db.syncOutboxDao().getPendingMutations(Int.MAX_VALUE)
    private suspend fun push() = account.sync.pushPendingMutations(user, "test-token")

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

    private fun assertPendingProtocol(row: SyncOutboxEntity) {
        assertEquals(0, row.attemptCount)
        assertEquals("Pending: PROTOCOL", row.errorMessage)
    }

    // ---------------------------------------------------------------- B1
    @Test(timeout = 30000) fun emptyRepresentationNeverSettles() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        service.representation = { JSONArray() }
        assertTrue(push().isFailure)
        assertPendingProtocol(outbox().single())
    }

    @Test(timeout = 30000) fun wrongIdOrWrongOwnerRepresentationNeverSettles() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        service.representation = { records -> JSONArray().put(JSONObject(records.single().toString()).put("id", UUID.randomUUID().toString())) }
        assertTrue(push().isFailure); assertPendingProtocol(outbox().single())
        service.representation = { records -> JSONArray().put(JSONObject(records.single().toString()).put("user_id", "someone-else")) }
        assertTrue(push().isFailure); assertPendingProtocol(outbox().single())
        service.representation = { records -> JSONArray().put(JSONObject(records.single().toString())).put(JSONObject(records.single().toString())) }
        assertTrue("duplicate rows are ambiguous", push().isFailure); assertPendingProtocol(outbox().single())
    }

    @Test(timeout = 30000) fun sameTimestampWithDifferentValuesIsAConflictNotAnAcknowledgment() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        // The server kept another device's row with the same updated_at (and same second): values differ.
        service.representation = { records -> JSONArray().put(JSONObject(records.single().toString()).put("volume_ml", 999)) }
        assertTrue(push().isFailure)
        val row = outbox().single()
        assertEquals(SyncFailures.REMOTE_DIFFERS, row.errorMessage)
        assertEquals(1, account.sync.getConflicts(user).size)
        // A missing optional value on the server that the client asserted (weight note) also differs.
        val weightId = account.bodyWeight.addRecord(70000, Instant.now(), "fasted", utc, UUID.randomUUID().toString()).getOrThrow()
        service.representation = { records -> JSONArray().apply { records.forEach { put(JSONObject(it.toString()).put("note", JSONObject.NULL)) } } }
        push()
        assertEquals(SyncFailures.REMOTE_DIFFERS, outbox().single { it.entityId == weightId }.errorMessage)
    }

    @Test(timeout = 30000) fun malformedSuccessfulResponseKeepsWorkPendingAtNoCost() = runBlocking {
        account.stepGoal.setGoal(12000, LocalDate.now(), utc).getOrThrow()
        service.upsertError = SyncProtocolException("upsert representation")
        repeat(SyncRepository.MAX_OUTBOX_ATTEMPTS + 1) { assertTrue(push().isFailure) }
        assertPendingProtocol(outbox().single())
        assertEquals(0, account.sync.getQuarantinedCount())
        service.upsertError = null
        assertEquals(1, push().getOrThrow())
    }

    @Test(timeout = 30000) fun failureBetweenAcknowledgmentAndSettlementLeavesEverythingPending() = runBlocking {
        val id = "r41-routine-${UUID.randomUUID()}"
        saveRoutine(id, "Created")
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER r41_fail_settle BEFORE DELETE ON sync_outbox BEGIN SELECT RAISE(ABORT,'controlled'); END")
        assertTrue(push().isFailure)
        assertEquals(1, outbox().size)
        assertNull("revision must not be applied without its settlement", revision(id))
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER r41_fail_settle")
        // The retry replays the same mutation identity, the server answers from its receipt, and nothing is written twice.
        assertEquals(1, push().getOrThrow())
        assertEquals("1", revision(id)); assertEquals(1, service.revisions[id])
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun newerQueuedEditDuringPushIsNeverSettled() = runBlocking {
        val id = account.bodyWeight.addRecord(70000, Instant.now(), null, utc, UUID.randomUUID().toString()).getOrThrow()
        val entered = CompletableDeferred<Unit>(); val gate = CompletableDeferred<Unit>()
        service.entered = entered; service.gate = gate
        val captured = account
        val running = async(Dispatchers.Default) { captured.sync.pushPendingMutations(user, "test-token") }
        entered.await()
        account.bodyWeight.updateRecord(id, 71000, Instant.now(), "newer", utc).getOrThrow()
        gate.complete(Unit)
        assertEquals(1, running.await().getOrThrow())
        val remaining = outbox().single()
        assertEquals(71000, JSONObject(remaining.payloadJson).getInt("weight_grams"))
        assertEquals(1, push().getOrThrow())
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 60000) fun boundedPagesSettleOnlyTheirOwnRowsAndHeldOlderVersionsAreSuperseded() = runBlocking {
        repeat(SyncRepository.OUTBOX_PAGE_SIZE + 5) { account.hydration.addEntry(100, Instant.now(), utc, "").getOrThrow() }
        assertEquals(SyncRepository.OUTBOX_PAGE_SIZE, push().getOrThrow())
        assertEquals(5, outbox().size)
        assertEquals(5, push().getOrThrow())
        // An older version is held (rejected). A newer valid version is acknowledged and supersedes it.
        val id = account.bodyWeight.addRecord(70000, Instant.now(), null, utc, UUID.randomUUID().toString()).getOrThrow()
        service.rejectIds = setOf(id)
        assertTrue(push().isFailure)
        assertEquals(1, account.sync.getQuarantinedCount())
        account.bodyWeight.updateRecord(id, 72000, Instant.now(), null, utc).getOrThrow()
        service.rejectIds = emptySet()
        assertEquals(2, push().getOrThrow())
        assertEquals(0, account.sync.getQuarantinedCount())
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun payloadIdentityMustMatchOutboxEntity() = runBlocking {
        val payload = JSONObject().put("id", UUID.randomUUID().toString()).put("user_id", "").put("target_steps", 9000)
            .put("effective_date", "2026-11-28").put("time_zone_id", "UTC").put("created_at", "2026-11-28T09:00:00Z").put("updated_at", "2026-11-28T09:00:00Z")
        account.sync.enqueueMutation(SyncEntityType.STEP_GOAL, "a-different-entity", SyncMutationType.UPSERT, payload)
        assertTrue(push().isFailure)
        assertEquals(0, service.upsertCalls)
        assertEquals("Quarantined: VALIDATION", outbox().single().errorMessage)
    }

    // ---------------------------------------------------------------- B2
    @Test(timeout = 30000) fun clockRollbackCannotDiscardLatestQueuedIntent() = runBlocking {
        val id = UUID.randomUUID().toString()
        account.bodyWeight.addRecord(70000, Instant.now(), null, utc, id).getOrThrow()
        account.bodyWeight.updateRecord(id, 71000, Instant.now(), null, utc).getOrThrow()
        val queued = outbox()
        db.syncOutboxDao().insert(queued[0].copy(createdAtEpochMs = 2000))
        db.syncOutboxDao().insert(queued[1].copy(createdAtEpochMs = 1000))
        service.representation = { rows ->
            assertEquals(71000, rows.single().getInt("weight_grams"))
            JSONArray(rows)
        }
        assertEquals(2, push().getOrThrow())
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun incompleteOrIllTypedWritesCannotSettle() = runBlocking {
        val id = UUID.randomUUID().toString()
        account.bodyWeight.addRecord(70000, Instant.now(), null, utc, id).getOrThrow()
        for (field in listOf("timestamp_epoch_ms", "deleted_at")) {
            service.representation = { rows ->
                JSONArray().put(JSONObject(rows.single().toString()).apply { remove(field) })
            }
            assertTrue(push().isFailure)
            assertPendingProtocol(outbox().single())
        }
        service.representation = { rows ->
            JSONArray().put(JSONObject(rows.single().toString()).put("weight_grams", "70000"))
        }
        assertTrue(push().isFailure)
        assertPendingProtocol(outbox().single())
        service.representation = { rows ->
            JSONArray().put(JSONObject(rows.single().toString()).put("weight_grams", 70000.0).put("note", JSONObject.NULL))
        }
        assertEquals(1, push().getOrThrow())
        account.bodyWeight.addRecord(72000, Instant.now(), null, utc, UUID.randomUUID().toString()).getOrThrow()
        val queued = outbox().single()
        db.syncOutboxDao().insert(queued.copy(payloadJson = JSONObject(queued.payloadJson).apply {
            remove("timestamp_epoch_ms")
        }.toString()))
        val calls = service.upsertCalls
        assertTrue(push().isFailure)
        assertEquals(calls, service.upsertCalls)
        assertEquals("Quarantined: VALIDATION", outbox().single().errorMessage)
    }

    @Test(timeout = 30000) fun malformedDeleteAndUpsertCannotReachTransport() = runBlocking {
        val id = UUID.randomUUID().toString()
        account.bodyWeight.addRecord(70000, Instant.now(), null, utc, id).getOrThrow()
        val row = outbox().single()
        db.syncOutboxDao().insert(row.copy(mutationType = SyncMutationType.DELETE))
        assertTrue(push().isFailure)
        assertEquals(0, service.upsertCalls)
        db.syncOutboxDao().insert(row.copy(payloadJson = JSONObject(row.payloadJson).put("deleted_at", Instant.now().toString()).toString()))
        assertTrue(push().isFailure)
        assertEquals(0, service.upsertCalls)
        assertEquals(1, outbox().size)
        db.syncOutboxDao().insert(row.copy(mutationType = SyncMutationType.DELETE,
            payloadJson = JSONObject(row.payloadJson).put("deleted_at", Instant.now().toString()).toString()))
        assertEquals(1, push().getOrThrow())
        assertTrue(outbox().isEmpty())
    }

    @Test(timeout = 30000) fun graphRetryUsesExactDispatchedPayloadDespiteMutableRevisionState() = runBlocking {
        val id = UUID.randomUUID().toString()
        saveRoutine(id, "Pinned graph")
        service.dropGraphResponse = true
        assertTrue(push().isFailure)
        val queued = outbox().single()
        assertNotNull(queued.dispatchedGraphJson)
        db.syncStateDao().setState(com.sprint.health.data.local.entity.SyncStateEntity(
            "remote_revision:WORKOUT_ROUTINE:$id", "2", 0))
        service.dropGraphResponse = false
        assertEquals(1, push().getOrThrow())
        assertEquals(2, service.graphRequests.size)
        assertEquals(service.graphRequests[0], service.graphRequests[1])
        assertEquals("2", revision(id))
    }

    @Test(timeout = 30000) fun localCooldownDoesNotExtendServerDeadline() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        val key = SyncRepository.KEY_BACKOFF_UNTIL_EPOCH_MS
        val deadline = System.currentTimeMillis() + 30_500
        db.syncStateDao().setState(com.sprint.health.data.local.entity.SyncStateEntity(key, deadline.toString(), 0))
        repeat(3) {
            assertTrue(account.sync.syncAll(user, "test-token") is SyncResult.Failure)
            assertEquals(deadline.toString(), db.syncStateDao().getState(key)?.value)
        }
        assertEquals(0, service.upsertCalls)
        assertEquals(0, service.pullCalls)
    }

    private suspend fun saveRoutine(id: String, name: String) = account.routine.saveCustomRoutine(
        CustomWorkoutRoutine(id, name, exercises = listOf(CustomRoutineExercise("$id-ex", id, "squat", "Squat", 0, 1, "5", 60,
            listOf(CustomRoutineSet("$id-set", "$id-ex", 1, 60000, 5, null))))))
    private suspend fun revision(id: String) = db.syncStateDao().getState("remote_revision:WORKOUT_ROUTINE:$id")?.value

    @Test(timeout = 30000) fun missingCapabilityFailsClosedAndKeepsGraphEditsAndRevision() = runBlocking {
        val id = "r41-routine-${UUID.randomUUID()}"
        saveRoutine(id, "Created")
        assertEquals(1, push().getOrThrow()); assertEquals("1", revision(id))
        // Backend rollback: v3 is no longer available.
        service.capability = false
        saveRoutine(id, "Edited during rollback")
        account.hydration.addEntry(250, Instant.now(), utc, "").getOrThrow()
        repeat(SyncRepository.MAX_OUTBOX_ATTEMPTS + 1) { assertTrue(push().isFailure) }
        val held = outbox().single { it.entityType == SyncEntityType.WORKOUT_ROUTINE }
        assertEquals(0, held.attemptCount)
        assertEquals("Pending: COMPATIBILITY", held.errorMessage)
        assertEquals("known revision retained", "1", revision(id))
        assertTrue("independent scalar work still progresses", outbox().none { it.entityType == SyncEntityType.HYDRATION_ENTRY })
        assertEquals(0, account.sync.getQuarantinedCount())
        val failure = account.sync.syncAll(user, "test-token") as SyncResult.Failure
        assertEquals("Cloud Sync needs a server update; changes are kept", failure.message)
        // Capability restored (mixed-version deployment completed): the queued edit commits against revision 1.
        service.capability = true
        assertEquals(1, push().getOrThrow())
        assertEquals("2", revision(id)); assertEquals(2, service.revisions[id])
    }

    // ---------------------------------------------------------------- secondary corrections
    @Test(timeout = 30000) fun retryAfterIsHonouredWithoutRequestsAndPullIsSkippedAfterRateLimit() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        service.upsertError = SyncHttpException(429, retryAfterSeconds = 120)
        assertTrue(account.sync.syncAll(user, "test-token") is SyncResult.Failure)
        assertEquals(0, service.pullCalls)
        val calls = service.upsertCalls
        service.upsertError = null
        val second = account.sync.syncAll(user, "test-token") as SyncResult.Failure
        assertEquals("no request while Retry-After is active", calls, service.upsertCalls)
        assertEquals(0, service.pullCalls)
        assertEquals("Server is busy (HTTP 429)", second.message)
        assertEquals(1, outbox().size)
        assertEquals(0, outbox().single().attemptCount)
    }

    @Test(timeout = 30000) fun retryableTransactionFailuresKeepWorkAtNoCost() = runBlocking {
        account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        for (code in listOf("40001", "40P01")) {
            service.upsertError = SyncHttpException(409, code)
            repeat(SyncRepository.MAX_OUTBOX_ATTEMPTS + 1) { assertTrue(push().isFailure) }
            assertEquals(0, outbox().single().attemptCount)
            assertTrue(account.sync.getConflicts(user).isEmpty())
        }
    }

    @Test(timeout = 30000) fun legacyRawErrorTextIsSanitizedBeforePresentation() = runBlocking {
        db.syncOutboxDao().insert(SyncOutboxEntity(UUID.randomUUID().toString(), SyncEntityType.HYDRATION_ENTRY, "legacy-entry",
            SyncMutationType.UPSERT, "{}", 1L, 0, 1L, "Conflict: Account write failed (409): {\"volume_ml\":73500,\"access_token\":\"eyJabc\"}"))
        val shown = account.sync.getConflicts(user).single().errorMessage
        assertEquals("Conflict: CONFLICT", shown)
        for (leak in listOf("73500", "eyJ", "volume")) assertFalse(shown.contains(leak))
    }

    @Test(timeout = 30000) fun retryHeldItemsIsRejectedWhileASyncIsRunning() = runBlocking {
        val id = account.hydration.addEntry(300, Instant.now(), utc, "").getOrThrow()
        service.rejectIds = setOf(id)
        assertTrue(push().isFailure)
        assertEquals(1, account.sync.getQuarantinedCount())
        account.hydration.addEntry(200, Instant.now(), utc, "").getOrThrow()
        service.rejectIds = emptySet()
        val entered = CompletableDeferred<Unit>(); val gate = CompletableDeferred<Unit>()
        service.entered = entered; service.gate = gate
        val captured = account
        val running = async(Dispatchers.Default) { captured.sync.syncAll(user, "test-token") }
        entered.await()
        assertEquals(0, account.sync.retryQuarantined(user))
        assertEquals("held row untouched by the concurrent retry", 1, account.sync.getQuarantinedCount())
        gate.complete(Unit)
        running.await()
        assertEquals(1, account.sync.retryQuarantined(user))
        assertEquals(0, account.sync.getQuarantinedCount())
    }
}
