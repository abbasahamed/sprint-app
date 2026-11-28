package com.sprint.health.feature.health.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.repository.DEFAULT_HYDRATION_GOAL_ML
import com.sprint.health.data.repository.HydrationEntry
import com.sprint.health.data.repository.HydrationRepository
import com.sprint.health.data.repository.MAX_HYDRATION_ENTRY_ML
import com.sprint.health.data.repository.MAX_HYDRATION_GOAL_ML
import com.sprint.health.data.repository.MIN_HYDRATION_ENTRY_ML
import com.sprint.health.data.repository.MIN_HYDRATION_GOAL_ML
import com.sprint.health.feature.today.TodayDataProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class HydrationUiState(
    val selectedDate: LocalDate,
    val today: LocalDate,
    val totalIntakeMl: Int? = null,
    val goalMl: Int = DEFAULT_HYDRATION_GOAL_ML,
    val entries: List<HydrationEntry> = emptyList(),
    val isDevelopment: Boolean = false,
    val lastDeletedEntry: HydrationEntry? = null
)

class HydrationViewModel(
    private val provider: TodayDataProvider,
    private val hydrationRepository: HydrationRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HydrationUiState(
            selectedDate = provider.today,
            today = provider.today,
            totalIntakeMl = if (provider.isDevelopment) 1750 else null,
            goalMl = DEFAULT_HYDRATION_GOAL_ML,
            isDevelopment = provider.isDevelopment,
            entries = if (provider.isDevelopment) defaultDemoEntries(provider.today) else emptyList()
        )
    )
    val uiState: StateFlow<HydrationUiState> = _uiState.asStateFlow()

    private var entriesJob: Job? = null
    private var intakeJob: Job? = null
    private var goalJob: Job? = null

    init {
        observeDate(provider.today)
    }

    fun selectDate(date: LocalDate) {
        if (date > provider.today) return
        _uiState.update { it.copy(selectedDate = date) }
        observeDate(date)
    }

    private fun observeDate(date: LocalDate) {
        if (hydrationRepository == null) return
        entriesJob?.cancel()
        intakeJob?.cancel()
        goalJob?.cancel()

        entriesJob = viewModelScope.launch {
            hydrationRepository.observeEntriesForDate(date).collect { entriesList ->
                _uiState.update { it.copy(entries = entriesList.sortedByDescending { e -> e.consumedAt }) }
            }
        }
        intakeJob = viewModelScope.launch {
            hydrationRepository.observeTotalIntakeForDate(date).collect { total ->
                _uiState.update { it.copy(totalIntakeMl = total) }
            }
        }
        goalJob = viewModelScope.launch {
            hydrationRepository.observeHydrationGoal(date).collect { goal ->
                _uiState.update { it.copy(goalMl = goal) }
            }
        }
    }

    fun addIntake(amountMl: Int, consumedAt: Instant = Instant.now()): String? {
        if (amountMl < MIN_HYDRATION_ENTRY_ML || amountMl > MAX_HYDRATION_ENTRY_ML) return null
        val date = _uiState.value.selectedDate
        val id = UUID.randomUUID().toString()

        if (hydrationRepository != null) {
            viewModelScope.launch {
                hydrationRepository.addEntry(
                    amountMl = amountMl,
                    consumedAt = consumedAt,
                    zone = ZoneId.systemDefault(),
                    id = id
                )
            }
            return id
        } else if (_uiState.value.isDevelopment) {
            val entry = HydrationEntry(
                id = id,
                amountMl = amountMl,
                consumedAt = consumedAt,
                createdAt = Instant.now(),
                consumptionDate = date,
                timeZoneId = ZoneId.systemDefault().id
            )
            _uiState.update { current ->
                val newEntries = listOf(entry) + current.entries
                val newTotal = (current.totalIntakeMl ?: 0) + amountMl
                current.copy(entries = newEntries, totalIntakeMl = newTotal)
            }
            return id
        }
        return null
    }

    fun deleteIntake(id: String) {
        if (hydrationRepository != null) {
            viewModelScope.launch {
                val result = hydrationRepository.deleteEntry(id)
                result.getOrNull()?.let { deleted ->
                    _uiState.update { it.copy(lastDeletedEntry = deleted) }
                }
            }
        } else if (_uiState.value.isDevelopment) {
            _uiState.update { current ->
                val deleted = current.entries.find { it.id == id }
                val remaining = current.entries.filterNot { it.id == id }
                val newTotal = if (remaining.isEmpty()) null else remaining.sumOf { it.amountMl }
                current.copy(entries = remaining, totalIntakeMl = newTotal, lastDeletedEntry = deleted)
            }
        }
    }

    fun undoDelete(entry: HydrationEntry? = _uiState.value.lastDeletedEntry) {
        if (entry == null) return
        if (hydrationRepository != null) {
            viewModelScope.launch {
                hydrationRepository.restoreEntry(entry)
                _uiState.update { it.copy(lastDeletedEntry = null) }
            }
        } else if (_uiState.value.isDevelopment) {
            _uiState.update { current ->
                val restored = (listOf(entry) + current.entries).sortedByDescending { it.consumedAt }
                val newTotal = (current.totalIntakeMl ?: 0) + entry.amountMl
                current.copy(entries = restored, totalIntakeMl = newTotal, lastDeletedEntry = null)
            }
        }
    }

    fun undoAdd(id: String) {
        deleteIntake(id)
    }

    fun setGoal(targetMl: Int): Boolean {
        if (targetMl < MIN_HYDRATION_GOAL_ML || targetMl > MAX_HYDRATION_GOAL_ML) return false
        if (hydrationRepository != null) {
            viewModelScope.launch {
                hydrationRepository.setHydrationGoal(targetMl, _uiState.value.selectedDate)
            }
            return true
        } else if (_uiState.value.isDevelopment) {
            _uiState.update { it.copy(goalMl = targetMl) }
            return true
        }
        return false
    }

    companion object {
        fun defaultDemoEntries(today: LocalDate): List<HydrationEntry> {
            val zone = ZoneId.systemDefault()
            return listOf(
                HydrationEntry("demo-4", 500, today.atTime(16, 45).atZone(zone).toInstant(), Instant.now(), today, zone.id),
                HydrationEntry("demo-3", 500, today.atTime(14, 0).atZone(zone).toInstant(), Instant.now(), today, zone.id),
                HydrationEntry("demo-2", 500, today.atTime(11, 15).atZone(zone).toInstant(), Instant.now(), today, zone.id),
                HydrationEntry("demo-1", 250, today.atTime(8, 30).atZone(zone).toInstant(), Instant.now(), today, zone.id)
            )
        }
    }
}

