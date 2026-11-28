package com.sprint.health.feature.trends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.health.ActivityDates
import com.sprint.health.data.repository.BodyWeightRecord
import com.sprint.health.data.repository.BodyWeightRepository
import com.sprint.health.data.repository.DEFAULT_STEP_GOAL
import com.sprint.health.data.repository.HydrationRepository
import com.sprint.health.data.repository.StepGoalRepository
import com.sprint.health.feature.today.ConnectedTodayDataProvider
import com.sprint.health.feature.today.TodayDataProvider
import com.sprint.health.ui.components.SprintMetricDisplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.repository.WeightUnitPreferenceRepository
import com.sprint.health.data.workout.WorkoutPeriodMetrics
import com.sprint.health.data.workout.WorkoutRepository
import java.util.Locale

class TrendsViewModel(
    private val provider: TodayDataProvider,
    private val stepGoalRepository: StepGoalRepository? = null,
    private val hydrationRepository: HydrationRepository? = null,
    private val bodyWeightRepository: BodyWeightRepository? = null,
    private val weightUnitPreferenceRepository: WeightUnitPreferenceRepository? = null,
    private val workoutRepository: WorkoutRepository? = null,
    private val locale: Locale = Locale.getDefault()
) : ViewModel() {

    private fun weekStart(date: LocalDate) = ActivityDates.weekStart(date, locale)

    private fun periodStart(period: TrendsPeriod, today: LocalDate): LocalDate {
        return when (period) {
            TrendsPeriod.Week -> weekStart(today)
            TrendsPeriod.Month -> today.minusDays(29)
            TrendsPeriod.Year -> today.minusDays(364)
        }
    }

    private var currentGoalsMap: Map<LocalDate, Long> = emptyMap()
    private var currentWeeklyHydrationMl: Int? = null
    private var currentWeightSummary: TrendsWeightSummary = TrendsWeightSummary()
    private var currentWeightUnit: WeightUnit = weightUnitPreferenceRepository?.weightUnit?.value ?: WeightUnit.KG
    private var currentWorkoutMetrics: WorkoutPeriodMetrics? = null

    private fun buildState(period: TrendsPeriod, selected: LocalDate?): TrendsUiState {
        val today = provider.today
        val start = weekStart(today)
        val supported = period == TrendsPeriod.Week
        val weekDates = if (supported) ActivityDates.week(start) else emptyList()
        val records = if (supported) weekDates.associateWith(provider::steps) else emptyMap()

        val goalsMap = if (stepGoalRepository != null && currentGoalsMap.isNotEmpty()) {
            currentGoalsMap
        } else {
            weekDates.associateWith { DEFAULT_STEP_GOAL }
        }

        val eligibleGoals = if (provider.isDevelopment) records
        else TrendsCalculations.goalEligibleDaysWithGoals(records, today, goalsMap)
        val (achieved, goalDays) = TrendsCalculations.goalsAchievedWithGoals(eligibleGoals, goalsMap)
        val best = TrendsCalculations.bestDay(records)

        val hydrationVolume = if (provider.isDevelopment) 5250 else currentWeeklyHydrationMl

        val weightSummary = if (provider.isDevelopment) {
            TrendsWeightSummary(
                points = listOf(
                    TrendsWeightPoint(start, 75.2, 1000L),
                    TrendsWeightPoint(start.plusDays(2), 74.8, 2000L),
                    TrendsWeightPoint(start.plusDays(4), 74.5, 3000L)
                ),
                latestWeightKg = 74.5,
                earliestWeightKg = 75.2,
                deltaKg = -0.7
            )
        } else {
            currentWeightSummary
        }

        val (avgSleepMinutes, sleepSessions) = if (supported) weeklySleep(start, today) else (null to 0)

        return TrendsUiState(
            selectedPeriod = period,
            weekStart = start,
            today = today,
            selectedDate = selected?.coerceIn(start, today) ?: today,
            selectedWeightUnit = currentWeightUnit,
            stepRecords = records,
            goals = goalsMap,
            metrics = TrendsMetrics(
                totalSteps = TrendsCalculations.totalSteps(records),
                recordedDays = TrendsCalculations.recordedDaysCount(records),
                averageSteps = TrendsCalculations.averageStepsPerRecordedDay(records),
                bestDayDate = best?.first,
                bestDaySteps = best?.second,
                activeDays = TrendsCalculations.activeDays(records),
                goalsAchieved = achieved,
                totalGoalDays = goalDays,
                totalDistanceKm = if (supported) weeklyDistance(start, today) else null,
                totalEnergyKcal = if (supported) weeklyEnergy(start, today) else null,
                totalExerciseDurationSeconds = if (supported) weeklyExerciseDurationSeconds(start, today) else null,
                averageSleepDurationMinutes = avgSleepMinutes,
                totalSleepSessions = sleepSessions,
                weeklyHydrationMl = hydrationVolume,
                weightSummary = weightSummary,
                totalWorkouts = currentWorkoutMetrics?.totalWorkouts ?: 0,
                totalWorkoutDurationSeconds = currentWorkoutMetrics?.totalDurationSeconds ?: 0L,
                totalWorkoutVolumeKg = currentWorkoutMetrics?.totalVolumeKg ?: 0.0,
                workoutDaysCount = currentWorkoutMetrics?.workoutDaysCount ?: 0
            ),
            isPeriodSupported = supported
        )
    }

    private fun weeklyDistance(start: LocalDate, today: LocalDate): Double? =
        ActivityDates.week(start).filter { it <= today }.mapNotNull {
            (provider.measurements(it).distance as? SprintMetricDisplay.Reading)?.value?.toDoubleOrNull()
        }.takeIf { it.isNotEmpty() }?.sum()

    private fun weeklyEnergy(start: LocalDate, today: LocalDate): Int? =
        ActivityDates.week(start).filter { it <= today }.mapNotNull {
            (provider.measurements(it).energy as? SprintMetricDisplay.Reading)?.value?.toIntOrNull()
        }.takeIf { it.isNotEmpty() }?.sum()

    private fun weeklyExerciseDurationSeconds(start: LocalDate, today: LocalDate): Long? =
        ActivityDates.week(start).filter { it <= today }.mapNotNull {
            (provider.measurements(it).activeTime as? SprintMetricDisplay.Reading)?.value?.toLongOrNull()?.times(60L)
        }.takeIf { it.isNotEmpty() }?.sum()

    private fun weeklySleep(start: LocalDate, today: LocalDate): Pair<Int?, Int> {
        val sleepMinutes = ActivityDates.week(start).filter { it <= today }.mapNotNull {
            val reading = (provider.measurements(it).sleep as? SprintMetricDisplay.Reading)?.value
            com.sprint.health.feature.health.details.parseSleepMinutes(reading)
        }
        val avg = if (sleepMinutes.isNotEmpty()) {
            (sleepMinutes.sum().toDouble() / sleepMinutes.size).toInt()
        } else null
        return avg to sleepMinutes.size
    }

    private val _uiState = MutableStateFlow(buildState(TrendsPeriod.Week, null))
    val uiState: StateFlow<TrendsUiState> = _uiState.asStateFlow()

    init {
        val today = provider.today
        val start = weekStart(today)
        val weekDates = ActivityDates.week(start)

        if (stepGoalRepository != null) {
            viewModelScope.launch {
                stepGoalRepository.observeGoalMap(weekDates).collect { map ->
                    currentGoalsMap = map
                    _uiState.update { state ->
                        buildState(state.selectedPeriod, state.selectedDate.takeUnless { it == state.today })
                    }
                }
            }
        }

        if (hydrationRepository != null) {
            viewModelScope.launch {
                hydrationRepository.observeWeeklyIntake(weekDates).collect { weeklyIntake ->
                    val total = weeklyIntake.values.sum()
                    currentWeeklyHydrationMl = if (total > 0) total else null
                    _uiState.update { state ->
                        buildState(state.selectedPeriod, state.selectedDate.takeUnless { it == state.today })
                    }
                }
            }
        }

        if (bodyWeightRepository != null && !provider.isDevelopment) {
            viewModelScope.launch {
                bodyWeightRepository.observeRecordsBetween(start, today).collect { records ->
                    currentWeightSummary = TrendsCalculations.calculateWeightSummary(records)
                    _uiState.update { state ->
                        buildState(state.selectedPeriod, state.selectedDate.takeUnless { it == state.today })
                    }
                }
            }
        }

        if (provider is ConnectedTodayDataProvider) {
            viewModelScope.launch {
                provider.repository.history.collect {
                    _uiState.update { state ->
                        buildState(state.selectedPeriod, state.selectedDate.takeUnless { it == state.today })
                    }
                }
            }
            if (provider.measurementsRepository != null) {
                viewModelScope.launch {
                    provider.measurementsRepository.history.collect {
                        _uiState.update { state ->
                            buildState(state.selectedPeriod, state.selectedDate.takeUnless { it == state.today })
                        }
                    }
                }
            }
        }

        if (workoutRepository != null) {
            viewModelScope.launch {
                workoutRepository.getCompletedWorkouts().collect {
                    val p = _uiState.value.selectedPeriod
                    val t = provider.today
                    val s = periodStart(p, t)
                    val metrics = workoutRepository.getWorkoutMetricsForPeriod(s, t)
                    currentWorkoutMetrics = metrics
                    _uiState.update { state ->
                        buildState(state.selectedPeriod, state.selectedDate.takeUnless { it == state.today })
                    }
                }
            }
        }
    }

    fun selectPeriod(period: TrendsPeriod) {
        if (workoutRepository != null) {
            viewModelScope.launch {
                val t = provider.today
                val s = periodStart(period, t)
                currentWorkoutMetrics = workoutRepository.getWorkoutMetricsForPeriod(s, t)
                _uiState.value = buildState(period, null)
            }
        } else {
            _uiState.value = buildState(period, null)
        }
    }

    fun selectDate(date: LocalDate) {
        _uiState.update { if (date in it.weekStart..it.today) it.copy(selectedDate = date) else it }
    }
}
