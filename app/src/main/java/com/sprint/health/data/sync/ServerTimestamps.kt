package com.sprint.health.data.sync

import org.json.JSONObject
import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * A server record that cannot be applied safely (missing/invalid field, foreign owner,
 * inconsistent graph). The message carries only a fixed description, never record values.
 */
class MalformedServerRecordException(description: String, cause: Throwable? = null) :
    RuntimeException("Malformed server record: $description", cause)

/**
 * Single parser for server-issued (PostgREST/Postgres `timestamptz`) and Sprint-issued ISO-8601
 * timestamps.
 *
 * `Instant.parse` (ISO_INSTANT) only accepts a literal `Z` on Android API 26–33 (OpenJDK 8/11
 * libcore), while PostgREST emits explicit offsets such as `2026-11-28T10:00:00.123456+00:00`.
 * ISO_OFFSET_DATE_TIME accepts both `Z` and `±HH:MM`, plus 0–9 fractional digits, on every
 * supported API level. Invalid or missing input always fails; the current time is never used
 * as a substitute.
 */
object ServerTimestamps {
    private val formatter: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    /** @throws MalformedServerRecordException for null, blank or unparseable input. */
    fun parse(value: String?, field: String): Instant {
        if (value.isNullOrBlank()) throw MalformedServerRecordException("missing $field")
        return try {
            OffsetDateTime.parse(value, formatter).toInstant()
        } catch (e: DateTimeException) {
            throw MalformedServerRecordException("invalid $field", e)
        }
    }

    /** For optional local ordering hints only: null when absent or unparseable. */
    fun parseOrNull(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return try { OffsetDateTime.parse(value, formatter).toInstant() } catch (_: DateTimeException) { null }
    }

    /** Required timestamp field of a server row, in epoch milliseconds. */
    fun requiredEpochMillis(row: JSONObject, field: String): Long =
        parse(if (row.isNull(field)) null else row.optString(field), field).toEpochMilli()
}
