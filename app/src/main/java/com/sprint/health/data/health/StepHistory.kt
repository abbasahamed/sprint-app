package com.sprint.health.data.health

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

enum class HealthAvailability { Available, InstallRequired, UpdateRequired, Unsupported }
enum class StepAccess { Checking, Granted, Required, Denied, Revoked, InstallRequired, UpdateRequired, Unsupported, Error }

sealed interface StepMeasurement {
    data class Recorded(
        val count: Long,
        val source: StepSource,
        val updatedAt: Instant,
        val freshness: Freshness = Freshness.Current,
        val coverageMayBeLimited: Boolean = false
    ) : StepMeasurement
    enum class Freshness { Current, Refreshing, Stale }
    data object Missing : StepMeasurement
    data object Loading : StepMeasurement
    data object Limited : StepMeasurement
    data object Error : StepMeasurement
    data object Future : StepMeasurement
}

enum class StepSource { HealthConnect, MultipleSources, SprintPhone }

data class StepAggregate(val count: Long, val source: StepSource = StepSource.HealthConnect, val coverageMayBeLimited: Boolean = false)
data class StepWindow(val start: Instant, val end: Instant)

data class StepHistory(
    val today: LocalDate,
    val zone: ZoneId,
    val access: StepAccess = StepAccess.Checking,
    val phoneRecordingSupported: Boolean = false,
    val days: Map<LocalDate, StepMeasurement> = emptyMap()
) {
    fun measurement(date: LocalDate): StepMeasurement = when {
        date > today -> StepMeasurement.Future
        access != StepAccess.Granted -> StepMeasurement.Loading
        else -> days[date] ?: StepMeasurement.Loading
    }
}

interface StepGateway {
    fun availability(): HealthAvailability
    fun phoneRecordingSupported(): Boolean
    suspend fun hasReadPermission(): Boolean
    suspend fun aggregate(window: StepWindow): StepAggregate?
}

object ActivityDates {
    fun weekStart(date: LocalDate, locale: Locale): LocalDate =
        date.with(WeekFields.of(locale).dayOfWeek(), 1)

    fun week(start: LocalDate): List<LocalDate> = (0L..6L).map(start::plusDays)

    fun window(date: LocalDate, zone: ZoneId, now: Instant): StepWindow? {
        val start = date.atStartOfDay(zone).toInstant()
        val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant(), now)
        return if (start < end) StepWindow(start, end) else null
    }
}
