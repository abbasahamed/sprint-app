package com.sprint.health.data.repository

import com.sprint.health.data.local.dao.BodyWeightEntryDao
import com.sprint.health.data.local.entity.BodyWeightEntryEntity
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class BodyWeightRepositoryTest {

    private class FakeBodyWeightEntryDao : BodyWeightEntryDao {
        val entries = mutableListOf<BodyWeightEntryEntity>()

        override suspend fun insertEntry(entry: BodyWeightEntryEntity) {
            entries.removeAll { it.id == entry.id }
            entries.add(entry)
        }

        override suspend fun insertEntries(newEntries: List<BodyWeightEntryEntity>) {
            newEntries.forEach { insertEntry(it) }
        }

        override suspend fun updateEntry(entry: BodyWeightEntryEntity) {
            val idx = entries.indexOfFirst { it.id == entry.id }
            if (idx >= 0) entries[idx] = entry
        }

        override suspend fun getEntryById(id: String): BodyWeightEntryEntity? =
            entries.find { it.id == id }

        override suspend fun deleteEntryById(id: String): Int {
            val existed = entries.removeAll { it.id == id }
            return if (existed) 1 else 0
        }

        override fun observeLatestEntry() =
            flowOf(entries.sortedWith(compareByDescending<BodyWeightEntryEntity> { it.measuredAt }.thenByDescending { it.createdAt }).firstOrNull())

        override suspend fun getLatestEntry(): BodyWeightEntryEntity? =
            entries.sortedWith(compareByDescending<BodyWeightEntryEntity> { it.measuredAt }.thenByDescending { it.createdAt }).firstOrNull()

        override fun observeAllEntries() =
            flowOf(entries.sortedWith(compareByDescending<BodyWeightEntryEntity> { it.measuredAt }.thenByDescending { it.createdAt }))

        override suspend fun getAllEntries(): List<BodyWeightEntryEntity> =
            entries.sortedWith(compareByDescending<BodyWeightEntryEntity> { it.measuredAt }.thenByDescending { it.createdAt })

        override fun observeEntriesBetweenDates(startDate: String, endDate: String) =
            flowOf(entries.filter { it.measurementDate in startDate..endDate }.sortedBy { it.measuredAt })

        override suspend fun getEntriesBetweenDates(startDate: String, endDate: String): List<BodyWeightEntryEntity> =
            entries.filter { it.measurementDate in startDate..endDate }.sortedBy { it.measuredAt }

        override fun observeEntriesForDate(date: String) =
            flowOf(entries.filter { it.measurementDate == date }.sortedByDescending { it.measuredAt })

        override suspend fun getEntriesForDate(date: String): List<BodyWeightEntryEntity> =
            entries.filter { it.measurementDate == date }.sortedByDescending { it.measuredAt }

        override suspend fun deleteAllEntries() {
            entries.clear()
        }
    }

    private val fixedClock = Clock.fixed(Instant.parse("2024-11-14T12:00:00Z"), ZoneId.of("UTC"))

    @Test
    fun testWeightValidationBoundaries() = runBlocking {
        val dao = FakeBodyWeightEntryDao()
        val repo = RoomBodyWeightRepository(dao, fixedClock)
        val now = fixedClock.instant()

        // Below minimum (19,999g = 19.999kg)
        val lowResult = repo.addRecord(19_999, now)
        assertTrue(lowResult.isFailure)

        // Exact minimum boundary (20,000g = 20.0kg)
        val minResult = repo.addRecord(20_000, now)
        assertTrue(minResult.isSuccess)

        // Exact maximum boundary (350,000g = 350.0kg)
        val maxResult = repo.addRecord(350_000, now)
        assertTrue(maxResult.isSuccess)

        // Above maximum (350,001g)
        val highResult = repo.addRecord(350_001, now)
        assertTrue(highResult.isFailure)

        // Negative and zero
        assertTrue(repo.addRecord(0, now).isFailure)
        assertTrue(repo.addRecord(-5000, now).isFailure)
    }

    @Test
    fun testClockDriftTolerance() = runBlocking {
        val dao = FakeBodyWeightEntryDao()
        val repo = RoomBodyWeightRepository(dao, fixedClock)
        val now = fixedClock.instant()

        // 4 minutes in future (within 5 min drift) -> succeeds
        val withinDrift = repo.addRecord(74_500, now.plus(Duration.ofMinutes(4)))
        assertTrue(withinDrift.isSuccess)

        // 10 minutes in future -> fails
        val farFuture = repo.addRecord(74_500, now.plus(Duration.ofMinutes(10)))
        assertTrue(farFuture.isFailure)
    }

    @Test
    fun testAddEditDeleteAndRestore() = runBlocking {
        val dao = FakeBodyWeightEntryDao()
        val repo = RoomBodyWeightRepository(dao, fixedClock)
        val now = fixedClock.instant()
        val today = LocalDate.of(2024, 11, 14)

        // 1. Add record
        val addRes = repo.addRecord(74_500, now, "Morning weigh-in", ZoneId.of("UTC"), "bw-1")
        assertTrue(addRes.isSuccess)

        val latest = repo.getLatestRecord()
        assertNotNull(latest)
        assertEquals(74_500, latest?.weightGrams)
        assertEquals(74.5, latest?.weightKg ?: 0.0, 0.001)
        assertEquals("Morning weigh-in", latest?.note)

        // 2. Update record
        val updateRes = repo.updateRecord("bw-1", 74_200, now.plusSeconds(30), "Corrected scale reading", ZoneId.of("UTC"))
        assertTrue(updateRes.isSuccess)

        val updated = repo.getLatestRecord()
        assertEquals(74_200, updated?.weightGrams)
        assertEquals(74.2, updated?.weightKg ?: 0.0, 0.001)
        assertEquals("Corrected scale reading", updated?.note)

        // 3. Delete record
        val deleteRes = repo.deleteRecord("bw-1")
        assertTrue(deleteRes.isSuccess)
        val deleted = deleteRes.getOrNull()
        assertNotNull(deleted)
        assertEquals("bw-1", deleted?.id)
        assertEquals(74_200, deleted?.weightGrams)
        assertNull(repo.getLatestRecord())

        // 4. Restore record (Undo)
        val restoreRes = repo.restoreRecord(deleted!!)
        assertTrue(restoreRes.isSuccess)
        val restored = repo.getLatestRecord()
        assertNotNull(restored)
        assertEquals("bw-1", restored?.id)
        assertEquals(74_200, restored?.weightGrams)
        assertEquals("Corrected scale reading", restored?.note)
    }

    @Test
    fun testUnitConversions() {
        // 74.5 kg -> grams -> 74500
        val kgInGrams = WeightUnit.displayValueToGrams(74.5, WeightUnit.KG)
        assertEquals(74500, kgInGrams)

        // 74500 grams -> display in kg -> 74.5
        val displayKg = WeightUnit.gramsToDisplayValue(74500, WeightUnit.KG)
        assertEquals(74.5, displayKg, 0.001)

        // 164.2 lbs -> grams
        val lbsInGrams = WeightUnit.displayValueToGrams(164.2, WeightUnit.LBS)
        // 164.2 * 453.59237 = 74479.86 -> 74480 grams
        assertEquals(74480, lbsInGrams)

        // 74480 grams -> display in lbs -> ~164.2
        val displayLbs = WeightUnit.gramsToDisplayValue(lbsInGrams, WeightUnit.LBS)
        assertEquals(164.2, displayLbs, 0.05)
    }

    @Test
    fun testMultipleMeasurementsOnSameDay() = runBlocking {
        val dao = FakeBodyWeightEntryDao()
        val repo = RoomBodyWeightRepository(dao, fixedClock)
        val now = fixedClock.instant()
        val morning = now.minus(Duration.ofHours(4))
        val evening = now

        repo.addRecord(74_500, morning, "Morning weigh-in", ZoneId.of("UTC"), "bw-morning")
        repo.addRecord(75_100, evening, "Evening weigh-in", ZoneId.of("UTC"), "bw-evening")

        val today = LocalDate.of(2024, 11, 14)
        val recordsToday = repo.getRecordsForDate(today)
        assertEquals(2, recordsToday.size)

        // Latest should be the evening one
        val latest = repo.getLatestRecord()
        assertEquals("bw-evening", latest?.id)
        assertEquals(75_100, latest?.weightGrams)
    }
}

