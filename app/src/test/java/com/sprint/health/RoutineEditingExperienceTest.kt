package com.sprint.health

import com.sprint.health.data.workout.*
import com.sprint.health.feature.training.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class RoutineEditingExperienceTest {
    private class SavedRoutines:RoutineRepository {
        val records=MutableStateFlow<List<CustomWorkoutRoutine>>(emptyList())
        override fun getCustomRoutines()=records
        override fun getCustomRoutineById(id:String)=flowOf(records.value.find { it.id==id })
        override suspend fun getCustomRoutineSnapshot(id:String)=records.value.find { it.id==id }
        override suspend fun saveCustomRoutine(routine:CustomWorkoutRoutine):String { records.value=listOf(routine);return routine.id }
        override suspend fun deleteCustomRoutine(id:String) { records.value=records.value.filterNot { it.id==id } }
    }
    @Test fun movingExerciseKeepsItsEditedFieldsAndStableEditorIdentity()=runTest {
        val vm=CustomRoutineViewModel(SavedRoutines(),backgroundScope)
        val a=ExerciseCatalog.allExercises.first();val b=ExerciseCatalog.allExercises.last()
        vm.addExercise(a);vm.addExercise(b);vm.updateExercise(0,4,"7 reps",73)
        val first=vm.uiState.value.exercises.first()
        vm.moveExercise(0,1)
        assertEquals(first,vm.uiState.value.exercises[1])
        assertEquals(b,vm.uiState.value.exercises[0].exercise)
        vm.moveExercise(1,-1);vm.moveExercise(3,0)
        assertEquals(first,vm.uiState.value.exercises[1])
    }
    @Test fun savingReorderedDraftPersistsExactOrderThroughExistingRepository()=runTest {
        val repo=SavedRoutines();val vm=CustomRoutineViewModel(repo,backgroundScope)
        val a=ExerciseCatalog.allExercises.first();val b=ExerciseCatalog.allExercises.last()
        vm.setName("Synthetic ordered routine");vm.addExercise(a);vm.addExercise(b)
        vm.updateExercise(0,4,"7 reps",73);vm.moveExercise(0,1)
        vm.saveRoutine {}
        testScheduler.runCurrent()
        val saved=repo.records.value.single()
        assertEquals(listOf(b.id,a.id),saved.exercises.map { it.exerciseCatalogId })
        assertEquals(listOf(0,1),saved.exercises.map { it.displayOrder })
        assertEquals(73,saved.exercises[1].restSeconds)
        assertEquals(4,saved.exercises[1].sets.size)
    }

    @Test fun timedRoutineTargetsArePersistedAsSeconds() = runTest {
        val repo = SavedRoutines()
        val viewModel = CustomRoutineViewModel(repo, backgroundScope)
        val exercise = ExerciseCatalog.allExercises.first { it.mode == ExerciseMode.Duration }
        viewModel.setName("Synthetic timed routine")
        viewModel.addExercise(exercise)
        viewModel.updateExercise(0, 2, "20–30 min", 60)

        viewModel.saveRoutine {}
        testScheduler.runCurrent()

        val sets = repo.records.value.single().exercises.single().sets
        assertEquals(listOf(1_200, 1_200), sets.map { it.targetDurationSeconds })
        assertTrue(sets.all { it.targetReps == null })
    }
}
