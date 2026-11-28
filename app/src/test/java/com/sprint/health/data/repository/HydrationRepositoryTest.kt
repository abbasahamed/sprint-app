package com.sprint.health.data.repository

import com.sprint.health.data.local.dao.HydrationEntryDao
import com.sprint.health.data.local.dao.HydrationGoalDao
import com.sprint.health.data.local.entity.HydrationEntryEntity
import com.sprint.health.data.local.entity.HydrationGoalEntity
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HydrationRepositoryTest {

    private class FakeHydrationEntryDao : HydrationEntryDao {
        val entries = mutableListOf<HydrationEntryEntity>()

        override suspend fun insertEntry(entry: HydrationEntryEntity) {
            entries.removeAll { it.id == entry.id }
            entries.add(entry)
        }

        override suspend fun insertEntries(newEntries: List<HydrationEntryEntity>) {
            newEntries.forEach { insertEntry(it) }
        }

        override suspend fun getEntryById(id: String): HydrationEntryEntity? =
            entries.find { it.id == id }

        override suspend fun deleteEntryById(id: String): Int {
            val existed = entries.removeAll { it.id == id }
            return if (existed) 1 else 0
        }

        override fun observeEntriesForDate(date: String) =
            flowOf(entries.filter { it.consumptionDate == date })

        override suspend fun getEntriesForDate(date: String): List<HydrationEntryEntity> =
            entries.filter { it.consumptionDate == date }

        override fun observeTotalVolumeForDate(date: String) =
            flowOf(entries.filter { it.consumptionDate == date }.sumOf { it.amountMl }.takeIf { entries.any { e -> e.consumptionDate == date } })

        override suspend fun getTotalVolumeForDate(date: String): Int? =
            entries.filter { it.consumptionDate == date }.sumOf { it.amountMl }.takeIf { entries.any { e -> e.consumptionDate == date } }

        override fun observeEntriesBetweenDates(startDate: String, endDate: String) =
            flowOf(entries.filter { it.consumptionDate in startDate..endDate })

        override suspend fun getEntriesBetweenDates(startDate: String, endDate: String): List<HydrationEntryEntity> =
            entries.filter { it.consumptionDate in startDate..endDate }

        override suspend fun getAllEntries(): List<HydrationEntryEntity> = entries

        override suspend fun deleteAllEntries() {
            entries.clear()
        }
    }

    private class FakeHydrationGoalDao : HydrationGoalDao {
        val goals = mutableListOf<HydrationGoalEntity>()

        override suspend fun insertGoal(goal: HydrationGoalEntity) {
            goals.add(goal)
        }

        override suspend fun getLatestGoalForDate(date: String): HydrationGoalEntity? =
            goals.filter { it.effectiveDate <= date }
                .sortedWith(compareByDescending<HydrationGoalEntity> { it.effectiveDate }.thenByDescending { it.createdAt })
                .firstOrNull()

        override fun observeLatestGoalForDate(date: String) =
            flowOf(goals.filter { it.effectiveDate <= date }
                .sortedWith(compareByDescending<HydrationGoalEntity> { it.effectiveDate }.thenByDescending { it.createdAt })
                .firstOrNull())

        override fun observeLatestGoal() =
            flowOf(goals.sortedWith(compareByDescending<HydrationGoalEntity> { it.effectiveDate }.thenByDescending { it.createdAt }).firstOrNull())

        override suspend fun getAllGoals(): List<HydrationGoalEntity> = goals

        override suspend fun deleteById(id: String): Int = if (goals.removeIf { it.id == id }) 1 else 0

        override suspend fun deleteAllGoals() {
            goals.clear()
        }
    }

    private val fixedClock = Clock.fixed(Instant.parse("2024-11-13T12:00:00Z"), ZoneId.of("UTC"))

    @Test
    fun testEntryVolumeValidation() = runBlocking {
        val entryDao = FakeHydrationEntryDao()
        val goalDao = FakeHydrationGoalDao()
        val repo = RoomHydrationRepository(entryDao, goalDao, fixedClock)
        val now = fixedClock.instant()

        // Minimum boundary: 0 fails, 1 succeeds
        val zeroResult = repo.addEntry(0, now)
        assertTrue(zeroResult.isFailure)

        val minResult = repo.addEntry(1, now)
        assertTrue(minResult.isSuccess)

        // Maximum boundary: 5000 succeeds, 5001 fails
        val maxResult = repo.addEntry(5000, now)
        assertTrue(maxResult.isSuccess)

        val overMaxResult = repo.addEntry(5001, now)
        assertTrue(overMaxResult.isFailure)
    }

    @Test
    fun testClockDriftTolerance() = runBlocking {
        val entryDao = FakeHydrationEntryDao()
        val goalDao = FakeHydrationGoalDao()
        val repo = RoomHydrationRepository(entryDao, goalDao, fixedClock)

        val now = fixedClock.instant()

        // 4 minutes in future (within 5 min drift) -> succeeds
        val withinDrift = repo.addEntry(250, now.plus(Duration.ofMinutes(4)))
        assertTrue(withinDrift.isSuccess)

        // 10 minutes in future -> fails
        val farFuture = repo.addEntry(250, now.plus(Duration.ofMinutes(10)))
        assertTrue(farFuture.isFailure)
    }

    @Test
    fun testDeleteAndRestoreEntry() = runBlocking {
        val entryDao = FakeHydrationEntryDao()
        val goalDao = FakeHydrationGoalDao()
        val repo = RoomHydrationRepository(entryDao, goalDao, fixedClock)

        val addResult = repo.addEntry(500, fixedClock.instant())
        assertTrue(addResult.isSuccess)
        val entryId = addResult.getOrThrow()

        // Verify entry exists
        val today = LocalDate.of(2024, 11, 13)
        assertEquals(1, repo.getEntriesForDate(today).size)

        // Delete entry
        val deleteResult = repo.deleteEntry(entryId)
        assertTrue(deleteResult.isSuccess)
        val deleted = deleteResult.getOrNull()
        assertNotNull(deleted)
        assertEquals(entryId, deleted?.id)
        assertEquals(500, deleted?.amountMl)
        assertEquals(0, repo.getEntriesForDate(today).size)

        // Restore entry (Undo)
        val restoreResult = repo.restoreEntry(deleted!!)
        assertTrue(restoreResult.isSuccess)
        val restoredEntries = repo.getEntriesForDate(today)
        assertEquals(1, restoredEntries.size)
        assertEquals(entryId, restoredEntries[0].id)
        assertEquals(500, restoredEntries[0].amountMl)
    }

    @Test
    fun testGoalValidation() = runBlocking {
        val entryDao = FakeHydrationEntryDao()
        val goalDao = FakeHydrationGoalDao()
        val repo = RoomHydrationRepository(entryDao, goalDao, fixedClock)

        val today = LocalDate.of(2024, 11, 13)

        // Below 100 mL
        val lowResult = repo.setHydrationGoal(99, today)
        assertTrue(lowResult.isFailure)

        // Valid (2,500 mL)
        val validResult = repo.setHydrationGoal(2500, today)
        assertTrue(validResult.isSuccess)

        // Over 10,000 mL
        val highResult = repo.setHydrationGoal(10_001, today)
        assertTrue(highResult.isFailure)
    }
}
