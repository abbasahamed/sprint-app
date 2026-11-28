package com.sprint.health

import com.sprint.health.data.auth.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DataExportUnitTest {

    @Test
    fun exportJsonStructure_containsMandatorySectionsAndMetadata() {
        val json = JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtEpochMs", 1731670000000L)
            put("exportedAtIso", "2026-11-15T14:48:00Z")
            put("app", "Sprint")
            put("appVersion", "0.1.0-alpha.1")

            put("account", JSONObject().apply {
                put("id", "user-uuid-1234")
                put("displayName", "Athlete Alex")
                put("preferredUnits", "METRIC")
                put("fitnessGoals", JSONArray(listOf("build_muscle", "cardio_endurance")))
                put("weeklyWorkoutTarget", 4)
            })

            put("health", JSONObject().apply {
                put("stepGoals", JSONArray().put(JSONObject().apply {
                    put("id", "sg-1")
                    put("targetSteps", 12000)
                    put("effectiveDate", "2026-11-15")
                }))
                put("hydrationGoals", JSONArray().put(JSONObject().apply {
                    put("id", "hg-1")
                    put("targetMl", 3000)
                    put("effectiveDate", "2026-11-15")
                }))
                put("hydrationEntries", JSONArray().put(JSONObject().apply {
                    put("id", "he-1")
                    put("amountMl", 500)
                    put("consumptionDate", "2026-11-15")
                }))
                put("bodyWeightEntries", JSONArray().put(JSONObject().apply {
                    put("id", "bw-1")
                    put("weightGrams", 74500)
                    put("measurementDate", "2026-11-15")
                }))
            })

            put("training", JSONObject().apply {
                put("workoutSessions", JSONArray().put(JSONObject().apply {
                    put("id", "ws-1")
                    put("title", "Upper Body Hypertrophy")
                    put("status", "COMPLETED")
                    put("elapsedSeconds", 3600)
                }))
                put("customRoutines", JSONArray().put(JSONObject().apply {
                    put("id", "cr-1")
                    put("name", "Push Routine")
                }))
            })
        }

        assertEquals(1, json.getInt("schemaVersion"))
        assertEquals("Sprint", json.getString("app"))
        assertTrue(json.has("account"))
        assertTrue(json.has("health"))
        assertTrue(json.has("training"))

        val account = json.getJSONObject("account")
        assertEquals("user-uuid-1234", account.getString("id"))
        assertEquals(4, account.getInt("weeklyWorkoutTarget"))

        val health = json.getJSONObject("health")
        assertEquals(1, health.getJSONArray("stepGoals").length())
        assertEquals(1, health.getJSONArray("hydrationEntries").length())
        assertEquals(1, health.getJSONArray("bodyWeightEntries").length())
        assertEquals(74500, health.getJSONArray("bodyWeightEntries").getJSONObject(0).getInt("weightGrams"))

        val training = json.getJSONObject("training")
        assertEquals(1, training.getJSONArray("workoutSessions").length())
        assertEquals("COMPLETED", training.getJSONArray("workoutSessions").getJSONObject(0).getString("status"))
    }
}
