package com.sprint.health.data.repository

import com.sprint.health.data.local.dao.StepGoalDao
import com.sprint.health.data.local.entity.StepGoalEntity
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StepGoalRepositoryTest {

    private class FakeStepGoalDao(
        private val goals: MutableList<StepGoalEntity> = mutableListOf()
    ) : StepGoalDao {
        override suspend fun insertGoal(goal: StepGoalEntity) {
            goals.add(goal)
        }

        override suspend fun getLatestGoalForDate(date: String): StepGoalEntity? {
            return goals.filter { it.effectiveDate <= date }
                .sortedWith(compareByDescending<StepGoalEntity> { it.effectiveDate }.thenByDescending { it.createdAt })
                .firstOrNull()
        }

        override fun observeLatestGoalForDate(date: String) = flowOf(
            goals.filter { it.effectiveDate <= date }
                .sortedWith(compareByDescending<StepGoalEntity> { it.effectiveDate }.thenByDescending { it.createdAt })
                .firstOrNull()
        )

        override fun observeLatestGoal() = flowOf(
            goals.sortedWith(compareByDescending<StepGoalEntity> { it.effectiveDate }.thenByDescending { it.createdAt }).firstOrNull()
        )

        override fun observeAllGoals() = flowOf(goals.sortedWith(compareBy<StepGoalEntity> { it.effectiveDate }.thenBy { it.createdAt }))

        override suspend fun getAllGoals(): List<StepGoalEntity> = goals.sortedWith(compareBy<StepGoalEntity> { it.effectiveDate }.thenBy { it.createdAt })

        override suspend fun deleteById(id: String): Int = if (goals.removeIf { it.id == id }) 1 else 0

        override suspend fun deleteAllGoals() {
            goals.clear()
        }
    }

    @Test
    fun testGoalValidationBoundaries() = runBlocking {
        val dao = FakeStepGoalDao()
        val repo = RoomStepGoalRepository(dao)

        val today = LocalDate.of(2024, 11, 13)

        // Below minimum (0)
        val lowResult = repo.setGoal(0L, today)
        assertTrue(lowResult.isFailure)

        // Negative
        val negResult = repo.setGoal(-500L, today)
        assertTrue(negResult.isFailure)

        // Above maximum (100,001)
        val highResult = repo.setGoal(100_001L, today)
        assertTrue(highResult.isFailure)

        // Exact boundaries
        val minResult = repo.setGoal(1L, today)
        assertTrue(minResult.isSuccess)

        val maxResult = repo.setGoal(100_000L, today)
        assertTrue(maxResult.isSuccess)
    }

    @Test
    fun testEffectiveDatedGoalResolution() {
        val day1 = LocalDate.of(2024, 11, 10)
        val day2 = LocalDate.of(2024, 11, 11)
        val day3 = LocalDate.of(2024, 11, 12)
        val day4 = LocalDate.of(2024, 11, 13)
        val day5 = LocalDate.of(2024, 11, 14)
        val week = listOf(day1, day2, day3, day4, day5)

        // Case 1: Empty goals -> all days get DEFAULT_STEP_GOAL (10,000)
        val emptyMap = RoomStepGoalRepository.resolveGoalMap(week, emptyList())
        assertEquals(DEFAULT_STEP_GOAL, emptyMap[day1])
        assertEquals(DEFAULT_STEP_GOAL, emptyMap[day3])
        assertEquals(DEFAULT_STEP_GOAL, emptyMap[day5])

        // Case 2: Goal set on Day 2 (8,000) and updated on Day 4 (12,000)
        val entities = listOf(
            StepGoalEntity(
                id = "1",
                targetSteps = 8000L,
                effectiveDate = "2024-11-11",
                createdAt = 1000L,
                timeZoneId = "UTC"
            ),
            StepGoalEntity(
                id = "2",
                targetSteps = 12000L,
                effectiveDate = "2024-11-13",
                createdAt = 2000L,
                timeZoneId = "UTC"
            )
        )

        val resolved = RoomStepGoalRepository.resolveGoalMap(week, entities)
        // Day 1 is prior to first goal -> fallback default 10,000
        assertEquals(10000L, resolved[day1])
        // Day 2 was set to 8,000
        assertEquals(8000L, resolved[day2])
        // Day 3 inherits Day 2's goal
        assertEquals(8000L, resolved[day3])
        // Day 4 updated to 12,000
        assertEquals(12000L, resolved[day4])
        // Day 5 inherits Day 4's goal
        assertEquals(12000L, resolved[day5])
    }

    @Test
    fun testMultipleGoalsOnSameDayResolvesDeterministically() {
        val targetDay = LocalDate.of(2024, 11, 13)
        val week = listOf(targetDay)

        val entities = listOf(
            StepGoalEntity(
                id = "first",
                targetSteps = 9000L,
                effectiveDate = "2024-11-13",
                createdAt = 1000L,
                timeZoneId = "UTC"
            ),
            StepGoalEntity(
                id = "second",
                targetSteps = 15000L,
                effectiveDate = "2024-11-13",
                createdAt = 2000L,
                timeZoneId = "UTC"
            )
        )

        val resolved = RoomStepGoalRepository.resolveGoalMap(week, entities)
        assertEquals(15000L, resolved[targetDay])
    }
}

