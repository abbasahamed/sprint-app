package com.sprint.health.feature.trends

import com.sprint.health.data.repository.WeightUnit
import java.time.LocalDate

enum class TrendsPeriod(val displayName: String) {
    Week("Week"),
    Month("Month"),
    Year("Year")
}

data class TrendsWeightPoint(
    val date: LocalDate,
    val weightKg: Double,
    val measuredAtMillis: Long
) {
    fun displayValue(unit: WeightUnit): Double =
        WeightUnit.gramsToDisplayValue(WeightUnit.displayValueToGrams(weightKg, WeightUnit.KG), unit)
}

data class TrendsWeightSummary(
    val points: List<TrendsWeightPoint> = emptyList(),
    val latestWeightKg: Double? = null,
    val earliestWeightKg: Double? = null,
    val deltaKg: Double? = null
) {
    fun latestDisplayValue(unit: WeightUnit): Double? =
        latestWeightKg?.let { WeightUnit.gramsToDisplayValue(WeightUnit.displayValueToGrams(it, WeightUnit.KG), unit) }

    fun earliestDisplayValue(unit: WeightUnit): Double? =
        earliestWeightKg?.let { WeightUnit.gramsToDisplayValue(WeightUnit.displayValueToGrams(it, WeightUnit.KG), unit) }

    fun deltaDisplayValue(unit: WeightUnit): Double? =
        if (latestDisplayValue(unit) != null && earliestDisplayValue(unit) != null && points.size >= 2) {
            latestDisplayValue(unit)!! - earliestDisplayValue(unit)!!
        } else null
}

data class TrendsMetrics(
    val totalSteps: Long = 0L,
    val recordedDays: Int = 0,
    val averageSteps: Long? = null,
    val bestDayDate: LocalDate? = null,
    val bestDaySteps: Long? = null,
    val activeDays: Int = 0,
    val goalsAchieved: Int = 0,
    val totalGoalDays: Int = 0,
    val totalDistanceKm: Double? = null,
    val totalEnergyKcal: Int? = null,
    val totalExerciseDurationSeconds: Long? = null,
    val averageSleepDurationMinutes: Int? = null,
    val totalSleepSessions: Int = 0,
    val weeklyHydrationMl: Int? = null,
    val weightSummary: TrendsWeightSummary = TrendsWeightSummary(),
    val totalWorkouts: Int = 0,
    val totalWorkoutDurationSeconds: Long = 0L,
    val totalWorkoutVolumeKg: Double = 0.0,
    val workoutDaysCount: Int = 0
)

data class TrendsUiState(
    val selectedPeriod: TrendsPeriod = TrendsPeriod.Week,
    val weekStart: LocalDate,
    val today: LocalDate,
    val selectedDate: LocalDate? = null,
    val selectedWeightUnit: WeightUnit = WeightUnit.KG,
    val stepRecords: Map<LocalDate, Long?> = emptyMap(),
    val goals: Map<LocalDate, Long> = emptyMap(),
    val metrics: TrendsMetrics = TrendsMetrics(),
    val isPeriodSupported: Boolean = true
)
