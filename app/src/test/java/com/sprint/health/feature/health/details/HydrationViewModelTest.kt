package com.sprint.health.feature.health.details

import com.sprint.health.data.repository.HydrationEntry
import com.sprint.health.data.repository.HydrationRepository
import com.sprint.health.feature.today.TodayDataProvider
import com.sprint.health.feature.today.TodayMeasurements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HydrationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeTodayDataProvider : TodayDataProvider {
        override val today: LocalDate = LocalDate.of(2024, 11, 13)
        override val isDevelopment: Boolean = false
        override fun measurements(date: LocalDate): TodayMeasurements = TodayMeasurements()
        override fun steps(date: LocalDate): Long? = 8000L
    }

    private class FakeHydrationRepo : HydrationRepository {
        val entries = mutableListOf<HydrationEntry>()
        val goalFlow = MutableStateFlow(2500)

        override fun observeTodayIntake(today: LocalDate): Flow<Int?> =
            flowOf(entries.filter { it.consumptionDate == today }.sumOf { it.amountMl }.takeIf { entries.any { e -> e.consumptionDate == today } })

        override fun observeTotalIntakeForDate(date: LocalDate): Flow<Int?> =
            flowOf(entries.filter { it.consumptionDate == date }.sumOf { it.amountMl }.takeIf { entries.any { e -> e.consumptionDate == date } })

        override fun observeEntriesForDate(date: LocalDate): Flow<List<HydrationEntry>> =
            flowOf(entries.filter { it.consumptionDate == date })

        override fun observeWeeklyIntake(weekDates: List<LocalDate>): Flow<Map<LocalDate, Int>> =
            flowOf(weekDates.associateWith { date -> entries.filter { it.consumptionDate == date }.sumOf { it.amountMl } })

        override fun observeHydrationGoal(today: LocalDate): Flow<Int> =
            goalFlow.asStateFlow()

        override suspend fun getEntriesForDate(date: LocalDate): List<HydrationEntry> =
            entries.filter { it.consumptionDate == date }

        override suspend fun addEntry(
            amountMl: Int,
            consumedAt: Instant,
            zone: ZoneId,
            id: String
        ): Result<String> {
            val entry = HydrationEntry(
                id = id,
                amountMl = amountMl,
                consumedAt = consumedAt,
                createdAt = Instant.now(),
                consumptionDate = consumedAt.atZone(zone).toLocalDate(),
                timeZoneId = zone.id
            )
            entries.add(entry)
            return Result.success(id)
        }

        override suspend fun deleteEntry(id: String): Result<HydrationEntry?> {
            val existing = entries.find { it.id == id }
            entries.removeAll { it.id == id }
            return Result.success(existing)
        }

        override suspend fun restoreEntry(entry: HydrationEntry): Result<Unit> {
            entries.add(entry)
            return Result.success(Unit)
        }

        override suspend fun setHydrationGoal(
            targetMl: Int,
            effectiveDate: LocalDate,
            zone: ZoneId
        ): Result<Unit> {
            goalFlow.value = targetMl
            return Result.success(Unit)
        }
    }

    @Test
    fun testDateSelectionAndBoundaries() {
        val provider = FakeTodayDataProvider()
        val repo = FakeHydrationRepo()
        val vm = HydrationViewModel(provider, repo)

        assertEquals(provider.today, vm.uiState.value.selectedDate)

        // Cannot select future date
        vm.selectDate(provider.today.plusDays(1))
        assertEquals(provider.today, vm.uiState.value.selectedDate)

        // Can select past date
        val past = provider.today.minusDays(2)
        vm.selectDate(past)
        assertEquals(past, vm.uiState.value.selectedDate)
    }

    @Test
    fun testIntakeValidation() {
        val provider = FakeTodayDataProvider()
        val repo = FakeHydrationRepo()
        val vm = HydrationViewModel(provider, repo)

        assertNull(vm.addIntake(0))
        assertNull(vm.addIntake(-100))
        assertNull(vm.addIntake(5001))
        assertNotNull(vm.addIntake(250))
    }

    @Test
    fun testGoalSettingValidation() {
        val provider = FakeTodayDataProvider()
        val repo = FakeHydrationRepo()
        val vm = HydrationViewModel(provider, repo)

        assertFalse(vm.setGoal(50))
        assertFalse(vm.setGoal(10001))
        assertTrue(vm.setGoal(3000))
    }
}
