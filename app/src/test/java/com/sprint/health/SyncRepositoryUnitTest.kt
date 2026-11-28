package com.sprint.health

import com.sprint.health.data.adoption.LegacyDataSummary
import com.sprint.health.data.sync.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SyncRepositoryUnitTest {

    private class FakeSupabaseSyncService : SupabaseSyncService {
        override val isConfigured: Boolean = true
        val pushedTables = mutableMapOf<String, MutableList<JSONObject>>()
        val remoteTables = mutableMapOf<String, JSONArray>()
        var shouldFailPush = false
        var accountDeleted = false

        override suspend fun upsertRecords(
            tableName: String,
            records: List<JSONObject>,
            accessToken: String
        ): Result<JSONArray> {
            if (shouldFailPush) return Result.failure(Exception("Simulated network failure"))
            pushedTables.computeIfAbsent(tableName) { mutableListOf() }.addAll(records)
            val arr = JSONArray()
            records.forEach { arr.put(it) }
            return Result.success(arr)
        }

        override suspend fun pullRecords(
            tableName: String,
            userId: String,
            updatedAfterIso: String?,
            accessToken: String
        ): Result<JSONArray> {
            return Result.success(remoteTables[tableName] ?: JSONArray())
        }

        override suspend fun deleteUserAccount(accessToken: String): Result<Unit> {
            accountDeleted = true
            return Result.success(Unit)
        }
    }

    @Test
    fun fakeSyncService_upsertsAndRecordsBatchMutations() = runBlocking {
        val service = FakeSupabaseSyncService()
        val records = listOf(
            JSONObject().apply {
                put("id", "rec-1")
                put("user_id", "user-123")
                put("target_steps", 10000)
            }
        )

        val result = service.upsertRecords("user_step_goals", records, "token-xyz")
        assertTrue(result.isSuccess)
        assertEquals(1, service.pushedTables["user_step_goals"]?.size)
        assertEquals("rec-1", service.pushedTables["user_step_goals"]?.first()?.getString("id"))
    }

    @Test
    fun fakeSyncService_handlesPushFailure() = runBlocking {
        val service = FakeSupabaseSyncService()
        service.shouldFailPush = true

        val result = service.upsertRecords("user_step_goals", listOf(JSONObject()), "token-xyz")
        assertTrue(result.isFailure)
        assertEquals("Simulated network failure", result.exceptionOrNull()?.message)
    }

    @Test
    fun fakeSyncService_pullRecords_returnsConfiguredRecords() = runBlocking {
        val service = FakeSupabaseSyncService()
        val mockArray = JSONArray().apply {
            put(JSONObject().apply {
                put("id", "pull-1")
                put("volume_ml", 500)
            })
        }
        service.remoteTables["user_hydration_entries"] = mockArray

        val result = service.pullRecords("user_hydration_entries", "user-123", null, "token-xyz")
        assertTrue(result.isSuccess)
        val pulled = result.getOrThrow()
        assertEquals(1, pulled.length())
        assertEquals(500, pulled.getJSONObject(0).getInt("volume_ml"))
    }

    @Test
    fun fakeSyncService_deleteUserAccount_succeeds() = runBlocking {
        val service = FakeSupabaseSyncService()
        assertFalse(service.accountDeleted)

        val result = service.deleteUserAccount("token-xyz")
        assertTrue(result.isSuccess)
        assertTrue(service.accountDeleted)
    }

    @Test
    fun legacyDataSummary_evaluatesAvailabilityCorrectly() {
        val emptySummary = LegacyDataSummary(
            stepGoalsCount = 0,
            hydrationGoalsCount = 0,
            hydrationEntriesCount = 0,
            weightEntriesCount = 0,
            workoutSessionsCount = 0,
            customRoutinesCount = 0,
            totalCount = 0
        )
        assertFalse(emptySummary.hasDataToAdopt)

        val populatedSummary = LegacyDataSummary(
            stepGoalsCount = 1,
            hydrationGoalsCount = 1,
            hydrationEntriesCount = 5,
            weightEntriesCount = 2,
            workoutSessionsCount = 3,
            customRoutinesCount = 1,
            totalCount = 13
        )
        assertTrue(populatedSummary.hasDataToAdopt)
        assertEquals(13, populatedSummary.totalCount)
    }

    @Test
    fun conflictResolution_model_holds_contract() {
        val conflict = SyncConflictInfo(
            entityType = SyncEntityType.WORKOUT_ROUTINE,
            entityId = "routine-123",
            errorMessage = "Conflict: Remote record is newer",
            lastAttemptEpochMs = 123456789L
        )
        assertEquals(SyncEntityType.WORKOUT_ROUTINE, conflict.entityType)
        assertEquals("routine-123", conflict.entityId)
        assertEquals(ConflictResolution.KEEP_LOCAL, ConflictResolution.valueOf("KEEP_LOCAL"))
        assertEquals(ConflictResolution.KEEP_REMOTE, ConflictResolution.valueOf("KEEP_REMOTE"))
    }
}


