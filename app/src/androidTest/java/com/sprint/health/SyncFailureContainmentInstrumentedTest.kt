package com.sprint.health

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.sync.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * R1 (F-04/F-05) on a real Android runtime with synthetic fixtures and an in-process fake
 * backend. Never contacts any Supabase instance.
 */
class SyncFailureContainmentInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val user = "r1_containment_${UUID.randomUUID()}"
    private val serverTime = "2026-11-28T09:20:00.123456+00:00" // PostgREST timestamptz shape
    private val serverInstant = Instant.ofEpochSecond(1_795_857_600L, 123_456_000L)

    private class Service : SupabaseSyncService {
        override val isConfigured = true
        val rows = mutableMapOf<String, JSONArray>()
        var throwOnPull: Exception? = null
        var throwOnPush: Exception? = null
        var blockPull: CompletableDeferred<Unit>? = null
        var pullEntered: CompletableDeferred<Unit>? = null
        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> {
            throwOnPush?.let { throw it }
            return Result.success(JSONArray().also { arr -> records.forEach { arr.put(it) } })
        }
        override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String): Result<JSONArray> {
            pullEntered?.let { pullEntered = null; it.complete(Unit); blockPull?.await() }
            throwOnPull?.let { throw it }
            return Result.success(rows[tableName] ?: JSONArray())
        }
        override suspend fun deleteUserAccount(accessToken: String) = Result.success(Unit)
    }

    private val service = Service()
    private val coordinator = AccountScopeCoordinator(context, service)

    private fun stepGoal(id: String = UUID.randomUUID().toString(), created: String = serverTime) = JSONObject()
        .put("id", id).put("user_id", user).put("target_steps", 11000).put("effective_date", LocalDate.now().toString())
        .put("created_at", created).put("updated_at", created).put("time_zone_id", "UTC")
    private fun hydration(created: String) = JSONObject().put("id", UUID.randomUUID().toString()).put("user_id", user)
        .put("volume_ml", 300).put("local_date", "2026-11-28").put("timestamp_epoch_ms", 1L).put("time_zone_id", "UTC")
        .put("created_at", created).put("updated_at", created)
    private fun workout(id: String) = JSONObject().put("id", id).put("user_id", user).put("title", "Synthetic")
        .put("status", "COMPLETED").put("start_time_epoch_ms", 1L).put("end_time_epoch_ms", 2L).put("elapsed_seconds", 60)
        .put("local_date", "2026-11-28").put("time_zone_id", "UTC").put("notes", JSONObject.NULL).put("routine_id", JSONObject.NULL)
        .put("graph_version", 0).put("created_at", serverTime).put("updated_at", "2026-11-28T10:20:00.5+01:00")
    private fun routine(id: String) = JSONObject().put("id", id).put("user_id", user).put("name", "Synthetic")
        .put("description", "").put("target_muscles", "").put("equipment", "").put("difficulty", "").put("estimated_minutes", 10)
        .put("is_custom", true).put("graph_version", 0).put("created_at", serverTime).put("updated_at", serverTime)

    @Before fun setup() {
        coordinator.switchToAccount(user)
        coordinator.requireScope(user).profile.setSyncEnabled(true)
        coordinator.requireScope(user).lease.bindSession(user, "test-token")
    }

    @After fun cleanup() = runBlocking {
        coordinator.currentScope()?.let { coordinator.signOut(); it.lease.closed.await() }
        context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(user)}.db")
        Unit
    }

    /** Documents the platform defect (F-04): ISO_INSTANT rejects explicit offsets before API 34. */
    @Test fun platformInstantParseBehaviourAndCentralParser() {
        val platform = runCatching { Instant.parse(serverTime) }
        if (Build.VERSION.SDK_INT <= 33) assertTrue("Instant.parse accepted an offset on API ${Build.VERSION.SDK_INT}", platform.isFailure)
        assertEquals(serverInstant, ServerTimestamps.parse(serverTime, "updated_at"))
        assertEquals(serverInstant, ServerTimestamps.parse("2026-11-28T14:50:00.123456+05:30", "updated_at"))
    }

    @Test(timeout = 30000) fun pullAppliesServerFormatTimestampsExactlyAndReplaysSafely() = runBlocking {
        val account = coordinator.requireScope(user)
        val workoutId = UUID.randomUUID().toString(); val routineId = UUID.randomUUID().toString()
        service.rows["user_step_goals"] = JSONArray().put(stepGoal())
        service.rows["user_hydration_entries"] = JSONArray().put(hydration(serverTime))
        service.rows["user_workout_sessions"] = JSONArray().put(workout(workoutId))
        service.rows["user_workout_routines"] = JSONArray().put(routine(routineId))
        assertTrue(account.sync.pullRemoteChanges(user, "test-token").getOrThrow() >= 4)
        assertEquals(serverInstant.toEpochMilli(), account.database.stepGoalDao().getAllGoals().single().createdAt)
        assertEquals(serverInstant.toEpochMilli(), account.database.hydrationEntryDao().getAllEntries().single().createdAt)
        val session = checkNotNull(account.database.workoutSessionDao().getSessionById(workoutId))
        assertEquals(serverInstant.toEpochMilli(), session.createdAtEpochMs)
        assertEquals(Instant.parse("2026-11-28T09:20:00.500Z").toEpochMilli(), session.updatedAtEpochMs)
        assertNotNull(account.database.workoutRoutineDao().getRoutineById(routineId))
        // Second replay compares the stored server version against the incoming one.
        assertTrue(account.sync.pullRemoteChanges(user, "test-token").isSuccess)
        val result = account.sync.syncAll(user, "test-token")
        assertTrue(result.toString(), result is SyncResult.Success)
    }

    @Test(timeout = 30000) fun malformedServerTimestampFailsWithoutApplyingOrAdvancing() = runBlocking {
        val account = coordinator.requireScope(user)
        account.hydration.addEntry(250, Instant.now(), java.time.ZoneId.of("UTC"), "").getOrThrow()
        val pendingBefore = account.sync.getPendingCount()
        service.rows["user_step_goals"] = JSONArray().put(stepGoal())
        service.rows["user_hydration_entries"] = JSONArray().put(hydration("not-a-timestamp"))
        val pull = account.sync.pullRemoteChanges(user, "test-token")
        assertTrue(pull.exceptionOrNull() is MalformedServerRecordException)
        assertTrue(account.database.stepGoalDao().getAllGoals().isEmpty())
        assertNull(account.sync.getLastSyncTimestampEpochMs())
        assertEquals(pendingBefore, account.sync.getPendingCount())
        val sync = account.sync.syncAll(user, "test-token")
        assertTrue(sync is SyncResult.Failure)
        assertFalse((sync as SyncResult.Failure).message.contains("not-a-timestamp"))
        assertNull(account.sync.getLastSyncTimestampEpochMs())
    }

    @Test(timeout = 30000) fun malformedRemoteRecordShapesNeverThrow() = runBlocking {
        val account = coordinator.requireScope(user)
        val shapes = listOf(
            "user_step_goals" to JSONObject().put("id", "x").put("user_id", user),                 // missing fields
            "user_workout_sessions" to JSONObject().put("id", "y").put("user_id", "someone-else"), // foreign owner
            "user_hydration_entries" to hydration(serverTime).apply { remove("created_at") }       // missing timestamp
        )
        for ((table, row) in shapes) {
            service.rows.clear(); service.rows[table] = JSONArray().put(row)
            val result = account.sync.syncAll(user, "test-token")
            assertTrue("$table: $result", result is SyncResult.Failure)
        }
        assertNull(account.sync.getLastSyncTimestampEpochMs())
    }

    @Test(timeout = 30000) fun thrownNetworkExceptionsAreContainedAndPendingMutationsPreserved() = runBlocking {
        val account = coordinator.requireScope(user)
        account.stepGoal.setGoal(14000, LocalDate.now()).getOrThrow()
        val pending = account.sync.getPendingCount()
        assertTrue(pending > 0)
        service.throwOnPush = IOException("connection reset")
        val push = account.sync.pushPendingMutations(user, "test-token")
        assertTrue(push.exceptionOrNull() is IOException)
        assertEquals(pending, account.sync.getPendingCount())
        assertEquals(0, account.sync.getQuarantinedCount())
        service.throwOnPush = null
        service.throwOnPull = java.net.SocketTimeoutException("timeout")
        val sync = account.sync.syncAll(user, "test-token") as SyncResult.Failure
        assertTrue(sync.isNetworkError)
        assertEquals("Network unavailable", sync.message)
        assertNull(account.sync.getLastSyncTimestampEpochMs())
    }

    @Test(timeout = 30000) fun leaseRevocationDuringSyncPropagatesCancellation() = runBlocking {
        val account = coordinator.requireScope(user)
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        service.pullEntered = entered; service.blockPull = release
        val running = async(Dispatchers.Default) { runCatching { account.sync.syncAll(user, "test-token") } }
        entered.await()
        coordinator.signOut()
        release.complete(Unit)
        val outcome = running.await()
        assertTrue(outcome.toString(), outcome.exceptionOrNull() is CancellationException)
        account.lease.closed.await()
    }
}
