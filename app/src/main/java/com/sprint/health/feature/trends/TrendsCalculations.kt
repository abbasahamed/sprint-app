package com.sprint.health.feature.trends

import com.sprint.health.data.repository.BodyWeightRecord
import java.math.BigInteger
import java.time.LocalDate

object TrendsCalculations {
    private fun stepSum(values: Collection<Long>): BigInteger =
        values.fold(BigInteger.ZERO) { sum, value -> sum + BigInteger.valueOf(value) }

    fun goalEligibleDays(
        records: Map<LocalDate, Long?>,
        today: LocalDate,
        goal: Long
    ): Map<LocalDate, Long?> = records.filter { (day, count) ->
        (day < today || (day == today && count != null && count >= goal)) && (count == null || count >= 0L)
    }

    fun goalEligibleDaysWithGoals(
        records: Map<LocalDate, Long?>,
        today: LocalDate,
        goals: Map<LocalDate, Long>
    ): Map<LocalDate, Long?> = records.filter { (day, count) ->
        val goal = goals[day] ?: 10000L
        (day < today || (day == today && count != null && count >= goal)) && (count == null || count >= 0L)
    }

    /**
     * Calculates the sum of valid non-negative recorded step counts.
     * Null, absent, or invalid negative records are excluded.
     */
    fun totalSteps(records: Map<LocalDate, Long?>): Long {
        val valid = records.values.filterNotNull().filter { it >= 0L }
        return stepSum(valid).min(BigInteger.valueOf(Long.MAX_VALUE)).toLong()
    }

    /**
     * Number of dates that have an actual valid recorded step count (including 0).
     * Invalid negative counts are excluded.
     */
    fun recordedDaysCount(records: Map<LocalDate, Long?>): Int {
        return records.values.count { it != null && it >= 0L }
    }

    /**
     * Average steps per RECORDED day.
     * If 3 days are recorded out of 7, divide strictly by 3, NOT 7!
     * Returns null if no days have valid records.
     */
    fun averageStepsPerRecordedDay(records: Map<LocalDate, Long?>): Long? {
        val valid = records.values.filterNotNull().filter { it >= 0L }
        if (valid.isEmpty()) return null
        val size = BigInteger.valueOf(valid.size.toLong())
        return ((stepSum(valid) + size / BigInteger.valueOf(2)) / size).toLong()
    }

    /**
     * Returns the date and step count of the day with the highest recorded steps.
     * Returns null if no valid records exist.
     */
    fun bestDay(records: Map<LocalDate, Long?>): Pair<LocalDate, Long>? {
        return records.entries
            .filter { it.value != null && it.value!! >= 0L }
            .maxByOrNull { it.value!! }
            ?.let { it.key to it.value!! }
    }

    /**
     * Number of recorded days where the step count was strictly greater than 0.
     */
    fun activeDays(records: Map<LocalDate, Long?>): Int {
        return records.values.count { it != null && it > 0L }
    }

    /**
     * Calculates the number of recorded days that met or exceeded the daily goal.
     * Returns Pair(achievedDays, totalRecordedDaysWithGoal).
     * If dailyGoal is null or <= 0, returns Pair(0, 0).
     */
    fun goalsAchieved(records: Map<LocalDate, Long?>, dailyGoal: Long?): Pair<Int, Int> {
        if (dailyGoal == null || dailyGoal <= 0L) return 0 to 0
        val valid = records.values.filterNotNull().filter { it >= 0L }
        val achieved = valid.count { it >= dailyGoal }
        return achieved to valid.size
    }

    fun goalsAchievedWithGoals(
        records: Map<LocalDate, Long?>,
        goals: Map<LocalDate, Long>
    ): Pair<Int, Int> {
        val valid = records.filter { it.value != null && it.value!! >= 0L }
        val achieved = valid.count { (day, count) ->
            val goal = goals[day] ?: 10000L
            count!! >= goal
        }
        return achieved to valid.size
    }

    /**
     * Calculates the body weight trends summary for a list of raw records.
     * Aggregation rule: latest measurement on each day (maxByOrNull { it.measuredAt }).
     * Sorted chronologically.
     * Earliest is the first measurement date, Latest is the last measurement date.
     * Delta is latest - earliest (null if fewer than 2 distinct measurement dates).
     */
    fun calculateWeightSummary(records: List<BodyWeightRecord>): TrendsWeightSummary {
        if (records.isEmpty()) return TrendsWeightSummary()
        val dailyPoints = records
            .groupBy { it.measurementDate }
            .mapNotNull { (date, dayRecords) ->
                val latestOfDay = dayRecords.maxByOrNull { it.measuredAt } ?: return@mapNotNull null
                TrendsWeightPoint(
                    date = date,
                    weightKg = latestOfDay.weightKg,
                    measuredAtMillis = latestOfDay.measuredAt.toEpochMilli()
                )
            }
            .sortedBy { it.date }

        if (dailyPoints.isEmpty()) return TrendsWeightSummary()

        val earliest = dailyPoints.first().weightKg
        val latest = dailyPoints.last().weightKg
        val delta = if (dailyPoints.size >= 2) (latest - earliest) else null

        return TrendsWeightSummary(
            points = dailyPoints,
            latestWeightKg = latest,
            earliestWeightKg = earliest,
            deltaKg = delta
        )
    }
}
