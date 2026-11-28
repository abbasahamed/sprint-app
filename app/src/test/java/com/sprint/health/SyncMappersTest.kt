package com.sprint.health

import com.sprint.health.data.local.entity.*
import com.sprint.health.data.sync.SyncMappers
import org.junit.Assert.*
import org.junit.Test

class SyncMappersTest {

    @Test
    fun stepGoalSerializationAndDeserialization_preservesValues() {
        val original = StepGoalEntity(
            id = "sg-test-1",
            targetSteps = 12000L,
            effectiveDate = "2026-11-15",
            createdAt = 1731670000000L,
            timeZoneId = "America/New_York"
        )
        val json = SyncMappers.stepGoalToJson(original, "user-123")
        assertEquals("sg-test-1", json.getString("id"))
        assertEquals("user-123", json.getString("user_id"))
        assertEquals(12000L, json.getLong("target_steps"))
        assertEquals("2026-11-15", json.getString("effective_date"))

        val parsed = SyncMappers.jsonToStepGoal(json)
        assertEquals(original.id, parsed.id)
        assertEquals(original.targetSteps, parsed.targetSteps)
        assertEquals(original.effectiveDate, parsed.effectiveDate)
        assertEquals(original.createdAt, parsed.createdAt)
        assertEquals(original.timeZoneId, parsed.timeZoneId)
    }

    @Test
    fun hydrationGoalSerializationAndDeserialization_preservesValues() {
        val original = HydrationGoalEntity(
            id = "hg-test-1",
            targetMl = 3000,
            effectiveDate = "2026-11-15",
            createdAt = 1731670000000L,
            timeZoneId = "UTC"
        )
        val json = SyncMappers.hydrationGoalToJson(original, "user-123")
        assertEquals("hg-test-1", json.getString("id"))
        assertEquals(3000, json.getInt("target_ml"))

        val parsed = SyncMappers.jsonToHydrationGoal(json)
        assertEquals(original.id, parsed.id)
        assertEquals(original.targetMl, parsed.targetMl)
        assertEquals(original.effectiveDate, parsed.effectiveDate)
    }

    @Test
    fun hydrationEntrySerializationAndDeserialization_preservesValues() {
        val original = HydrationEntryEntity(
            id = "he-test-1",
            amountMl = 450,
            consumedAt = 1731671000000L,
            createdAt = 1731671000000L,
            consumptionDate = "2026-11-15",
            timeZoneId = "UTC"
        )
        val json = SyncMappers.hydrationEntryToJson(original, "user-123")
        assertEquals("he-test-1", json.getString("id"))
        assertEquals(450, json.getInt("volume_ml"))
        assertEquals("2026-11-15", json.getString("local_date"))

        val parsed = SyncMappers.jsonToHydrationEntry(json)
        assertEquals(original.id, parsed.id)
        assertEquals(original.amountMl, parsed.amountMl)
        assertEquals(original.consumedAt, parsed.consumedAt)
        assertEquals(original.consumptionDate, parsed.consumptionDate)
    }

    @Test
    fun bodyWeightEntrySerializationAndDeserialization_preservesValues() {
        val original = BodyWeightEntryEntity(
            id = "bw-test-1",
            weightGrams = 73500,
            measuredAt = 1731672000000L,
            measurementDate = "2026-11-15",
            createdAt = 1731672000000L,
            note = "Morning fast",
            timeZoneId = "UTC"
        )
        val json = SyncMappers.bodyWeightEntryToJson(original, "user-123")
        assertEquals("bw-test-1", json.getString("id"))
        assertEquals(73500, json.getInt("weight_grams"))
        assertEquals("Morning fast", json.getString("note"))

        val parsed = SyncMappers.jsonToBodyWeightEntry(json)
        assertEquals(original.id, parsed.id)
        assertEquals(original.weightGrams, parsed.weightGrams)
        assertEquals(original.note, parsed.note)
        assertEquals(original.measuredAt, parsed.measuredAt)
    }

    @Test
    fun workoutSessionSerialization_includesAttributesAndSoftDeletion() {
        val session = WorkoutSessionEntity(
            id = "ws-test-1",
            title = "Chest & Triceps",
            status = "COMPLETED",
            startTimeEpochMs = 1731670000000L,
            endTimeEpochMs = 1731673600000L,
            elapsedSeconds = 3600L,
            lastActiveEpochMs = null,
            localDate = "2026-11-15",
            timeZoneId = "UTC",
            notes = "Great pump",
            routineId = "routine-1",
            createdAtEpochMs = 1731670000000L,
            updatedAtEpochMs = 1731673600000L
        )

        val json = SyncMappers.workoutSessionToJson(session, "user-123", isDeleted = false)
        assertEquals("ws-test-1", json.getString("id"))
        assertEquals("COMPLETED", json.getString("status"))
        assertFalse(json.has("deleted_at"))

        val deletedJson = SyncMappers.workoutSessionToJson(session, "user-123", isDeleted = true)
        assertTrue(deletedJson.has("deleted_at"))
    }
}
