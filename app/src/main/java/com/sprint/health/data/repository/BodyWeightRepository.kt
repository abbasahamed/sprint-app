package com.sprint.health.data.repository

import kotlinx.coroutines.flow.Flow
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

enum class WeightUnit(val symbol: String, val label: String) {
    KG("kg", "Kilograms"),
    LBS("lbs", "Pounds");

    companion object {
        const val GRAMS_TO_LBS = 0.00220462262185
        const val LBS_TO_GRAMS = 453.59237

        fun gramsToDisplayValue(grams: Int, unit: WeightUnit): Double {
            return when (unit) {
                KG -> grams / 1000.0
                LBS -> grams * GRAMS_TO_LBS
            }
        }

        fun displayValueToGrams(value: Double, unit: WeightUnit): Int {
            return when (unit) {
                KG -> (value * 1000.0).roundToInt()
                LBS -> (value * LBS_TO_GRAMS).roundToInt()
            }
        }

        fun format(value: Double, unit: WeightUnit, locale: Locale = Locale.getDefault()): String {
            val nf = NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
            }
            return "${nf.format(value)} ${unit.symbol}"
        }
    }
}

/**
 * Domain model for an individual authenticated body weight measurement.
 */
data class BodyWeightRecord(
    val id: String,
    val weightGrams: Int,
    val measuredAt: Instant,
    val measurementDate: LocalDate,
    val createdAt: Instant,
    val note: String? = null,
    val zone: ZoneId = ZoneId.systemDefault()
) {
    val weightKg: Double get() = weightGrams / 1000.0
    val weightLbs: Double get() = weightGrams * WeightUnit.GRAMS_TO_LBS

    fun displayValue(unit: WeightUnit): Double = WeightUnit.gramsToDisplayValue(weightGrams, unit)

    fun formatted(unit: WeightUnit = WeightUnit.KG, locale: Locale = Locale.getDefault()): String =
        WeightUnit.format(displayValue(unit), unit, locale)

    companion object {
        const val MIN_WEIGHT_GRAMS = 20_000   // 20.0 kg (~44.1 lbs)
        const val MAX_WEIGHT_GRAMS = 350_000  // 350.0 kg (~771.6 lbs)
        const val MAX_NOTE_LENGTH = 500
    }
}

interface BodyWeightRepository {
    fun observeLatestRecord(): Flow<BodyWeightRecord?>
    suspend fun getLatestRecord(): BodyWeightRecord?

    fun observeAllRecords(): Flow<List<BodyWeightRecord>>
    suspend fun getAllRecords(): List<BodyWeightRecord>

    fun observeRecordsBetween(startDate: LocalDate, endDate: LocalDate): Flow<List<BodyWeightRecord>>
    suspend fun getRecordsBetween(startDate: LocalDate, endDate: LocalDate): List<BodyWeightRecord>

    fun observeRecordsForDate(date: LocalDate): Flow<List<BodyWeightRecord>>
    suspend fun getRecordsForDate(date: LocalDate): List<BodyWeightRecord>

    suspend fun addRecord(
        weightGrams: Int,
        measuredAt: Instant = Instant.now(),
        note: String? = null,
        zone: ZoneId = ZoneId.systemDefault(),
        id: String = UUID.randomUUID().toString()
    ): Result<String>

    suspend fun updateRecord(
        id: String,
        weightGrams: Int,
        measuredAt: Instant,
        note: String? = null,
        zone: ZoneId = ZoneId.systemDefault()
    ): Result<Unit>

    suspend fun deleteRecord(id: String): Result<BodyWeightRecord>

    suspend fun restoreRecord(record: BodyWeightRecord): Result<Unit>
}

