package com.sprint.health.data.workout

import com.sprint.health.data.repository.WeightUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Authoritative unit converter for external lifted resistance in Sprint.
 *
 * Persisted values are ALWAYS stored in canonical integer grams.
 * Standard conversion constant: 1 lb = 453.59237 grams.
 */
object WeightUnitConverter {

    const val GRAMS_PER_POUND = 453.59237
    const val GRAMS_PER_KG = 1000.0
    const val MAX_SUPPORTED_GRAMS = 1_000_000 // 1,000 kg / ~2,204 lbs

    fun kgToGrams(kg: Double): Int {
        require(!kg.isNaN() && !kg.isInfinite() && kg >= 0.0) { "Invalid kg value: $kg" }
        return (kg * GRAMS_PER_KG).roundToInt().coerceAtMost(MAX_SUPPORTED_GRAMS)
    }

    fun lbsToGrams(lbs: Double): Int {
        require(!lbs.isNaN() && !lbs.isInfinite() && lbs >= 0.0) { "Invalid lbs value: $lbs" }
        return (lbs * GRAMS_PER_POUND).roundToInt().coerceAtMost(MAX_SUPPORTED_GRAMS)
    }

    fun gramsToKg(grams: Int): Double {
        return grams / GRAMS_PER_KG
    }

    fun gramsToLbs(grams: Int): Double {
        return grams / GRAMS_PER_POUND
    }

    fun gramsToDisplay(grams: Int, unit: WeightUnit): Double {
        return when (unit) {
            WeightUnit.KG -> gramsToKg(grams)
            WeightUnit.LBS -> gramsToLbs(grams)
        }
    }

    /**
     * Parses user text input in the given display unit into canonical integer grams.
     * Rejects negative numbers, malformed characters, and values exceeding maximum threshold.
     * Returns null for blank or invalid input.
     */
    fun parseInputToGrams(input: String, unit: WeightUnit): Int? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        // Standardize comma decimal separator without altering numeric meaning
        val normalized = trimmed.replace(',', '.')

        val parsedDouble = normalized.toDoubleOrNull() ?: return null
        if (parsedDouble.isNaN() || parsedDouble.isInfinite() || parsedDouble < 0.0) return null

        val maxInput = when (unit) {
            WeightUnit.KG -> MAX_SUPPORTED_GRAMS / GRAMS_PER_KG
            WeightUnit.LBS -> MAX_SUPPORTED_GRAMS / GRAMS_PER_POUND
        }
        if (parsedDouble > maxInput) return null

        val grams = when (unit) {
            WeightUnit.KG -> kgToGrams(parsedDouble)
            WeightUnit.LBS -> lbsToGrams(parsedDouble)
        }

        return if (grams in 0..MAX_SUPPORTED_GRAMS) grams else null
    }

    /**
     * Formats integer grams into user display string (e.g. "80", "82.5", "176.4").
     */
    fun formatDisplayValue(grams: Int?, unit: WeightUnit): String {
        if (grams == null || grams <= 0) return "—"
        val value = when (unit) {
            WeightUnit.KG -> gramsToKg(grams)
            WeightUnit.LBS -> gramsToLbs(grams)
        }

        return if (value % 1.0 == 0.0) {
            value.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", value)
        }
    }

    /**
     * Formats integer grams with unit suffix (e.g. "80 kg", "176.4 lbs").
     */
    fun formatWithUnit(grams: Int?, unit: WeightUnit): String {
        val value = formatDisplayValue(grams, unit)
        return if (value == "—") "—" else "$value ${unit.symbol}"
    }
}
