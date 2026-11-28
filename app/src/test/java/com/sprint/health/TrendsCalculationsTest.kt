package com.sprint.health

import com.sprint.health.feature.trends.TrendsCalculations
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TrendsCalculationsTest {

    private val monday = LocalDate.of(2024, 11, 11)
    private val tuesday = LocalDate.of(2024, 11, 12)
    private val wednesday = LocalDate.of(2024, 11, 13)
    private val thursday = LocalDate.of(2024, 11, 14)
    private val friday = LocalDate.of(2024, 11, 15)
    private val saturday = LocalDate.of(2024, 11, 16)
    private val sunday = LocalDate.of(2024, 11, 17)

    @Test
    fun testAuthoritativeSpecCalculationExample() {
        val weekRecords = mapOf(
            monday to 8840L,
            tuesday to 9180L,
            wednesday to 8432L,
            thursday to null,
            friday to null,
            saturday to null,
            sunday to null
        )

        // Total: 8840 + 9180 + 8432 = 26,452
        val total = TrendsCalculations.totalSteps(weekRecords)
        assertEquals(26452L, total)

        // Recorded days: 3 (NOT 7!)
        val recordedDays = TrendsCalculations.recordedDaysCount(weekRecords)
        assertEquals(3, recordedDays)

        // Recorded-day average: 26,452 / 3 = 8,817 steps/day
        val average = TrendsCalculations.averageStepsPerRecordedDay(weekRecords)
        assertNotNull(average)
        assertEquals(8817L, average)

        // Best recorded day: Tuesday, 9,180 steps
        val best = TrendsCalculations.bestDay(weekRecords)
        assertNotNull(best)
        assertEquals(tuesday, best!!.first)
        assertEquals(9180L, best.second)

        // Active days (steps > 0): 3
        val active = TrendsCalculations.activeDays(weekRecords)
        assertEquals(3, active)

        // Goals achieved (10,000 goal): 0 out of 3
        val (achieved, goalDays) = TrendsCalculations.goalsAchieved(weekRecords, 10000L)
        assertEquals(0, achieved)
        assertEquals(3, goalDays)
    }

    @Test
    fun testEmptyRecordsHandling() {
        val emptyRecords = emptyMap<LocalDate, Long?>()

        assertEquals(0L, TrendsCalculations.totalSteps(emptyRecords))
        assertEquals(0, TrendsCalculations.recordedDaysCount(emptyRecords))
        assertNull(TrendsCalculations.averageStepsPerRecordedDay(emptyRecords))
        assertNull(TrendsCalculations.bestDay(emptyRecords))
        assertEquals(0, TrendsCalculations.activeDays(emptyRecords))
        assertEquals(0 to 0, TrendsCalculations.goalsAchieved(emptyRecords, 10000L))
    }

    @Test
    fun testGenuineZeroVersusMissingRecords() {
        // Thursday has a genuine 0 steps recorded; Friday has null (missing)
        val records = mapOf(
            wednesday to 5000L,
            thursday to 0L,
            friday to null
        )

        // Total: 5,000
        assertEquals(5000L, TrendsCalculations.totalSteps(records))

        // Recorded days: 2 (Wednesday & Thursday are recorded; Friday is not)
        assertEquals(2, TrendsCalculations.recordedDaysCount(records))

        // Average per recorded day: 5000 / 2 = 2500
        assertEquals(2500L, TrendsCalculations.averageStepsPerRecordedDay(records))

        // Active days: only 1 (steps > 0)
        assertEquals(1, TrendsCalculations.activeDays(records))
    }

    @Test
    fun testGoalCalculationsWithValidAndInvalidGoals() {
        val records = mapOf(
            monday to 12000L,
            tuesday to 9000L,
            wednesday to 10000L,
            thursday to null
        )

        // 2 of 3 achieved (12,000 and 10,000 >= 10,000)
        val (achieved, total) = TrendsCalculations.goalsAchieved(records, 10000L)
        assertEquals(2, achieved)
        assertEquals(3, total)

        // Invalid or null goal
        assertEquals(0 to 0, TrendsCalculations.goalsAchieved(records, null))
        assertEquals(0 to 0, TrendsCalculations.goalsAchieved(records, 0L))
        assertEquals(0 to 0, TrendsCalculations.goalsAchieved(records, -100L))
    }

    @Test
    fun testInvalidNegativeStepsExcluded() {
        val records = mapOf(
            monday to -1000L,   // Corrupt negative value
            tuesday to 0L,      // Recorded zero (rest)
            wednesday to 8000L  // Positive
        )
        // Only Tuesday (0) and Wednesday (8000) are valid recorded days
        assertEquals(8000L, TrendsCalculations.totalSteps(records))
        assertEquals(2, TrendsCalculations.recordedDaysCount(records))
        assertEquals(4000L, TrendsCalculations.averageStepsPerRecordedDay(records))
        assertEquals(1, TrendsCalculations.activeDays(records))
        assertEquals(wednesday to 8000L, TrendsCalculations.bestDay(records))
    }
}

