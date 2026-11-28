package com.sprint.health

import com.sprint.health.feature.steps.StepsPeriod
import com.sprint.health.feature.steps.StepsViewModel
import com.sprint.health.feature.today.TodayDataProviderImpl
import com.sprint.health.feature.today.TodayViewModel
import com.sprint.health.ui.components.SprintMetricDisplay
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class TodayBehaviorTest {
    @Test fun dateSelectionAndIndependentRecords() {
        val vm = TodayViewModel(TodayDataProviderImpl(), Locale.US)
        assertEquals(LocalDate.of(2024, 11, 13), vm.uiState.value.selectedDate)
        assertEquals(26452L, vm.uiState.value.weekSteps.values.filterNotNull().sum())
        vm.selectDate(LocalDate.of(2024, 11, 14))
        assertEquals(LocalDate.of(2024, 11, 13), vm.uiState.value.selectedDate)
        vm.selectDate(LocalDate.of(2024, 11, 11))
        assertEquals(LocalDate.of(2024, 11, 11), vm.uiState.value.selectedDate)
        // Home hero dial and measurements stay pinned to today (Nov 13)
        assertEquals(8432L, vm.uiState.value.measurements.steps)
        assertEquals("5.8", (vm.uiState.value.measurements.distance as SprintMetricDisplay.Reading).value)
        // Historical day is preserved in weekSteps and weekMeasurements
        assertEquals(8840L, vm.uiState.value.weekSteps[LocalDate.of(2024, 11, 11)])
        vm.moveWeek(-1)
        assertEquals(LocalDate.of(2024, 11, 3), vm.uiState.value.weekStart)
        vm.returnToToday()
        assertEquals(LocalDate.of(2024, 11, 13), vm.uiState.value.selectedDate)
    }

    @Test fun homeHeroDialStaysPinnedToTodayDuringHistoricalSelection() {
        val provider = TodayDataProviderImpl()
        val vm = TodayViewModel(provider, Locale.US)
        val todaySteps = vm.uiState.value.measurements.steps
        val todayGoal = vm.uiState.value.measurements.goal

        // Select Monday (historical date with 8,840 steps)
        vm.selectDate(LocalDate.of(2024, 11, 11))
        assertEquals(LocalDate.of(2024, 11, 11), vm.uiState.value.selectedDate)
        // Hero dial remains strictly pinned to today
        assertEquals(todaySteps, vm.uiState.value.measurements.steps)
        assertEquals(todayGoal, vm.uiState.value.measurements.goal)

        // Select Tuesday (historical date with 9,180 steps)
        vm.selectDate(LocalDate.of(2024, 11, 12))
        assertEquals(LocalDate.of(2024, 11, 12), vm.uiState.value.selectedDate)
        assertEquals(todaySteps, vm.uiState.value.measurements.steps)
        assertEquals(todayGoal, vm.uiState.value.measurements.goal)
    }

    @Test fun stepsViewModelManagesIndependentStateAndPeriod() {
        val provider = TodayDataProviderImpl()
        val todayVm = TodayViewModel(provider, Locale.US)
        val stepsVm = StepsViewModel(provider, Locale.US)

        assertEquals(StepsPeriod.Day, stepsVm.uiState.value.period)
        assertEquals(provider.today, stepsVm.uiState.value.selectedDate)
        assertEquals(provider.today, todayVm.uiState.value.selectedDate)

        // Select historical date in steps
        val pastDate = provider.today.minusDays(2)
        stepsVm.selectDate(pastDate)
        assertEquals(pastDate, stepsVm.uiState.value.selectedDate)
        assertEquals(8840L, stepsVm.uiState.value.measurements.steps)

        // TodayViewModel must remain strictly untouched
        assertEquals(provider.today, todayVm.uiState.value.selectedDate)

        // Switch period to Week
        stepsVm.selectPeriod(StepsPeriod.Week)
        assertEquals(StepsPeriod.Week, stepsVm.uiState.value.period)
    }

    @Test fun goalValidationAndRecordSpecificUndo() {
        val vm = TodayViewModel(TodayDataProviderImpl())
        assertFalse(vm.setGoal(0))
        assertTrue(vm.setGoal(12000))
        assertEquals(12000L, vm.uiState.value.measurements.goal)
        val first = vm.addHydration()!!
        val second = vm.addHydration()!!
        assertNotEquals(first, second)
        assertEquals(2250, vm.uiState.value.measurements.hydrationMl)
        vm.undoHydration(first)
        assertEquals(2000, vm.uiState.value.measurements.hydrationMl)
        vm.undoHydration(first)
        assertEquals(2000, vm.uiState.value.measurements.hydrationMl)
        vm.selectDate(LocalDate.of(2024, 11, 12))
        assertNull(vm.addHydration())
        vm.returnToToday()
        assertEquals(2000, vm.uiState.value.measurements.hydrationMl)
        assertEquals(12000L, vm.uiState.value.measurements.goal)
    }

    @Test fun navigationAvoidsDuplicatesAndBackPops() {
        val start = listOf(SprintRoute.Home.name)
        val health = navigateStack(start, SprintRoute.Health)
        assertEquals(listOf("Home", "Health"), health)
        assertEquals(health, navigateStack(health, SprintRoute.Health))
        val training = navigateStack(health, SprintRoute.Training)
        assertEquals(listOf("Home", "Health", "Training"), training)
        assertEquals(health, training.dropLast(1))
        assertEquals(listOf("Health", "Training", "Home"), navigateStack(training, SprintRoute.Home))
    }
}
