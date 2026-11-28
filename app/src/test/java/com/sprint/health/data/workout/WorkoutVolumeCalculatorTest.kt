package com.sprint.health.data.workout

import com.sprint.health.data.repository.WeightUnit
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class WorkoutVolumeCalculatorTest {

    @Test
    fun calculateSetVolumeGrams() {
        assertEquals(0L, WorkoutVolumeCalculator.calculateSetVolumeGrams(null, 10))
        assertEquals(0L, WorkoutVolumeCalculator.calculateSetVolumeGrams(80000, null))
        assertEquals(0L, WorkoutVolumeCalculator.calculateSetVolumeGrams(0, 10))
        assertEquals(0L, WorkoutVolumeCalculator.calculateSetVolumeGrams(80000, 0))

        // 80 kg × 10 reps = 800 kg = 800,000 grams
        assertEquals(800000L, WorkoutVolumeCalculator.calculateSetVolumeGrams(80000, 10))
        // 100 kg × 5 reps = 500,000 grams
        assertEquals(500000L, WorkoutVolumeCalculator.calculateSetVolumeGrams(100000, 5))
    }

    @Test
    fun totalVolumeOnlyIncludesCompletedSets() {
        val sets = listOf(
            WorkoutSet(id = "1", exerciseId = "ex1", setNumber = 1, weightGrams = 80000, reps = 10, isCompleted = true),
            WorkoutSet(id = "2", exerciseId = "ex1", setNumber = 2, weightGrams = 80000, reps = 10, isCompleted = false), // Not completed
            WorkoutSet(id = "3", exerciseId = "ex1", setNumber = 3, weightGrams = null, reps = 15, isCompleted = true) // Bodyweight (null weight)
        )

        assertEquals(800000L, WorkoutVolumeCalculator.calculateTotalVolumeGrams(sets))
        assertEquals(800.0, WorkoutVolumeCalculator.calculateSessionVolumeKg(sets), 0.001)
    }

    @Test
    fun overflowSafetyWithExtremeVolume() {
        // 500 sets of 20 reps @ 200kg (200,000 grams) = 2,000,000,000 grams
        // Fits comfortably within Long without 32-bit integer overflow wrap-around
        val massiveSet = WorkoutSet(
            id = "massive",
            exerciseId = "ex",
            setNumber = 1,
            weightGrams = 200000,
            reps = 10000, // 10,000 reps
            isCompleted = true
        )

        val total = WorkoutVolumeCalculator.calculateTotalVolumeGrams(listOf(massiveSet))
        assertEquals(2000000000L, total)
        assertTrue(total > 0)
    }

    @Test
    fun formatVolumeDisplay() {
        assertEquals("—", WorkoutVolumeCalculator.formatVolume(0.0, WeightUnit.KG))
        assertEquals("800 kg", WorkoutVolumeCalculator.formatVolume(800.0, WeightUnit.KG))
        assertEquals("1,200 kg", WorkoutVolumeCalculator.formatVolume(1200.0, WeightUnit.KG))
        assertEquals("850.5 kg", WorkoutVolumeCalculator.formatVolume(850.5, WeightUnit.KG))

        val lbsFormatted = WorkoutVolumeCalculator.formatVolume(1000.0, WeightUnit.LBS)
        assertTrue(lbsFormatted.contains("lbs"))
    }
}
