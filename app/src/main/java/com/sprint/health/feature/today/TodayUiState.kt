package com.sprint.health.feature.today

import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.ui.components.SprintMetricDisplay
import java.time.LocalDate

/** Screen presentation only. Values are independent; null never means a recorded zero. */
data class TodayMeasurements(
    val steps: Long? = null,
    val stepState: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing,
    val goal: Long? = null,
    /** Provider of the visible step value; null when no authoritative source is known. */
    val stepSource: com.sprint.health.feature.health.StepSourceAttribution? = null,
    /** The visible step reading may not cover the whole day (forward-only or partial recording). */
    val stepCoverageMayBeLimited: Boolean = false,
    val distance: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing,
    val energy: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing,
    val activeTime: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing,
    val sleep: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing,
    val sleepSession: com.sprint.health.data.health.SleepSession? = null,
    val hydrationMl: Int? = null,
    val hydrationGoalMl: Int = 2500,
    val weightKg: Double? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val weightState: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing,
    @Deprecated("Deferred from phone-first product scope")
    val restingHeartRate: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Unsupported
)

data class TodayUiState(
    val today: LocalDate,
    val selectedDate: LocalDate = today,
    val weekStart: LocalDate,
    val measurements: TodayMeasurements,
    val weekSteps: Map<LocalDate, Long?>,
    val weekMeasurements: Map<LocalDate, TodayMeasurements> = emptyMap(),
    val lastHydrationEntry: String? = null
)

interface TodayDataProvider {
    val today: LocalDate
    val isDevelopment: Boolean
    fun measurements(date: LocalDate): TodayMeasurements
    fun steps(date: LocalDate): Long?
}
