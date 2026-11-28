package com.sprint.health.data.workout

import com.sprint.health.data.repository.WeightUnit
import org.junit.Assert.*
import org.junit.Test

class WeightUnitConverterTest {

    @Test
    fun kgToGramsExactConversion() {
        assertEquals(0, WeightUnitConverter.kgToGrams(0.0))
        assertEquals(1000, WeightUnitConverter.kgToGrams(1.0))
        assertEquals(60000, WeightUnitConverter.kgToGrams(60.0))
        assertEquals(82500, WeightUnitConverter.kgToGrams(82.5))
        assertEquals(100000, WeightUnitConverter.kgToGrams(100.0))
    }

    @Test
    fun lbsToGramsExactConversion() {
        // Standard constant: 1 lb = 453.59237 grams
        assertEquals(454, WeightUnitConverter.lbsToGrams(1.0))
        assertEquals(45359, WeightUnitConverter.lbsToGrams(100.0))
        assertEquals(61235, WeightUnitConverter.lbsToGrams(135.0)) // 135 lbs = 61.235 kg
        assertEquals(102058, WeightUnitConverter.lbsToGrams(225.0)) // 225 lbs = 102.058 kg
    }

    @Test
    fun gramsToKgAndLbsConversion() {
        assertEquals(80.0, WeightUnitConverter.gramsToKg(80000), 0.0001)
        assertEquals(82.5, WeightUnitConverter.gramsToKg(82500), 0.0001)

        val lbs = WeightUnitConverter.gramsToLbs(100000) // 100 kg in lbs
        assertEquals(220.462, lbs, 0.01)
    }

    @Test
    fun parseInputToGramsHandlesDotAndComma() {
        assertEquals(80000, WeightUnitConverter.parseInputToGrams("80", WeightUnit.KG))
        assertEquals(82500, WeightUnitConverter.parseInputToGrams("82.5", WeightUnit.KG))
        assertEquals(82500, WeightUnitConverter.parseInputToGrams("82,5", WeightUnit.KG))
        assertEquals(82500, WeightUnitConverter.parseInputToGrams("  82.5  ", WeightUnit.KG))

        assertEquals(61235, WeightUnitConverter.parseInputToGrams("135", WeightUnit.LBS))
        assertEquals(61462, WeightUnitConverter.parseInputToGrams("135.5", WeightUnit.LBS))
        assertEquals(61462, WeightUnitConverter.parseInputToGrams("135,5", WeightUnit.LBS))
    }

    @Test
    fun parseInputToGramsRejectsInvalidValues() {
        assertNull(WeightUnitConverter.parseInputToGrams("", WeightUnit.KG))
        assertNull(WeightUnitConverter.parseInputToGrams("   ", WeightUnit.KG))
        assertNull(WeightUnitConverter.parseInputToGrams("abc", WeightUnit.KG))
        assertNull(WeightUnitConverter.parseInputToGrams("-50", WeightUnit.KG))
        assertNull(WeightUnitConverter.parseInputToGrams("1000001", WeightUnit.KG)) // Exceeds MAX_SUPPORTED_GRAMS
    }

    @Test
    fun formatDisplayValueRules() {
        assertEquals("—", WeightUnitConverter.formatDisplayValue(null, WeightUnit.KG))
        assertEquals("—", WeightUnitConverter.formatDisplayValue(0, WeightUnit.KG))
        assertEquals("80", WeightUnitConverter.formatDisplayValue(80000, WeightUnit.KG))
        assertEquals("82.5", WeightUnitConverter.formatDisplayValue(82500, WeightUnit.KG))
    }

    @Test
    fun formatWithUnitIncludesCorrectSuffix() {
        assertEquals("—", WeightUnitConverter.formatWithUnit(null, WeightUnit.KG))
        assertEquals("80 kg", WeightUnitConverter.formatWithUnit(80000, WeightUnit.KG))
        assertEquals("176.4 lbs", WeightUnitConverter.formatWithUnit(80000, WeightUnit.LBS))
    }
}
