package com.sprint.health.feature.health.details

import com.sprint.health.data.repository.BodyWeightRecord
import com.sprint.health.data.repository.BodyWeightRepository
import com.sprint.health.data.repository.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class WeightViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeRepo : BodyWeightRepository {
        val recordsFlow = MutableStateFlow<List<BodyWeightRecord>>(emptyList())

        override fun observeLatestRecord() = MutableStateFlow(recordsFlow.value.firstOrNull())
        override suspend fun getLatestRecord() = recordsFlow.value.firstOrNull()

        override fun observeAllRecords() = recordsFlow
        override suspend fun getAllRecords() = recordsFlow.value

        override fun observeRecordsBetween(startDate: LocalDate, endDate: LocalDate) =
            MutableStateFlow(recordsFlow.value.filter { it.measurementDate in startDate..endDate })

        override suspend fun getRecordsBetween(startDate: LocalDate, endDate: LocalDate) =
            recordsFlow.value.filter { it.measurementDate in startDate..endDate }

        override fun observeRecordsForDate(date: LocalDate) =
            MutableStateFlow(recordsFlow.value.filter { it.measurementDate == date })

        override suspend fun getRecordsForDate(date: LocalDate) =
            recordsFlow.value.filter { it.measurementDate == date }

        override suspend fun addRecord(
            weightGrams: Int,
            measuredAt: Instant,
            note: String?,
            zone: ZoneId,
            id: String
        ): Result<String> {
            val record = BodyWeightRecord(
                id = id,
                weightGrams = weightGrams,
                measuredAt = measuredAt,
                measurementDate = measuredAt.atZone(zone).toLocalDate(),
                createdAt = Instant.now(),
                note = note,
                zone = zone
            )
            recordsFlow.value = (listOf(record) + recordsFlow.value).sortedByDescending { it.measuredAt }
            return Result.success(id)
        }

        override suspend fun updateRecord(
            id: String,
            weightGrams: Int,
            measuredAt: Instant,
            note: String?,
            zone: ZoneId
        ): Result<Unit> {
            val existing = recordsFlow.value.find { it.id == id } ?: return Result.failure(NoSuchElementException())
            val updated = existing.copy(
                weightGrams = weightGrams,
                measuredAt = measuredAt,
                measurementDate = measuredAt.atZone(zone).toLocalDate(),
                note = note
            )
            recordsFlow.value = (recordsFlow.value.filterNot { it.id == id } + updated).sortedByDescending { it.measuredAt }
            return Result.success(Unit)
        }

        override suspend fun deleteRecord(id: String): Result<BodyWeightRecord> {
            val existing = recordsFlow.value.find { it.id == id } ?: return Result.failure(NoSuchElementException())
            recordsFlow.value = recordsFlow.value.filterNot { it.id == id }
            return Result.success(existing)
        }

        override suspend fun restoreRecord(record: BodyWeightRecord): Result<Unit> {
            recordsFlow.value = (listOf(record) + recordsFlow.value).sortedByDescending { it.measuredAt }
            return Result.success(Unit)
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testUnitToggle() {
        val vm = WeightViewModel()
        assertEquals(WeightUnit.KG, vm.uiState.value.selectedUnit)

        vm.setUnit(WeightUnit.LBS)
        assertEquals(WeightUnit.LBS, vm.uiState.value.selectedUnit)

        vm.setUnit(WeightUnit.KG)
        assertEquals(WeightUnit.KG, vm.uiState.value.selectedUnit)
    }

    @Test
    fun testAddEditDeleteFlow() = runTest(testDispatcher) {
        val repo = FakeRepo()
        val vm = WeightViewModel(repository = repo)
        testDispatcher.scheduler.advanceUntilIdle()

        // 1. Add measurement (74.5 kg)
        val today = LocalDate.now().minusDays(1)
        val time = LocalTime.of(8, 30)
        val success = vm.saveMeasurement(74.5, WeightUnit.KG, today, time, "Morning weigh-in")
        assertTrue(success)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, vm.uiState.value.records.size)
        assertEquals(74.5, vm.uiState.value.latestRecord?.weightKg ?: 0.0, 0.001)
        assertEquals("Morning weigh-in", vm.uiState.value.latestRecord?.note)

        // 2. Edit measurement (74.8 kg)
        val added = vm.uiState.value.latestRecord!!
        vm.openEditSheet(added)
        assertEquals(added, vm.uiState.value.editingRecord)
        assertTrue(vm.uiState.value.isSheetOpen)

        val editSuccess = vm.saveMeasurement(74.8, WeightUnit.KG, today, time, "Updated reading")
        assertTrue(editSuccess)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, vm.uiState.value.records.size)
        assertEquals(74.8, vm.uiState.value.latestRecord?.weightKg ?: 0.0, 0.001)
        assertEquals("Updated reading", vm.uiState.value.latestRecord?.note)
        assertFalse(vm.uiState.value.isSheetOpen)

        // 3. Delete measurement
        val toDelete = vm.uiState.value.latestRecord!!
        vm.deleteRecord(toDelete)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(0, vm.uiState.value.records.size)
        assertNull(vm.uiState.value.latestRecord)
        assertEquals(toDelete, vm.uiState.value.lastDeletedRecord)

        // 4. Undo delete
        vm.undoDelete()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, vm.uiState.value.records.size)
        assertEquals(74.8, vm.uiState.value.latestRecord?.weightKg ?: 0.0, 0.001)
        assertNull(vm.uiState.value.lastDeletedRecord)
    }

    @Test
    fun testValidationErrors() = runTest(testDispatcher) {
        val repo = FakeRepo()
        val vm = WeightViewModel(repository = repo)
        val today = LocalDate.now()
        val time = LocalTime.now()

        // Out of range (15 kg is below 20 kg minimum)
        val lowResult = vm.saveMeasurement(15.0, WeightUnit.KG, today, time, null)
        assertFalse(lowResult)
        assertNotNull(vm.uiState.value.inlineError)

        // Out of range (400 kg is above 350 kg maximum)
        val highResult = vm.saveMeasurement(400.0, WeightUnit.KG, today, time, null)
        assertFalse(highResult)
        assertNotNull(vm.uiState.value.inlineError)
    }

    @Test
    fun testExactGramsPreservedWhenWeightUnmodified() = runTest(testDispatcher) {
        val repo = FakeRepo()
        val vm = WeightViewModel(repository = repo)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now().minusDays(1)
        val measuredAt = today.atTime(8, 0).atZone(zone).toInstant()

        // Insert record directly with exact 74,550 grams
        repo.addRecord(
            weightGrams = 74550,
            measuredAt = measuredAt,
            note = "Original weigh-in",
            zone = zone,
            id = "test-exact-id"
        )
        testDispatcher.scheduler.advanceUntilIdle()

        val record = vm.uiState.value.latestRecord!!
        assertEquals(74550, record.weightGrams)
        // In UI, 74550 g displays as 74.6 kg
        assertEquals(74.55, record.weightKg, 0.001)

        // Open edit sheet
        vm.openEditSheet(record)

        // Save with isWeightModified = false, only modifying the note
        val saved = vm.saveMeasurement(
            value = 74.6, // rounded display value
            unit = WeightUnit.KG,
            date = today,
            time = LocalTime.of(8, 0),
            note = "Updated note only",
            isWeightModified = false
        )
        assertTrue(saved)
        testDispatcher.scheduler.advanceUntilIdle()

        val updatedRecord = vm.uiState.value.latestRecord!!
        // MUST retain exact 74,550 grams without rounding drift to 74,600 grams!
        assertEquals(74550, updatedRecord.weightGrams)
        assertEquals("Updated note only", updatedRecord.note)
    }

    @Test
    fun testParseWeightInput() {
        assertEquals(74.5, WeightViewModel.parseWeightInput("74.5")!!, 0.001)
        assertEquals(74.5, WeightViewModel.parseWeightInput("74,5")!!, 0.001)
        assertEquals(164.0, WeightViewModel.parseWeightInput("164")!!, 0.001)
        assertEquals(70.25, WeightViewModel.parseWeightInput("  70.25  ")!!, 0.001)

        // Ambiguous grouping or multiple separators
        assertNull(WeightViewModel.parseWeightInput("1,234.5"))
        assertNull(WeightViewModel.parseWeightInput("74..5"))
        assertNull(WeightViewModel.parseWeightInput("74,,5"))
        assertNull(WeightViewModel.parseWeightInput("74.5.2"))

        // Invalid characters or negative/zero/empty
        assertNull(WeightViewModel.parseWeightInput(""))
        assertNull(WeightViewModel.parseWeightInput("   "))
        assertNull(WeightViewModel.parseWeightInput("-70.0"))
        assertNull(WeightViewModel.parseWeightInput("0"))
        assertNull(WeightViewModel.parseWeightInput("abc"))
        assertNull(WeightViewModel.parseWeightInput("74.5kg"))
    }

    @Test
    fun testFutureTimestampAndSkewValidation() = runTest(testDispatcher) {
        val repo = FakeRepo()
        val vm = WeightViewModel(repository = repo)
        val today = LocalDate.now()

        // Future date (tomorrow) must be rejected
        val futureDateResult = vm.saveMeasurement(
            value = 75.0,
            unit = WeightUnit.KG,
            date = today.plusDays(1),
            time = LocalTime.of(10, 0),
            note = null
        )
        assertFalse(futureDateResult)
        assertEquals("Measurement date cannot be in the future", vm.uiState.value.inlineError)

        // Time more than 5 minutes in future on today must be rejected
        val farFutureTime = LocalTime.now().plusHours(1)
        if (farFutureTime.isAfter(LocalTime.now())) {
            val farFutureResult = vm.saveMeasurement(
                value = 75.0,
                unit = WeightUnit.KG,
                date = today,
                time = farFutureTime,
                note = null
            )
            assertFalse(farFutureResult)
            assertEquals("Measurement time cannot be in the future", vm.uiState.value.inlineError)
        }

        // Time within 5-minute skew window (e.g. now) must succeed
        val validNowResult = vm.saveMeasurement(
            value = 75.0,
            unit = WeightUnit.KG,
            date = today,
            time = LocalTime.now(),
            note = null
        )
        assertTrue(validNowResult)
    }

    @Test
    fun testMidnightBoundaryAndZoneConsistency() = runTest(testDispatcher) {
        val repo = FakeRepo()
        val vm = WeightViewModel(repository = repo)
        val yesterday = LocalDate.now().minusDays(1)

        // Record right before midnight (23:59:59)
        val preMidnightSuccess = vm.saveMeasurement(
            value = 75.0,
            unit = WeightUnit.KG,
            date = yesterday,
            time = LocalTime.of(23, 59, 59),
            note = "Pre-midnight"
        )
        assertTrue(preMidnightSuccess)
        testDispatcher.scheduler.advanceUntilIdle()

        val record1 = vm.uiState.value.records.find { it.note == "Pre-midnight" }!!
        assertEquals(yesterday, record1.measurementDate)

        // Record right after midnight (00:00:01)
        val postMidnightSuccess = vm.saveMeasurement(
            value = 74.9,
            unit = WeightUnit.KG,
            date = yesterday,
            time = LocalTime.of(0, 0, 1),
            note = "Post-midnight"
        )
        assertTrue(postMidnightSuccess)
        testDispatcher.scheduler.advanceUntilIdle()

        val record2 = vm.uiState.value.records.find { it.note == "Post-midnight" }!!
        assertEquals(yesterday, record2.measurementDate)
    }
}

