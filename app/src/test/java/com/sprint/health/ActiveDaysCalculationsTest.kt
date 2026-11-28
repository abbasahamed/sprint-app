package com.sprint.health

import com.sprint.health.feature.health.details.ActiveDaysCalculations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ActiveDaysCalculationsTest {

    private val today = LocalDate.of(2024, 11, 13) // Wednesday
    private val mon = today.minusDays(2)           // Nov 11
    private val tue = today.minusDays(1)           // Nov 12
    private val wed = today                        // Nov 13
    private val thu = today.plusDays(1)            // Nov 14 (Future)
    private val fri = today.plusDays(2)            // Nov 15 (Future)
    private val sat = today.plusDays(3)            // Nov 16 (Future)
    private val sun = today.plusDays(4)            // Nov 17 (Future)
    private val weekDays = listOf(mon, tue, wed, thu, fri, sat, sun)

    @Test
    fun testEstablishedDemoDatasetProducesZeroOfThreeGoals() {
        val stepRecords = mapOf(
            mon to 8840L,
            tue to 9180L,
            wed to 8432L,
            thu to null,
            fri to null,
            sat to null,
            sun to null
        )
        val summary = ActiveDaysCalculations.calculate(
            weekDays = weekDays,
            today = today,
            stepRecords = stepRecords,
            currentGoal = 10000L
        )

        assertEquals("Recorded active days must be 3", 3, summary.activeDays)
        assertEquals("Recorded days must be 3", 3, summary.recordedDays)
        assertEquals("Goals achieved must be 0 of 3", 0, summary.goalsAchieved)
        assertEquals("Weekly steps must be 26,452", 26452L, summary.totalSteps)
        assertEquals("Recorded-day average must be 8,817", 8817L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testBelowGoalActivity() {
        val records = mapOf(mon to 7500L)
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(1, summary.recordedDays)
        assertEquals(1, summary.activeDays)
        assertEquals(0, summary.goalsAchieved)
        assertEquals(7500L, summary.totalSteps)
        assertEquals(7500L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testExactGoalAchievement() {
        val records = mapOf(mon to 10000L)
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(1, summary.recordedDays)
        assertEquals(1, summary.activeDays)
        assertEquals(1, summary.goalsAchieved)
        assertEquals(10000L, summary.totalSteps)
        assertEquals(10000L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testAboveGoalActivity() {
        val records = mapOf(mon to 14200L)
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(1, summary.recordedDays)
        assertEquals(1, summary.activeDays)
        assertEquals(1, summary.goalsAchieved)
        assertEquals(14200L, summary.totalSteps)
        assertEquals(14200L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testRecordedZero() {
        // Genuine recorded zero: confirmed rest day with 0 steps
        val records = mapOf(mon to 0L)
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals("0 is a recorded day", 1, summary.recordedDays)
        assertEquals("0 steps is NOT an active day", 0, summary.activeDays)
        assertEquals("0 steps does NOT achieve goal", 0, summary.goalsAchieved)
        assertEquals(0L, summary.totalSteps)
        assertEquals(0L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testMissingRecords() {
        // Past day with no record (null)
        val records = mapOf<LocalDate, Long?>(mon to null)
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(0, summary.recordedDays)
        assertEquals(0, summary.activeDays)
        assertEquals(0, summary.goalsAchieved)
        assertEquals(0L, summary.totalSteps)
        assertNull(summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testFutureDatesExcluded() {
        // Future date must be excluded even if mock mistakenly had data
        val records = mapOf(thu to 15000L, fri to 20000L)
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(thu, fri),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(0, summary.recordedDays)
        assertEquals(0, summary.activeDays)
        assertEquals(0, summary.goalsAchieved)
        assertEquals(0L, summary.totalSteps)
        assertNull(summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testMixedWeeklyData() {
        val records = mapOf(
            mon to 11000L, // Above goal (+1 achieved, +1 active)
            tue to 6000L,  // Below goal (+0 achieved, +1 active)
            wed to 10000L, // Exact goal (+1 achieved, +1 active)
            thu to 0L,     // Recorded rest day, but today is Wednesday so Thu is FUTURE!
            fri to null,   // Missing
            sat to null,   // Future
            sun to null    // Future
        )
        val summary = ActiveDaysCalculations.calculate(
            weekDays = weekDays,
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        // Mon, Tue, Wed are <= today. Thu is > today, so Thu is excluded!
        assertEquals(3, summary.recordedDays)
        assertEquals(3, summary.activeDays)
        assertEquals(2, summary.goalsAchieved)
        assertEquals(27000L, summary.totalSteps)
        assertEquals(9000L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testMixedWeeklyDataWithPastZero() {
        val records = mapOf(
            mon to 11000L, // Above goal (+1 achieved, +1 active)
            tue to 0L,      // Recorded zero (+0 achieved, +0 active)
            wed to 10000L  // Exact goal (+1 achieved, +1 active)
        )
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon, tue, wed),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(3, summary.recordedDays)
        assertEquals(2, summary.activeDays)
        assertEquals(2, summary.goalsAchieved)
        assertEquals(21000L, summary.totalSteps)
        assertEquals(7000L, summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testNoRecordedDays() {
        val records = emptyMap<LocalDate, Long?>()
        val summary = ActiveDaysCalculations.calculate(
            weekDays = weekDays,
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        assertEquals(0, summary.recordedDays)
        assertEquals(0, summary.activeDays)
        assertEquals(0, summary.goalsAchieved)
        assertEquals(0L, summary.totalSteps)
        assertNull(summary.averageStepsPerRecordedDay)
    }

    @Test
    fun testInvalidNegativeStepValuesExcludedFromRecordedDays() {
        val records = mapOf(
            mon to -500L, // Corrupt / invalid negative measurement
            tue to 0L,    // Genuine recorded rest day
            wed to 10000L // Exact goal
        )
        val summary = ActiveDaysCalculations.calculate(
            weekDays = listOf(mon, tue, wed),
            today = today,
            stepRecords = records,
            currentGoal = 10000L
        )
        // Monday (-500) must NOT be counted as a recorded day or active day!
        assertEquals("Invalid negative step count is excluded from recorded days", 2, summary.recordedDays)
        assertEquals("Only Wednesday (> 0) is an active day", 1, summary.activeDays)
        assertEquals("Only Wednesday achieved goal", 1, summary.goalsAchieved)
        assertEquals("Total steps must only sum valid non-negative records", 10000L, summary.totalSteps)
        assertEquals("Average steps divides by valid recorded days (2)", 5000L, summary.averageStepsPerRecordedDay)
    }
}
