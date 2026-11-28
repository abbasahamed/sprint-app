package com.sprint.health.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.workout.CustomRoutineExercise
import com.sprint.health.data.workout.CustomRoutineSet
import com.sprint.health.data.workout.CustomWorkoutRoutine
import com.sprint.health.data.workout.RoutineRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class DraftExerciseItem(
    val exercise: Exercise,
    val targetSets: Int = 3,
    val targetReps: String = "10–12 reps",
    val restSeconds: Int = 60,
    val editorKey: String = UUID.randomUUID().toString()
)

data class CustomRoutineUiState(
    val editingRoutineId: String? = null,
    val name: String = "",
    val description: String = "",
    val targetMuscles: Set<MuscleGroup> = emptySet(),
    val exercises: List<DraftExerciseItem> = emptyList(),
    val customRoutines: List<CustomWorkoutRoutine> = emptyList(),
    val errorMessage: String? = null
)

class CustomRoutineViewModel(
    private val routineRepository: RoutineRepository,
    private val customScope: CoroutineScope? = null
) : ViewModel() {

    private val effectiveScope: CoroutineScope get() = customScope ?: viewModelScope
    private val _uiState = MutableStateFlow(CustomRoutineUiState())
    val uiState: StateFlow<CustomRoutineUiState> = _uiState.asStateFlow()

    init {
        effectiveScope.launch {
            routineRepository.getCustomRoutines().collect { routines ->
                _uiState.update { it.copy(customRoutines = routines) }
            }
        }
    }

    fun setName(name: String) {
        _uiState.update { it.copy(name = name, errorMessage = null) }
    }

    fun setDescription(description: String) {
        _uiState.update { it.copy(description = description) }
    }

    fun toggleMuscle(muscle: MuscleGroup) {
        _uiState.update { current ->
            val updated = if (current.targetMuscles.contains(muscle)) {
                current.targetMuscles - muscle
            } else {
                current.targetMuscles + muscle
            }
            current.copy(targetMuscles = updated)
        }
    }

    fun addExercise(exercise: Exercise) {
        _uiState.update { current ->
            val newItem = DraftExerciseItem(
                exercise = exercise,
                targetSets = exercise.defaultSets,
                targetReps = exercise.defaultRepsOrDuration,
                restSeconds = exercise.defaultRestSeconds
            )
            val updatedMuscles = current.targetMuscles + exercise.primaryMuscle
            current.copy(
                exercises = current.exercises + newItem,
                targetMuscles = updatedMuscles,
                errorMessage = null
            )
        }
    }

    fun removeExercise(index: Int) {
        _uiState.update { current ->
            if (index in current.exercises.indices) {
                val updated = current.exercises.toMutableList().apply { removeAt(index) }
                current.copy(exercises = updated)
            } else current
        }
    }

    /** Reorder the draft only; the existing guarded save transaction persists the final order. */
    fun moveExercise(from: Int, to: Int) {
        _uiState.update { current ->
            if (from !in current.exercises.indices || to !in current.exercises.indices || from == to) current
            else current.copy(exercises = current.exercises.toMutableList().apply { add(to, removeAt(from)) })
        }
    }

    fun updateExercise(index: Int, targetSets: Int, targetReps: String, restSeconds: Int) {
        _uiState.update { current ->
            if (index in current.exercises.indices) {
                val updated = current.exercises.toMutableList()
                updated[index] = updated[index].copy(
                    targetSets = targetSets.coerceIn(1, 15),
                    targetReps = targetReps,
                    restSeconds = restSeconds.coerceIn(0, 600)
                )
                current.copy(exercises = updated)
            } else current
        }
    }

    fun loadRoutineForEditing(routine: CustomWorkoutRoutine) {
        val draftItems = routine.exercises.mapNotNull { ex ->
            val catalogEx = ExerciseCatalog.getById(ex.exerciseCatalogId)
            catalogEx?.let {
                DraftExerciseItem(
                    exercise = it,
                    targetSets = ex.targetSets,
                    targetReps = ex.targetRepsOrDuration,
                    restSeconds = ex.restSeconds
                )
            }
        }
        _uiState.update {
            it.copy(
                editingRoutineId = routine.id,
                name = routine.name,
                description = routine.description,
                targetMuscles = routine.targetMuscles.toSet(),
                exercises = draftItems,
                errorMessage = null
            )
        }
    }

    fun saveRoutine(onSuccess: (String) -> Unit) {
        val current = _uiState.value
        val trimmedName = current.name.trim()
        if (trimmedName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter a routine name.") }
            return
        }
        if (current.exercises.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Add at least one exercise to the routine.") }
            return
        }

        effectiveScope.launch {
            val routineId = current.editingRoutineId ?: UUID.randomUUID().toString()
            val routineExercises = current.exercises.mapIndexed { exIdx, draft ->
                val exId = UUID.randomUUID().toString()
                val sets = (1..draft.targetSets).map { setNum ->
                    CustomRoutineSet(
                        id = UUID.randomUUID().toString(),
                        routineExerciseId = exId,
                        setNumber = setNum,
                        targetWeightGrams = null,
                        targetReps = if (draft.exercise.mode == ExerciseMode.Reps) {
                            defaultRepetitionTarget(draft.targetReps) ?: 10
                        } else null,
                        targetDurationSeconds = when (draft.exercise.mode) {
                            ExerciseMode.Duration, ExerciseMode.Hold -> defaultDurationTargetSeconds(draft.targetReps)
                            else -> null
                        }
                    )
                }
                CustomRoutineExercise(
                    id = exId,
                    routineId = routineId,
                    exerciseCatalogId = draft.exercise.id,
                    exerciseName = draft.exercise.name,
                    displayOrder = exIdx,
                    targetSets = draft.targetSets,
                    targetRepsOrDuration = draft.targetReps,
                    restSeconds = draft.restSeconds,
                    sets = sets
                )
            }

            val routine = CustomWorkoutRoutine(
                id = routineId,
                name = trimmedName,
                description = current.description.trim(),
                targetMuscles = current.targetMuscles.toList(),
                equipment = current.exercises.map { it.exercise.equipment }.distinct().joinToString(),
                difficulty = Difficulty.Intermediate,
                estimatedMinutes = current.exercises.sumOf { it.targetSets * 2 + (it.targetSets * it.restSeconds / 60) }.coerceAtLeast(15),
                isCustom = true,
                exercises = routineExercises
            )

            routineRepository.saveCustomRoutine(routine)
            resetDraft()
            onSuccess(routineId)
        }
    }

    fun deleteRoutine(routineId: String) {
        effectiveScope.launch {
            routineRepository.deleteCustomRoutine(routineId)
        }
    }

    fun resetDraft() {
        _uiState.update {
            it.copy(
                editingRoutineId = null,
                name = "",
                description = "",
                targetMuscles = emptySet(),
                exercises = emptyList(),
                errorMessage = null
            )
        }
    }
}
