package com.sprint.health

import com.sprint.health.data.repository.BodyWeightRecord
import com.sprint.health.feature.trends.TrendsCalculations
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TrendsWeightCalculationsTest {

    private val zone = ZoneId.of("UTC")
    private val day1 = LocalDate.of(2024, 11, 10)
    private val day2 = LocalDate.of(2024, 11, 12)
    private val day3 = LocalDate.of(2024, 11, 14)

    @Test
    fun testEmptyRecords() {
        val summary = TrendsCalculations.calculateWeightSummary(emptyList())
        assertTrue(summary.points.isEmpty())
        assertNull(summary.latestWeightKg)
        assertNull(summary.earliestWeightKg)
        assertNull(summary.deltaKg)
    }

    @Test
    fun testSingleDayRecord() {
        val record = BodyWeightRecord(
            id = "1",
            weightGrams = 74500,
            measuredAt = day1.atTime(8, 0).atZone(zone).toInstant(),
            measurementDate = day1,
            createdAt = Instant.now(),
            zone = zone
        )
        val summary = TrendsCalculations.calculateWeightSummary(listOf(record))
        assertEquals(1, summary.points.size)
        assertEquals(74.5, summary.latestWeightKg ?: 0.0, 0.001)
        assertEquals(74.5, summary.earliestWeightKg ?: 0.0, 0.001)
        // Only 1 day -> delta should be null (requires >= 2 days to compute change)
        assertNull(summary.deltaKg)
    }

    @Test
    fun testMultipleDaysDeltaCalculation() {
        val record1 = BodyWeightRecord(
            id = "1",
            weightGrams = 75200, // 75.2 kg
            measuredAt = day1.atTime(8, 0).atZone(zone).toInstant(),
            measurementDate = day1,
            createdAt = Instant.now(),
            zone = zone
        )
        val record2 = BodyWeightRecord(
            id = "2",
            weightGrams = 74800, // 74.8 kg
            measuredAt = day2.atTime(8, 30).atZone(zone).toInstant(),
            measurementDate = day2,
            createdAt = Instant.now(),
            zone = zone
        )
        val record3 = BodyWeightRecord(
            id = "3",
            weightGrams = 74500, // 74.5 kg
            measuredAt = day3.atTime(8, 15).atZone(zone).toInstant(),
            measurementDate = day3,
            createdAt = Instant.now(),
            zone = zone
        )

        val summary = TrendsCalculations.calculateWeightSummary(listOf(record2, record1, record3)) // un-ordered input
        assertEquals(3, summary.points.size)
        assertEquals(day1, summary.points[0].date)
        assertEquals(day2, summary.points[1].date)
        assertEquals(day3, summary.points[2].date)

        assertEquals(75.2, summary.earliestWeightKg ?: 0.0, 0.001)
        assertEquals(74.5, summary.latestWeightKg ?: 0.0, 0.001)
        assertEquals(-0.7, summary.deltaKg ?: 0.0, 0.001) // 74.5 - 75.2 = -0.7
    }

    @Test
    fun testSameDayMultipleMeasurementsAggregation() {
        val morning = BodyWeightRecord(
            id = "1",
            weightGrams = 74200,
            measuredAt = day1.atTime(8, 0).atZone(zone).toInstant(),
            measurementDate = day1,
            createdAt = Instant.now(),
            zone = zone
        )
        val evening = BodyWeightRecord(
            id = "2",
            weightGrams = 74600, // Later in the day
            measuredAt = day1.atTime(20, 0).atZone(zone).toInstant(),
            measurementDate = day1,
            createdAt = Instant.now(),
            zone = zone
        )

        // Aggregation rule: latest measurement of each day
        val summary = TrendsCalculations.calculateWeightSummary(listOf(morning, evening))
        assertEquals(1, summary.points.size)
        assertEquals(74.6, summary.points[0].weightKg, 0.001)
    }
}

