package com.sprint.health.feature.health.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.repository.BodyWeightRecord
import com.sprint.health.data.repository.BodyWeightRepository
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.repository.WeightUnitPreferenceRepository
import com.sprint.health.feature.today.TodayDataProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

data class WeightUiState(
    val latestRecord: BodyWeightRecord? = null,
    val records: List<BodyWeightRecord> = emptyList(),
    val selectedUnit: WeightUnit = WeightUnit.KG,
    val isSheetOpen: Boolean = false,
    val editingRecord: BodyWeightRecord? = null,
    val isSubmitting: Boolean = false,
    val inlineError: String? = null,
    val lastDeletedRecord: BodyWeightRecord? = null
)

class WeightViewModel(
    private val repository: BodyWeightRepository? = null,
    private val provider: TodayDataProvider? = null,
    private val preferenceRepository: WeightUnitPreferenceRepository? = null
) : ViewModel() {

    private val isDemo: Boolean = provider?.isDevelopment == true || repository == null

    private val _uiState = MutableStateFlow(
        WeightUiState(
            records = if (isDemo) initialDemoRecords() else emptyList(),
            latestRecord = if (isDemo) initialDemoRecords().firstOrNull() else null,
            selectedUnit = preferenceRepository?.weightUnit?.value ?: WeightUnit.KG
        )
    )
    val uiState: StateFlow<WeightUiState> = _uiState.asStateFlow()

    init {
        if (preferenceRepository != null) {
            viewModelScope.launch {
                preferenceRepository.weightUnit.collect { unit ->
                    _uiState.update { it.copy(selectedUnit = unit) }
                }
            }
        }

        if (!isDemo && repository != null) {
            viewModelScope.launch {
                repository.observeAllRecords().collect { allRecords ->
                    val sorted = allRecords.sortedWith(
                        compareByDescending<BodyWeightRecord> { it.measuredAt }.thenByDescending { it.createdAt }
                    )
                    _uiState.update { current ->
                        current.copy(
                            records = sorted,
                            latestRecord = sorted.firstOrNull()
                        )
                    }
                }
            }
        }
    }

    private fun initialDemoRecords(): List<BodyWeightRecord> {
        val today = provider?.today ?: LocalDate.now()
        val zone = ZoneId.systemDefault()
        return listOf(
            BodyWeightRecord(
                id = "demo-weight-1",
                weightGrams = 74500, // 74.5 kg
                measuredAt = today.atTime(8, 15).atZone(zone).toInstant(),
                measurementDate = today,
                createdAt = today.atTime(8, 15).atZone(zone).toInstant(),
                note = "Morning post-stretch weigh-in",
                zone = zone
            ),
            BodyWeightRecord(
                id = "demo-weight-2",
                weightGrams = 74800, // 74.8 kg
                measuredAt = today.minusDays(2).atTime(8, 30).atZone(zone).toInstant(),
                measurementDate = today.minusDays(2),
                createdAt = today.minusDays(2).atTime(8, 30).atZone(zone).toInstant(),
                note = "Baseline weekly weigh-in",
                zone = zone
            ),
            BodyWeightRecord(
                id = "demo-weight-3",
                weightGrams = 75200, // 75.2 kg
                measuredAt = today.minusDays(4).atTime(9, 0).atZone(zone).toInstant(),
                measurementDate = today.minusDays(4),
                createdAt = today.minusDays(4).atTime(9, 0).atZone(zone).toInstant(),
                note = "Post-rest day check",
                zone = zone
            )
        )
    }

    fun setUnit(unit: WeightUnit) {
        if (preferenceRepository != null) {
            preferenceRepository.setWeightUnit(unit)
        } else {
            _uiState.update { it.copy(selectedUnit = unit) }
        }
    }

    fun openAddSheet() {
        _uiState.update {
            it.copy(
                isSheetOpen = true,
                editingRecord = null,
                inlineError = null,
                isSubmitting = false
            )
        }
    }

    fun openEditSheet(record: BodyWeightRecord) {
        _uiState.update {
            it.copy(
                isSheetOpen = true,
                editingRecord = record,
                inlineError = null,
                isSubmitting = false
            )
        }
    }

    fun dismissSheet() {
        _uiState.update {
            it.copy(
                isSheetOpen = false,
                editingRecord = null,
                inlineError = null,
                isSubmitting = false
            )
        }
    }

    fun saveMeasurement(
        value: Double,
        unit: WeightUnit,
        date: LocalDate,
        time: LocalTime,
        note: String?,
        isWeightModified: Boolean = true
    ): Boolean {
        val editing = _uiState.value.editingRecord

        // Precision preservation: if editing an existing record and the user did NOT touch
        // the weight input (e.g. only edited note or date/time), retain the exact canonical integer grams.
        val grams = if (editing != null && !isWeightModified) {
            editing.weightGrams
        } else {
            WeightUnit.displayValueToGrams(value, unit)
        }

        if (grams < BodyWeightRecord.MIN_WEIGHT_GRAMS || grams > BodyWeightRecord.MAX_WEIGHT_GRAMS) {
            val minFormatted = WeightUnit.format(WeightUnit.gramsToDisplayValue(BodyWeightRecord.MIN_WEIGHT_GRAMS, unit), unit)
            val maxFormatted = WeightUnit.format(WeightUnit.gramsToDisplayValue(BodyWeightRecord.MAX_WEIGHT_GRAMS, unit), unit)
            _uiState.update { it.copy(inlineError = "Weight must be between $minFormatted and $maxFormatted") }
            return false
        }

        val today = provider?.today ?: LocalDate.now()
        if (date.isAfter(today)) {
            _uiState.update { it.copy(inlineError = "Measurement date cannot be in the future") }
            return false
        }

        val zone = ZoneId.systemDefault()
        val measuredInstant = LocalDateTime.of(date, time).atZone(zone).toInstant()
        val maxFuture = Instant.now().plusSeconds(300) // 5 minutes skew tolerance
        if (measuredInstant.isAfter(maxFuture)) {
            _uiState.update { it.copy(inlineError = "Measurement time cannot be in the future") }
            return false
        }

        if (isDemo || repository == null) {
            val currentList = _uiState.value.records.toMutableList()
            if (editing != null) {
                currentList.removeAll { it.id == editing.id }
                val updated = editing.copy(
                    weightGrams = grams,
                    measuredAt = measuredInstant,
                    measurementDate = date,
                    note = note?.trim()?.takeIf { it.isNotEmpty() }
                )
                currentList.add(updated)
            } else {
                val newRecord = BodyWeightRecord(
                    id = UUID.randomUUID().toString(),
                    weightGrams = grams,
                    measuredAt = measuredInstant,
                    measurementDate = date,
                    createdAt = Instant.now(),
                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                    zone = zone
                )
                currentList.add(newRecord)
            }
            val sorted = currentList.sortedWith(
                compareByDescending<BodyWeightRecord> { it.measuredAt }.thenByDescending { it.createdAt }
            )
            _uiState.update {
                it.copy(
                    records = sorted,
                    latestRecord = sorted.firstOrNull(),
                    isSheetOpen = false,
                    editingRecord = null,
                    inlineError = null
                )
            }
            return true
        }

        _uiState.update { it.copy(isSubmitting = true, inlineError = null) }
        viewModelScope.launch {
            val result = if (editing != null) {
                repository.updateRecord(
                    id = editing.id,
                    weightGrams = grams,
                    measuredAt = measuredInstant,
                    note = note,
                    zone = zone
                )
            } else {
                repository.addRecord(
                    weightGrams = grams,
                    measuredAt = measuredInstant,
                    note = note,
                    zone = zone
                )
            }
            if (result.isSuccess) {
                dismissSheet()
            } else {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        inlineError = result.exceptionOrNull()?.message ?: "Failed to save measurement"
                    )
                }
            }
        }
        return true
    }

    fun deleteRecord(record: BodyWeightRecord) {
        if (isDemo || repository == null) {
            val currentList = _uiState.value.records.toMutableList()
            currentList.removeAll { it.id == record.id }
            val sorted = currentList.sortedWith(
                compareByDescending<BodyWeightRecord> { it.measuredAt }.thenByDescending { it.createdAt }
            )
            _uiState.update {
                it.copy(
                    records = sorted,
                    latestRecord = sorted.firstOrNull(),
                    lastDeletedRecord = record
                )
            }
            return
        }

        viewModelScope.launch {
            val res = repository.deleteRecord(record.id)
            if (res.isSuccess) {
                _uiState.update { it.copy(lastDeletedRecord = res.getOrNull()) }
            }
        }
    }

    fun undoDelete() {
        val record = _uiState.value.lastDeletedRecord ?: return
        if (isDemo || repository == null) {
            val currentList = _uiState.value.records.toMutableList()
            if (currentList.none { it.id == record.id }) {
                currentList.add(record)
            }
            val sorted = currentList.sortedWith(
                compareByDescending<BodyWeightRecord> { it.measuredAt }.thenByDescending { it.createdAt }
            )
            _uiState.update {
                it.copy(
                    records = sorted,
                    latestRecord = sorted.firstOrNull(),
                    lastDeletedRecord = null
                )
            }
            return
        }

        viewModelScope.launch {
            val res = repository.restoreRecord(record)
            if (res.isSuccess) {
                _uiState.update { it.copy(lastDeletedRecord = null) }
            }
        }
    }

    companion object {
        fun parseWeightInput(input: String): Double? {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return null
            val commaCount = trimmed.count { it == ',' }
            val dotCount = trimmed.count { it == '.' }
            if (commaCount + dotCount > 1) return null // Reject ambiguous grouping or multiple separators
            if (!trimmed.all { it.isDigit() || it == '.' || it == ',' }) return null
            val standardized = trimmed.replace(',', '.')
            val value = standardized.toDoubleOrNull() ?: return null
            if (!value.isFinite() || value.isNaN() || value <= 0.0) return null
            return value
        }
    }
}
