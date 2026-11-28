package com.sprint.health.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.health.ActivityDates
import com.sprint.health.data.repository.BodyWeightRecord
import com.sprint.health.data.repository.BodyWeightRepository
import com.sprint.health.data.repository.DEFAULT_HYDRATION_GOAL_ML
import com.sprint.health.data.repository.DEFAULT_STEP_GOAL
import com.sprint.health.data.repository.HydrationRepository
import com.sprint.health.data.repository.MAX_HYDRATION_ENTRY_ML
import com.sprint.health.data.repository.MAX_STEP_GOAL
import com.sprint.health.data.repository.MIN_HYDRATION_ENTRY_ML
import com.sprint.health.data.repository.MIN_STEP_GOAL
import com.sprint.health.data.repository.StepGoalRepository
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.repository.WeightUnitPreferenceRepository
import com.sprint.health.ui.components.SprintMetricDisplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

class TodayViewModel(
    private val provider: TodayDataProvider,
    private val locale: Locale = Locale.getDefault(),
    private val stepGoalRepository: StepGoalRepository? = null,
    private val hydrationRepository: HydrationRepository? = null,
    private val bodyWeightRepository: BodyWeightRepository? = null,
    private val weightUnitPreferenceRepository: WeightUnitPreferenceRepository? = null
) : ViewModel() {
    private fun weekStart(date: LocalDate) = ActivityDates.weekStart(date, locale)
    private val hydrationEntries = mutableMapOf<String, Pair<LocalDate, Int>>()
    private var sessionGoal: Long? = null

    private var currentStepGoal: Long = sessionGoal ?: (provider.measurements(provider.today).goal ?: DEFAULT_STEP_GOAL)
    private var currentHydrationMl: Int? = null
    private var currentHydrationGoalMl: Int = DEFAULT_HYDRATION_GOAL_ML
    private var currentWeightKg: Double? = null
    private var currentWeightUnit: WeightUnit = weightUnitPreferenceRepository?.weightUnit?.value ?: WeightUnit.KG
    private var currentWeightState: SprintMetricDisplay = SprintMetricDisplay.Unavailable.Missing
    private var latestWeightRecord: BodyWeightRecord? = null

    private fun updateWeightDisplay() {
        val record = latestWeightRecord
        val unit = currentWeightUnit
        currentWeightKg = record?.weightKg
        currentWeightState = if (record != null) {
            val nf = NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
            }
            SprintMetricDisplay.Reading(nf.format(record.displayValue(unit)))
        } else {
            SprintMetricDisplay.Unavailable.Missing
        }
        mutable.update { current ->
            current.copy(
                measurements = current.measurements.copy(
                    weightKg = currentWeightKg,
                    weightUnit = unit,
                    weightState = currentWeightState
                )
            )
        }
    }

    private fun state(date: LocalDate, start: LocalDate): TodayUiState {
        val todayReading = provider.measurements(provider.today)
        val effectiveGoal = if (stepGoalRepository != null && !provider.isDevelopment) currentStepGoal else (sessionGoal ?: todayReading.goal)
        val effectiveHydration = if (hydrationRepository != null && !provider.isDevelopment) currentHydrationMl else {
            val logged = hydrationEntries.values.filter { it.first == provider.today }.sumOf { it.second }
            if (logged > 0) (todayReading.hydrationMl ?: 0) + logged else todayReading.hydrationMl
        }
        val effectiveHydrationGoal = if (hydrationRepository != null && !provider.isDevelopment) currentHydrationGoalMl else todayReading.hydrationGoalMl
        val effectiveWeightKg = if (bodyWeightRepository != null && !provider.isDevelopment) currentWeightKg else todayReading.weightKg
        val effectiveWeightUnit = if (weightUnitPreferenceRepository != null && !provider.isDevelopment) currentWeightUnit else todayReading.weightUnit
        val effectiveWeightState = if (bodyWeightRepository != null && !provider.isDevelopment) currentWeightState else todayReading.weightState

        val todayMeasurements = todayReading.copy(
            goal = effectiveGoal,
            hydrationMl = effectiveHydration,
            hydrationGoalMl = effectiveHydrationGoal,
            weightKg = effectiveWeightKg,
            weightUnit = effectiveWeightUnit,
            weightState = effectiveWeightState
        )

        return TodayUiState(
            today = provider.today,
            selectedDate = date,
            weekStart = start,
            measurements = todayMeasurements,
            weekSteps = (0L..6L).associate { offset -> start.plusDays(offset).let { it to provider.steps(it) } },
            weekMeasurements = (0L..6L).associate { offset -> start.plusDays(offset).let { it to provider.measurements(it) } }
        )
    }

    private val mutable = MutableStateFlow(state(provider.today, weekStart(provider.today)))
    val uiState: StateFlow<TodayUiState> = mutable

    init {
        if (stepGoalRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                stepGoalRepository.observeCurrentGoal(provider.today).collect { goal ->
                    currentStepGoal = goal
                    mutable.update { current ->
                        if (current.selectedDate == provider.today) {
                            current.copy(measurements = current.measurements.copy(goal = goal))
                        } else current
                    }
                }
            }
        }
        if (hydrationRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                hydrationRepository.observeTodayIntake(provider.today).collect { intake ->
                    currentHydrationMl = intake
                    mutable.update { current ->
                        if (current.selectedDate == provider.today) {
                            current.copy(measurements = current.measurements.copy(hydrationMl = intake))
                        } else current
                    }
                }
            }
            viewModelScope.launch {
                hydrationRepository.observeHydrationGoal(provider.today).collect { goal ->
                    currentHydrationGoalMl = goal
                    mutable.update { current ->
                        if (current.selectedDate == provider.today) {
                            current.copy(measurements = current.measurements.copy(hydrationGoalMl = goal))
                        } else current
                    }
                }
            }
        }
        if (weightUnitPreferenceRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                weightUnitPreferenceRepository.weightUnit.collect { unit ->
                    currentWeightUnit = unit
                    updateWeightDisplay()
                }
            }
        }
        if (bodyWeightRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                bodyWeightRepository.observeLatestRecord().collect { record ->
                    latestWeightRecord = record
                    updateWeightDisplay()
                }
            }
        }
        if (provider is ConnectedTodayDataProvider) {
            viewModelScope.launch {
                provider.repository.history.collect { history ->
                    mutable.value = state(history.today, weekStart(history.today))
                }
            }
            if (provider.measurementsRepository != null) {
                viewModelScope.launch {
                    provider.measurementsRepository.history.collect {
                        mutable.value = state(provider.today, weekStart(provider.today))
                    }
                }
            }
        }
    }

    fun selectDate(date: LocalDate) {
        if (provider is ConnectedTodayDataProvider || date > provider.today) return
        mutable.value = state(date, weekStart(date))
    }

    fun moveWeek(delta: Long) {
        if (provider is ConnectedTodayDataProvider) return
        val start = mutable.value.weekStart.plusWeeks(delta)
        if (start > provider.today) return
        mutable.update { state(it.selectedDate, start) }
    }

    fun returnToToday() = selectDate(provider.today)

    fun setGoal(value: Long): Boolean {
        if (value < MIN_STEP_GOAL || value > MAX_STEP_GOAL) return false
        if (stepGoalRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                stepGoalRepository.setGoal(value, provider.today)
            }
            return true
        }
        if (provider.isDevelopment) {
            sessionGoal = value
            mutable.update { it.copy(measurements = it.measurements.copy(goal = value)) }
            return true
        }
        return false
    }

    fun addHydration(amountMl: Int = 250): String? {
        if (amountMl < MIN_HYDRATION_ENTRY_ML || amountMl > MAX_HYDRATION_ENTRY_ML) return null
        if (mutable.value.selectedDate != provider.today) return null
        if (hydrationRepository != null && !provider.isDevelopment) {
            val id = UUID.randomUUID().toString()
            viewModelScope.launch {
                hydrationRepository.addEntry(
                    amountMl = amountMl,
                    id = id
                )
            }
            mutable.update { it.copy(lastHydrationEntry = id) }
            return id
        }
        if (provider.isDevelopment) {
            val id = UUID.randomUUID().toString()
            hydrationEntries[id] = provider.today to amountMl
            mutable.update {
                it.copy(
                    measurements = it.measurements.copy(
                        hydrationMl = (it.measurements.hydrationMl ?: 0) + amountMl
                    ),
                    lastHydrationEntry = id
                )
            }
            return id
        }
        return null
    }

    fun undoHydration(id: String) {
        if (hydrationRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                hydrationRepository.deleteEntry(id)
            }
            mutable.update { it.copy(lastHydrationEntry = null) }
        } else {
            val entry = hydrationEntries.remove(id) ?: return
            if (entry.first != mutable.value.selectedDate) return
            mutable.update {
                it.copy(
                    measurements = it.measurements.copy(
                        hydrationMl = it.measurements.hydrationMl?.minus(entry.second)
                    ),
                    lastHydrationEntry = null
                )
            }
        }
    }
}
