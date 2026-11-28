package com.sprint.health.feature.today

import com.sprint.health.data.health.SleepSession
import com.sprint.health.data.health.SleepStage
import com.sprint.health.ui.components.SprintMetricDisplay
import java.time.Instant
import java.time.LocalDate

/** Synthetic, coherent 2024 fixture; this source set is absent from release. */
class TodayDataProviderImpl(private val noData: Boolean = false) : TodayDataProvider {
    override val today: LocalDate = LocalDate.of(2024, 11, 13)
    override val isDevelopment get() = !noData
    private val values = mapOf(today.minusDays(2) to 8840L, today.minusDays(1) to 9180L, today to 8432L)
    override fun steps(date: LocalDate) = if (noData) null else values[date]
    override fun measurements(date: LocalDate): TodayMeasurements {
        if (noData) return TodayMeasurements()
        val steps = values[date] ?: return TodayMeasurements(goal = 10000)
        val todayBedtime = Instant.parse("2024-11-12T23:18:00Z")
        val todayWakeTime = Instant.parse("2024-11-13T07:00:00Z")
        val yesterdayBedtime = Instant.parse("2024-11-11T23:30:00Z")
        val yesterdayWakeTime = Instant.parse("2024-11-12T07:00:00Z")
        return when (date) {
            today.minusDays(2) -> TodayMeasurements(
                steps = steps,
                stepState = SprintMetricDisplay.Reading(""),
                goal = 10000,
                distance = SprintMetricDisplay.Reading("6.1"),
                energy = SprintMetricDisplay.Reading("425"),
                activeTime = SprintMetricDisplay.Reading("58"),
                sleep = SprintMetricDisplay.Reading("7h 15m"),
                hydrationMl = 2000,
                hydrationGoalMl = 2500,
                weightKg = 74.4,
                weightState = SprintMetricDisplay.Reading("74.4")
            )
            today.minusDays(1) -> TodayMeasurements(
                steps = steps,
                stepState = SprintMetricDisplay.Reading(""),
                goal = 10000,
                distance = SprintMetricDisplay.Reading("6.3"),
                energy = SprintMetricDisplay.Reading("443"),
                activeTime = SprintMetricDisplay.Reading("56"),
                sleep = SprintMetricDisplay.Reading("7h 30m"),
                sleepSession = SleepSession(
                    id = "demo_sleep_yesterday",
                    startTime = yesterdayBedtime,
                    endTime = yesterdayWakeTime,
                    durationMinutes = 450,
                    attributedDate = today.minusDays(1),
                    stages = emptyList() // Without stages
                ),
                hydrationMl = 2250,
                hydrationGoalMl = 2500,
                weightKg = 74.3,
                weightState = SprintMetricDisplay.Reading("74.3")
            )
            today -> TodayMeasurements(
                steps = steps,
                stepState = SprintMetricDisplay.Reading(""),
                goal = 10000,
                distance = SprintMetricDisplay.Reading("5.8"),
                energy = SprintMetricDisplay.Reading("412"),
                activeTime = SprintMetricDisplay.Reading("54"),
                sleep = SprintMetricDisplay.Reading("7h 42m"),
                sleepSession = SleepSession(
                    id = "demo_sleep_today",
                    startTime = todayBedtime,
                    endTime = todayWakeTime,
                    durationMinutes = 462,
                    attributedDate = today,
                    stages = listOf(
                        SleepStage(4, todayBedtime, todayBedtime.plusSeconds(3600)), // Light (60m)
                        SleepStage(5, todayBedtime.plusSeconds(3600), todayBedtime.plusSeconds(9000)), // Deep (90m)
                        SleepStage(6, todayBedtime.plusSeconds(9000), todayBedtime.plusSeconds(18000)), // REM (150m)
                        SleepStage(4, todayBedtime.plusSeconds(18000), todayWakeTime) // Light (162m)
                    )
                ),
                hydrationMl = 1750,
                hydrationGoalMl = 2500,
                weightKg = 74.2,
                weightState = SprintMetricDisplay.Reading("74.2")
            )
            else -> TodayMeasurements(goal = 10000)
        }
    }
}
