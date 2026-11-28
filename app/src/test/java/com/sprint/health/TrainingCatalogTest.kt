package com.sprint.health

import com.sprint.health.feature.training.*
import org.junit.Assert.*
import org.junit.Test

class TrainingCatalogTest {

    @Test
    fun catalogContainsExactly36CuratedExercisesWithExactCategoryCounts() {
        val exercises = ExerciseCatalog.allExercises
        assertEquals("Catalog must contain exactly 36 curated exercises", 36, exercises.size)

        val uniqueIds = exercises.map { it.id }.toSet()
        assertEquals("All exercise IDs must be unique", 36, uniqueIds.size)

        // Verify exact category counts
        assertEquals(4, exercises.count { it.primaryMuscle == MuscleGroup.Chest })
        assertEquals(4, exercises.count { it.primaryMuscle == MuscleGroup.Back })
        assertEquals(3, exercises.count { it.primaryMuscle == MuscleGroup.Shoulders })
        assertEquals(3, exercises.count { it.primaryMuscle == MuscleGroup.Biceps })
        assertEquals(3, exercises.count { it.primaryMuscle == MuscleGroup.Triceps })
        assertEquals(4, exercises.count { it.primaryMuscle == MuscleGroup.Legs })
        assertEquals(3, exercises.count { it.primaryMuscle == MuscleGroup.Glutes })
        assertEquals(4, exercises.count { it.primaryMuscle == MuscleGroup.Core })
        assertEquals(4, exercises.count { it.primaryMuscle == MuscleGroup.Cardio })
        assertEquals(4, exercises.count { it.primaryMuscle == MuscleGroup.Mobility })
    }

    @Test
    fun everyRequiredMuscleGroupHasExercises() {
        val requiredMuscles = listOf(
            MuscleGroup.Chest,
            MuscleGroup.Back,
            MuscleGroup.Shoulders,
            MuscleGroup.Biceps,
            MuscleGroup.Triceps,
            MuscleGroup.Legs,
            MuscleGroup.Glutes,
            MuscleGroup.Core,
            MuscleGroup.Cardio,
            MuscleGroup.Mobility
        )

        for (muscle in requiredMuscles) {
            val matching = ExerciseCatalog.filter(muscle)
            assertTrue("Expected exercises for ${muscle.displayName}, found 0", matching.isNotEmpty())
        }
    }

    @Test
    fun exerciseFieldsAreWellFormedAndNonEmpty() {
        for (exercise in ExerciseCatalog.allExercises) {
            assertTrue("Exercise ${exercise.id} has blank name", exercise.name.isNotBlank())
            assertTrue("Exercise ${exercise.id} has blank description", exercise.description.isNotBlank())
            assertTrue("Exercise ${exercise.id} has blank setup", exercise.setup.isNotBlank())
            assertTrue("Exercise ${exercise.id} has empty execution steps", exercise.executionSteps.isNotEmpty())
            assertTrue("Exercise ${exercise.id} has empty technique cues", exercise.techniqueCues.isNotEmpty())
            assertTrue("Exercise ${exercise.id} has empty common mistakes", exercise.commonMistakes.isNotEmpty())
            assertTrue("Exercise ${exercise.id} has empty precautions", exercise.precautions.isNotEmpty())
            assertTrue("Exercise ${exercise.id} has blank equipment", exercise.equipment.isNotBlank())
            assertTrue("Exercise ${exercise.id} has blank sourceUrl", exercise.sourceUrl.isNotBlank())
        }
    }

    @Test
    fun searchIsCaseInsensitiveAndCombinesWithCategory() {
        // Search bench press
        val benchPress = ExerciseCatalog.filter(MuscleGroup.All, "bench press")
        assertTrue(benchPress.any { it.id == "barbell_bench_press" })

        // Case insensitivity
        val benchPressUpper = ExerciseCatalog.filter(MuscleGroup.All, "BENCH PRESS")
        assertEquals(benchPress.size, benchPressUpper.size)

        // Combine with muscle group
        val chestBench = ExerciseCatalog.filter(MuscleGroup.Chest, "bench")
        assertTrue(chestBench.any { it.id == "barbell_bench_press" })

        val backBench = ExerciseCatalog.filter(MuscleGroup.Back, "barbell bench press")
        assertFalse(backBench.any { it.id == "barbell_bench_press" })
    }

    @Test
    fun workoutRoutinesAreValidAndReferenceCatalogExercises() {
        val routines = WorkoutRoutines.allRoutines
        assertTrue("Must have at least 8 curated routines, found ${routines.size}", routines.size >= 8)

        val uniqueRoutineIds = routines.map { it.id }.toSet()
        assertEquals("All routine IDs must be unique", routines.size, uniqueRoutineIds.size)

        for (routine in routines) {
            assertTrue("Routine ${routine.id} has empty exercises", routine.exercises.isNotEmpty())
            assertTrue("Routine ${routine.id} estimatedMinutes must be positive", routine.estimatedMinutes > 0)

            for (config in routine.exercises) {
                val exercise = ExerciseCatalog.getById(config.exerciseId)
                assertNotNull("Routine ${routine.id} references invalid exercise ID: ${config.exerciseId}", exercise)
                assertTrue("Target sets must be positive for ${config.exerciseId}", config.targetSets > 0)
            }
        }
    }

    @Test
    fun trainingViewModelManagesWorkoutLifecycleAndSummary() {
        val vm = TrainingViewModel(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default))
        assertNull(vm.uiState.value.activeSession)

        val pushDay = WorkoutRoutines.getById("push_day")!!
        vm.startWorkout(pushDay)

        val active = vm.uiState.value.activeSession
        assertNotNull(active)
        assertEquals("push_day", active!!.routine.id)
        assertEquals(0, active.currentExerciseIndex)
        assertEquals(1, active.currentSetNumber)

        // Complete set 1 with 10 reps @ 60kg
        vm.completeSet(10, 60.0)
        val updated = vm.uiState.value.activeSession!!
        assertEquals(2, updated.currentSetNumber)
        assertEquals(1, updated.completedSets.size)
        assertEquals(10, updated.completedSets[0].reps)
        assertEquals(60.0, updated.completedSets[0].weightKg)

        // Pause and resume
        assertFalse(updated.isPaused)
        vm.togglePause()
        assertTrue(vm.uiState.value.activeSession!!.isPaused)
        vm.togglePause()
        assertFalse(vm.uiState.value.activeSession!!.isPaused)

        // Finish workout and verify summary calculations
        vm.finishWorkout()
        assertNull(vm.uiState.value.activeSession)

        val summary = vm.uiState.value.lastSummary
        assertNotNull(summary)
        assertEquals(pushDay.name, summary!!.routineName)
        assertEquals(1, summary.totalSetsCompleted)
        assertEquals(10, summary.totalReps)
        assertEquals(600.0, summary.totalVolumeKg, 0.01)
        assertEquals(1, summary.exerciseCount)

        vm.dismissSummary()
        assertNull(vm.uiState.value.lastSummary)
    }
}
