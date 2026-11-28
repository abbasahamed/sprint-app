package com.sprint.health.feature.steps

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.health.ActivityDates
import com.sprint.health.data.repository.StepGoalRepository
import com.sprint.health.feature.today.ConnectedTodayDataProvider
import com.sprint.health.feature.today.TodayDataProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

class StepsViewModel(
    private val provider: TodayDataProvider,
    private val locale: Locale = Locale.getDefault(),
    private val stepGoalRepository: StepGoalRepository? = null
) : ViewModel() {

    private fun calculateWeekStart(date: LocalDate) = ActivityDates.weekStart(date, locale)

    private fun createState(date: LocalDate, weekStart: LocalDate, period: StepsPeriod, goal: Long? = null): StepsUiState {
        val baseMeasurements = provider.measurements(date)
        val measurements = if (goal != null) baseMeasurements.copy(goal = goal) else baseMeasurements
        val weekSteps = (0L..6L).associate { offset ->
            val day = weekStart.plusDays(offset)
            day to provider.steps(day)
        }
        return StepsUiState(
            today = provider.today,
            selectedDate = date,
            weekStart = weekStart,
            period = period,
            measurements = measurements,
            weekSteps = weekSteps
        )
    }

    private val _uiState = MutableStateFlow(
        createState(
            date = provider.today,
            weekStart = calculateWeekStart(provider.today),
            period = StepsPeriod.Day
        )
    )
    val uiState: StateFlow<StepsUiState> = _uiState.asStateFlow()

    private var visible = false
    private var goalJob: Job? = null

    init {
        observeGoalForDate(provider.today)
        if (provider is ConnectedTodayDataProvider) viewModelScope.launch {
            provider.repository.history.collect { history ->
                val current = _uiState.value
                val date = if (current.selectedDate == current.today) history.today
                    else minOf(current.selectedDate, history.today)
                val start = if (current.weekStart == calculateWeekStart(current.today))
                    calculateWeekStart(history.today) else minOf(current.weekStart, calculateWeekStart(history.today))
                _uiState.value = createState(date, start, current.period, current.measurements.goal)
                observeGoalForDate(date)
            }
        }
    }

    private fun observeGoalForDate(date: LocalDate) {
        if (stepGoalRepository == null) return
        goalJob?.cancel()
        goalJob = viewModelScope.launch {
            stepGoalRepository.observeGoalForDate(date).collect { targetSteps ->
                _uiState.update { current ->
                    if (current.selectedDate == date) {
                        current.copy(measurements = current.measurements.copy(goal = targetSteps))
                    } else current
                }
            }
        }
    }

    fun setVisible(value: Boolean) {
        visible = value
        requestHistory()
    }

    private fun requestHistory() {
        val repository = (provider as? ConnectedTodayDataProvider)?.repository ?: return
        val current = _uiState.value
        repository.selectHistory(
            current.selectedDate.takeIf { visible && current.period == StepsPeriod.Day && it != current.today },
            current.weekStart.takeIf { visible && it != calculateWeekStart(current.today) }
        )
    }

    fun selectPeriod(period: StepsPeriod) {
        _uiState.update { it.copy(period = period) }
        requestHistory()
    }

    fun selectDate(date: LocalDate) {
        if (date > provider.today) return
        _uiState.update { current ->
            createState(date = date, weekStart = calculateWeekStart(date), period = current.period)
        }
        observeGoalForDate(date)
        requestHistory()
    }

    fun moveWeek(delta: Long) {
        val currentStart = _uiState.value.weekStart
        val newStart = currentStart.plusWeeks(delta)
        if (newStart > provider.today) return
        val targetDate = minOf(_uiState.value.selectedDate.plusWeeks(delta), provider.today)
        _uiState.update { current ->
            createState(
                date = targetDate,
                weekStart = newStart,
                period = current.period
            )
        }
        observeGoalForDate(targetDate)
        requestHistory()
    }

    fun returnToToday() {
        selectDate(provider.today)
    }
}
