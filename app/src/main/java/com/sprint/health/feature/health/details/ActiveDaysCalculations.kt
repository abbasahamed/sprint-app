package com.sprint.health.feature.health.details

import java.time.LocalDate
import com.sprint.health.feature.trends.TrendsCalculations

data class ActiveDaysSummary(
    val recordedDays: Int,
    val activeDays: Int,
    val goalsAchieved: Int,
    val totalSteps: Long,
    val averageStepsPerRecordedDay: Long?,
    val isHistoricalGoalAvailable: Boolean = false
)

object ActiveDaysCalculations {

    /**
     * Computes weekly active days, goal adherence, volume, and daily averages.
     *
     * Rules:
     * - Future dates (date > today) are strictly excluded from recorded counts and goal adherence.
     * - Missing records (steps == null) or invalid negative values (steps < 0) are excluded from recorded counts.
     * - A recorded day is any date <= today with a non-null, non-negative step record (including 0).
     * - An active day requires a recorded positive step count (steps > 0).
     * - A goal-achieved day requires recorded steps >= applicable daily goal.
     * - A recorded zero (steps == 0L) is a recorded day that does not meet a positive goal.
     * - If no days have valid records, averageStepsPerRecordedDay is null.
     */
    fun calculate(
        weekDays: List<LocalDate>,
        today: LocalDate,
        stepRecords: Map<LocalDate, Long?>,
        goalRecords: Map<LocalDate, Long?> = emptyMap(),
        currentGoal: Long = 10000L
    ): ActiveDaysSummary {
        var recordedDaysCount = 0
        var activeDaysCount = 0
        var goalsAchievedCount = 0
        val recorded = linkedMapOf<LocalDate, Long>()
        var hasHistoricalGoals = false

        for (date in weekDays) {
            // Strictly exclude future dates
            if (date > today) continue

            val steps = stepRecords[date] ?: continue
            // Invalid negative measurements are excluded from recorded counts
            if (steps < 0L) continue

            recordedDaysCount++
            recorded[date] = steps

            if (steps > 0L) {
                activeDaysCount++
            }

            val historicalGoal = goalRecords[date]
            if (historicalGoal != null && historicalGoal > 0L) {
                hasHistoricalGoals = true
            }
            val applicableGoal = historicalGoal?.takeIf { it > 0L } ?: currentGoal

            if (applicableGoal > 0L && steps >= applicableGoal) {
                goalsAchievedCount++
            }
        }


        return ActiveDaysSummary(
            recordedDays = recordedDaysCount,
            activeDays = activeDaysCount,
            goalsAchieved = goalsAchievedCount,
            totalSteps = TrendsCalculations.totalSteps(recorded),
            averageStepsPerRecordedDay = TrendsCalculations.averageStepsPerRecordedDay(recorded),
            isHistoricalGoalAvailable = hasHistoricalGoals
        )
    }
}
