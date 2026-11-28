package com.sprint.health.feature.steps

import com.sprint.health.feature.today.TodayMeasurements
import java.time.LocalDate

enum class StepsPeriod { Day, Week }

data class StepsUiState(
    val today: LocalDate,
    val selectedDate: LocalDate = today,
    val weekStart: LocalDate,
    val period: StepsPeriod = StepsPeriod.Day,
    val measurements: TodayMeasurements,
    val weekSteps: Map<LocalDate, Long?>
)

