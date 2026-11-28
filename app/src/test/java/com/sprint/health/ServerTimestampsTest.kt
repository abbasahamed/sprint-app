package com.sprint.health

import com.sprint.health.data.local.entity.HydrationEntryEntity
import com.sprint.health.data.sync.MalformedServerRecordException
import com.sprint.health.data.sync.ServerTimestamps
import com.sprint.health.data.sync.SyncMappers
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

/** F-04: server timestamps must parse identically on every supported API level. */
class ServerTimestampsTest {
    private val reference = Instant.ofEpochSecond(1_795_857_600L, 123_456_000L) // 2026-11-28T09:20:00.123456Z

    @Test fun parsesUtcZSuffix() {
        assertEquals(reference, ServerTimestamps.parse("2026-11-28T09:20:00.123456Z", "t"))
    }

    @Test fun parsesPostgrestZeroOffset() {
        assertEquals(reference, ServerTimestamps.parse("2026-11-28T09:20:00.123456+00:00", "t"))
    }

    @Test fun explicitOffsetsPreserveTheActualInstant() {
        assertEquals(reference, ServerTimestamps.parse("2026-11-28T14:50:00.123456+05:30", "t"))
        assertEquals(reference, ServerTimestamps.parse("2026-11-28T04:20:00.123456-05:00", "t"))
    }

    @Test fun supportsAllPostgrestFractionalPrecisions() {
        val base = Instant.ofEpochSecond(1_795_857_600L)
        assertEquals(base, ServerTimestamps.parse("2026-11-28T09:20:00+00:00", "t"))
        assertEquals(base.plusMillis(100), ServerTimestamps.parse("2026-11-28T09:20:00.1+00:00", "t"))
        assertEquals(base.plusMillis(123), ServerTimestamps.parse("2026-11-28T09:20:00.123+00:00", "t"))
        assertEquals(base.plusNanos(123_456_000), ServerTimestamps.parse("2026-11-28T09:20:00.123456+00:00", "t"))
        assertEquals(base.plusNanos(123_456_789), ServerTimestamps.parse("2026-11-28T09:20:00.123456789Z", "t"))
    }

    @Test fun clientFormatterOutputRoundTrips() {
        val epoch = 1_731_670_000_123L
        assertEquals(epoch, ServerTimestamps.parse(SyncMappers.formatEpochToIso(epoch), "t").toEpochMilli())
    }

    @Test fun chronologicalComparisonIsOffsetIndependent() {
        val earlier = ServerTimestamps.parse("2026-11-28T10:00:00.000001+01:00", "t") // 09:00:00.000001Z
        val later = ServerTimestamps.parse("2026-11-28T09:30:00Z", "t")
        assertTrue(earlier < later)
        assertEquals(0, ServerTimestamps.parse("2026-11-28T09:30:00Z", "t")
            .compareTo(ServerTimestamps.parse("2026-11-28T11:30:00+02:00", "t")))
    }

    @Test fun invalidOrMissingInputFailsWithTypedErrorAndNoValueLeak() {
        for (bad in listOf("not-a-time", "2026-11-28T09:20:00", "2026-11-28 09:20:00+00", "2026-13-28T09:20:00Z", "1795860000")) {
            val error = runCatching { ServerTimestamps.parse(bad, "updated_at") }.exceptionOrNull()
            assertTrue(bad, error is MalformedServerRecordException)
            assertFalse(error!!.message!!.contains(bad))
            assertTrue(error.message!!.contains("updated_at"))
        }
        assertTrue(runCatching { ServerTimestamps.parse(null, "created_at") }.exceptionOrNull() is MalformedServerRecordException)
        assertTrue(runCatching { ServerTimestamps.parse("", "created_at") }.exceptionOrNull() is MalformedServerRecordException)
        assertNull(ServerTimestamps.parseOrNull("garbage"))
        assertNull(ServerTimestamps.parseOrNull(null))
    }

    @Test fun mapperReadsServerFormatTimestampsExactly() {
        val row = JSONObject().put("id", "ws-1").put("title", "Legs").put("status", "COMPLETED")
            .put("start_time_epoch_ms", 1L).put("end_time_epoch_ms", 2L).put("elapsed_seconds", 60)
            .put("local_date", "2026-11-28").put("time_zone_id", "UTC").put("notes", JSONObject.NULL).put("routine_id", JSONObject.NULL)
            .put("created_at", "2026-11-28T09:20:00.123456+00:00").put("updated_at", "2026-11-28T10:20:00.5+01:00")
        val session = SyncMappers.jsonToWorkoutSession(row)
        assertEquals(reference.toEpochMilli(), session.createdAtEpochMs)
        assertEquals(Instant.parse("2026-11-28T09:20:00.500Z").toEpochMilli(), session.updatedAtEpochMs)
    }

    @Test fun mapperNeverSubstitutesCurrentTimeForMalformedOrMissingCreatedAt() {
        val json = SyncMappers.hydrationEntryToJson(HydrationEntryEntity("he-1", 250, 1L, 1L, "2026-11-28", "UTC"), "u")
        assertTrue(runCatching { SyncMappers.jsonToHydrationEntry(JSONObject(json.toString()).put("created_at", "yesterday")) }
            .exceptionOrNull() is MalformedServerRecordException)
        assertTrue(runCatching { SyncMappers.jsonToHydrationEntry(JSONObject(json.toString()).apply { remove("created_at") }) }
            .exceptionOrNull() is MalformedServerRecordException)
        assertTrue(runCatching { SyncMappers.parseIsoToEpoch("garbage") }.exceptionOrNull() is MalformedServerRecordException)
    }

    @Test fun incompleteWorkoutIsATypedMalformedRecord() {
        val row = JSONObject().put("status", "ACTIVE")
        assertTrue(runCatching { SyncMappers.jsonToWorkoutSession(row) }.exceptionOrNull() is MalformedServerRecordException)
    }
}
