package com.sprint.health

import com.sprint.health.feature.today.DateRecordClassification
import com.sprint.health.feature.today.DateRecordState
import com.sprint.health.feature.training.ExerciseCatalog
import com.sprint.health.feature.training.MuscleGroup
import com.sprint.health.feature.training.WorkoutRoutines
import com.sprint.health.ui.components.SprintDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Task210RefinementsTest {

    @Test
    fun testHealthDetailRouteResolutions() {
        assertEquals(SprintRoute.Steps, sprintRouteOf("Steps"))
        assertEquals(SprintRoute.DistanceDetail, sprintRouteOf("Distance"))
        assertEquals(SprintRoute.ActiveEnergyDetail, sprintRouteOf("ActiveEnergy"))
        assertEquals(SprintRoute.ActiveTimeDetail, sprintRouteOf("ActiveTime"))
        assertEquals(SprintRoute.ActiveDaysDetail, sprintRouteOf("ActiveDays"))
        assertEquals(SprintRoute.SleepDetail, sprintRouteOf("Sleep"))
        assertEquals(SprintRoute.HydrationDetail, sprintRouteOf("Hydration"))
        assertEquals(SprintRoute.WeightDetail, sprintRouteOf("Weight"))
    }

    @Test
    fun testExerciseCategoryFilteringStrictness() {
        val all = ExerciseCatalog.filter(MuscleGroup.All)
        assertEquals(36, all.size)

        // Strict category filtering: primary muscle match only
        for (group in MuscleGroup.entries) {
            if (group == MuscleGroup.All) continue
            val filtered = ExerciseCatalog.filter(group)
            assertTrue("Group ${group.displayName} should not be empty", filtered.isNotEmpty())
            for (ex in filtered) {
                assertEquals("Exercise ${ex.id} must have primaryMuscle == ${group.displayName}", group, ex.primaryMuscle)
            }
        }
    }

    @Test
    fun testWorkoutRoutinesReferenceOnlyCuratedExercises() {
        val routines = WorkoutRoutines.allRoutines
        assertEquals(8, routines.size)

        for (routine in routines) {
            assertTrue("Routine ${routine.id} focus must not be blank", routine.focus.isNotBlank())
            assertTrue("Routine ${routine.id} must have exercises", routine.exercises.isNotEmpty())
            for (config in routine.exercises) {
                val exercise = ExerciseCatalog.getById(config.exerciseId)
                assertNotNull("Routine ${routine.id} references invalid exercise ${config.exerciseId}", exercise)
            }
        }
    }

    @Test
    fun testDateRecordStateClassification() {
        val today = LocalDate.of(2024, 11, 13)
        val yesterday = today.minusDays(1)
        val tomorrow = today.plusDays(1)
        val threeDaysLater = today.plusDays(3)

        // Future dates are ALWAYS Future, regardless of hasRecord flag
        assertEquals(DateRecordClassification.Future, DateRecordState.classify(tomorrow, today, hasRecord = false, isZero = false))
        assertEquals(DateRecordClassification.Future, DateRecordState.classify(tomorrow, today, hasRecord = true, isZero = false))
        assertEquals(DateRecordClassification.Future, DateRecordState.classify(threeDaysLater, today, hasRecord = false, isZero = false))

        // Past dates
        assertEquals(DateRecordClassification.Recorded, DateRecordState.classify(yesterday, today, hasRecord = true, isZero = false))
        assertEquals(DateRecordClassification.RecordedZero, DateRecordState.classify(yesterday, today, hasRecord = true, isZero = true))
        assertEquals(DateRecordClassification.Missing, DateRecordState.classify(yesterday, today, hasRecord = false, isZero = false))

        // Today
        assertEquals(DateRecordClassification.Recorded, DateRecordState.classify(today, today, hasRecord = true, isZero = false))
        assertEquals(DateRecordClassification.RecordedZero, DateRecordState.classify(today, today, hasRecord = true, isZero = true))
        assertEquals(DateRecordClassification.Missing, DateRecordState.classify(today, today, hasRecord = false, isZero = false))
    }

    @Test
    fun testSprintDestinationIcons() {
        for (dest in SprintDestination.entries) {
            assertNotEquals(0, dest.icon)
            assertNotEquals(0, dest.iconFilled)
        }
    }
}
