package com.sprint.health.data.health

import com.sprint.health.ui.components.SprintMetricDisplay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

enum class MetricAccess {
    Checking,
    Granted,
    Required,
    Denied,
    Revoked,
    Unsupported,
    Error
}

data class DistanceMeasurement(
    val meters: Double,
    val source: StepSource = StepSource.HealthConnect,
    val updatedAt: Instant = Instant.now()
) {
    val kilometers: Double get() = meters / 1000.0
    val miles: Double get() = meters / 1609.344
}

data class ActiveEnergyMeasurement(
    val kilocalories: Double,
    val source: StepSource = StepSource.HealthConnect,
    val updatedAt: Instant = Instant.now()
) {
    val roundedKcal: Int get() = kilocalories.roundToInt()
}

data class ExerciseDurationMeasurement(
    val durationSeconds: Long,
    val source: StepSource = StepSource.HealthConnect,
    val updatedAt: Instant = Instant.now()
) {
    val durationMinutes: Long get() = durationSeconds / 60L
}

data class SleepStage(
    val stage: Int,
    val startTime: Instant,
    val endTime: Instant
) {
    val durationMinutes: Int
        get() = Duration.between(startTime, endTime).toMinutes().toInt().coerceAtLeast(0)

    val stageName: String
        get() = when (stage) {
            1 -> "Awake" // STAGE_TYPE_AWAKE
            2 -> "Sleeping" // STAGE_TYPE_SLEEPING
            3 -> "Out of bed" // STAGE_TYPE_OUT_OF_BED
            4 -> "Light" // STAGE_TYPE_LIGHT
            5 -> "Deep" // STAGE_TYPE_DEEP
            6 -> "REM" // STAGE_TYPE_REM
            7 -> "Awake in bed" // STAGE_TYPE_AWAKE_IN_BED
            else -> "Unknown"
        }
}

data class SleepSession(
    val id: String,
    val startTime: Instant,
    val endTime: Instant,
    val durationMinutes: Int,
    val attributedDate: LocalDate,
    val title: String? = null,
    val notes: String? = null,
    val stages: List<SleepStage> = emptyList(),
    val source: StepSource = StepSource.HealthConnect
) {
    fun formatBedtime(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val formatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        return startTime.atZone(zone).format(formatter)
    }

    fun formatWakeTime(zone: ZoneId, locale: Locale = Locale.getDefault()): String {
        val formatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        return endTime.atZone(zone).format(formatter)
    }

    val formattedDuration: String
        get() = "${durationMinutes / 60}h ${String.format(Locale.US, "%02dm", durationMinutes % 60)}"
}

data class DailyHealthMeasurements(
    val date: LocalDate,
    val distance: DistanceMeasurement? = null,
    val energy: ActiveEnergyMeasurement? = null,
    val exerciseDuration: ExerciseDurationMeasurement? = null,
    val sleep: SleepSession? = null
)

data class HealthHistory(
    val today: LocalDate,
    val zone: ZoneId,
    val distanceAccess: MetricAccess = MetricAccess.Checking,
    val energyAccess: MetricAccess = MetricAccess.Checking,
    val exerciseAccess: MetricAccess = MetricAccess.Checking,
    val sleepAccess: MetricAccess = MetricAccess.Checking,
    val days: Map<LocalDate, DailyHealthMeasurements> = emptyMap()
) {
    fun distance(date: LocalDate, isMetric: Boolean = true): SprintMetricDisplay = when {
        date > today -> SprintMetricDisplay.Unavailable.Missing
        distanceAccess == MetricAccess.Checking -> SprintMetricDisplay.Unavailable.Loading
        distanceAccess == MetricAccess.Required || distanceAccess == MetricAccess.Denied ->
            SprintMetricDisplay.Unavailable.PermissionRequired
        distanceAccess == MetricAccess.Revoked -> SprintMetricDisplay.Unavailable.PermissionRevoked
        distanceAccess == MetricAccess.Unsupported -> SprintMetricDisplay.Unavailable.Unsupported
        distanceAccess == MetricAccess.Error -> SprintMetricDisplay.Unavailable.Error
        else -> {
            val d = days[date]?.distance
            if (d != null) {
                val value = if (isMetric) d.kilometers else d.miles
                SprintMetricDisplay.Reading(String.format(Locale.US, "%.1f", value))
            } else {
                SprintMetricDisplay.Unavailable.Missing
            }
        }
    }

    fun energy(date: LocalDate): SprintMetricDisplay = when {
        date > today -> SprintMetricDisplay.Unavailable.Missing
        energyAccess == MetricAccess.Checking -> SprintMetricDisplay.Unavailable.Loading
        energyAccess == MetricAccess.Required || energyAccess == MetricAccess.Denied ->
            SprintMetricDisplay.Unavailable.PermissionRequired
        energyAccess == MetricAccess.Revoked -> SprintMetricDisplay.Unavailable.PermissionRevoked
        energyAccess == MetricAccess.Unsupported -> SprintMetricDisplay.Unavailable.Unsupported
        energyAccess == MetricAccess.Error -> SprintMetricDisplay.Unavailable.Error
        else -> {
            val e = days[date]?.energy
            if (e != null) {
                SprintMetricDisplay.Reading("${e.roundedKcal}")
            } else {
                SprintMetricDisplay.Unavailable.Missing
            }
        }
    }

    fun activeTime(date: LocalDate): SprintMetricDisplay = when {
        date > today -> SprintMetricDisplay.Unavailable.Missing
        exerciseAccess == MetricAccess.Checking -> SprintMetricDisplay.Unavailable.Loading
        exerciseAccess == MetricAccess.Required || exerciseAccess == MetricAccess.Denied ->
            SprintMetricDisplay.Unavailable.PermissionRequired
        exerciseAccess == MetricAccess.Revoked -> SprintMetricDisplay.Unavailable.PermissionRevoked
        exerciseAccess == MetricAccess.Unsupported -> SprintMetricDisplay.Unavailable.Unsupported
        exerciseAccess == MetricAccess.Error -> SprintMetricDisplay.Unavailable.Error
        else -> {
            val ex = days[date]?.exerciseDuration
            if (ex != null) {
                SprintMetricDisplay.Reading("${ex.durationMinutes}")
            } else {
                SprintMetricDisplay.Unavailable.Missing
            }
        }
    }

    fun sleep(date: LocalDate): SprintMetricDisplay = when {
        date > today -> SprintMetricDisplay.Unavailable.Missing
        sleepAccess == MetricAccess.Checking -> SprintMetricDisplay.Unavailable.Loading
        sleepAccess == MetricAccess.Required || sleepAccess == MetricAccess.Denied ->
            SprintMetricDisplay.Unavailable.PermissionRequired
        sleepAccess == MetricAccess.Revoked -> SprintMetricDisplay.Unavailable.PermissionRevoked
        sleepAccess == MetricAccess.Unsupported -> SprintMetricDisplay.Unavailable.Unsupported
        sleepAccess == MetricAccess.Error -> SprintMetricDisplay.Unavailable.Error
        else -> {
            val s = days[date]?.sleep
            if (s != null) {
                SprintMetricDisplay.Reading(s.formattedDuration)
            } else {
                SprintMetricDisplay.Unavailable.Missing
            }
        }
    }
}
