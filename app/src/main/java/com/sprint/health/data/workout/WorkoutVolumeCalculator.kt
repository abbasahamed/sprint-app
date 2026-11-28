package com.sprint.health.data.workout

import com.sprint.health.data.repository.WeightUnit
import java.util.Locale

/**
 * Overflow-safe volume calculator for strength workouts in Sprint.
 *
 * Volume is defined as external resistance multiplied by completed repetitions:
 * Volume = Weight × Reps
 *
 * Only completed sets with valid positive external weight contribute.
 */
object WorkoutVolumeCalculator {

    fun calculateSetVolumeGrams(weightGrams: Int?, reps: Int?): Long {
        if (weightGrams == null || reps == null) return 0L
        if (weightGrams <= 0 || reps <= 0) return 0L
        return weightGrams.toLong() * reps.toLong()
    }

    fun calculateTotalVolumeGrams(sets: List<WorkoutSet>): Long {
        return sets.filter { it.isCompleted }.sumOf {
            calculateSetVolumeGrams(it.weightGrams, it.reps)
        }
    }

    fun calculateSessionVolumeKg(sets: List<WorkoutSet>): Double {
        val totalGrams = calculateTotalVolumeGrams(sets)
        return totalGrams / 1000.0
    }

    fun calculateSessionVolumeLbs(sets: List<WorkoutSet>): Double {
        val totalGrams = calculateTotalVolumeGrams(sets)
        return totalGrams / WeightUnitConverter.GRAMS_PER_POUND
    }

    fun formatVolume(volumeKg: Double, unit: WeightUnit): String {
        if (volumeKg <= 0.0) return "—"
        val displayVal = when (unit) {
            WeightUnit.KG -> volumeKg
            WeightUnit.LBS -> volumeKg * (WeightUnitConverter.GRAMS_PER_KG / WeightUnitConverter.GRAMS_PER_POUND)
        }

        return when {
            displayVal >= 1000.0 -> String.format(Locale.US, "%,.0f %s", displayVal, unit.symbol)
            displayVal % 1.0 == 0.0 -> String.format(Locale.US, "%.0f %s", displayVal, unit.symbol)
            else -> String.format(Locale.US, "%.1f %s", displayVal, unit.symbol)
        }
    }
}
