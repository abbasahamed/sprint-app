package com.sprint.health.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.workout.WorkoutRepository
import com.sprint.health.data.workout.WorkoutSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkoutHistoryUiState(
    val isLoading: Boolean = true,
    val completedWorkouts: List<WorkoutSession> = emptyList(),
    val selectedWorkout: WorkoutSession? = null
)

class WorkoutHistoryViewModel(
    private val workoutRepository: WorkoutRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutHistoryUiState())
    val uiState: StateFlow<WorkoutHistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            workoutRepository.getCompletedWorkouts().collect { workouts ->
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        completedWorkouts = workouts,
                        selectedWorkout = current.selectedWorkout?.let { selected ->
                            workouts.find { it.id == selected.id }
                        }
                    )
                }
            }
        }
    }

    fun selectWorkout(workoutId: String) {
        viewModelScope.launch {
            val snapshot = workoutRepository.getCompletedWorkoutSnapshot(workoutId)
            _uiState.update { it.copy(selectedWorkout = snapshot) }
        }
    }

    fun clearSelectedWorkout() {
        _uiState.update { it.copy(selectedWorkout = null) }
    }

    fun deleteWorkout(workoutId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            workoutRepository.deleteCompletedWorkout(workoutId)
            _uiState.update { current ->
                if (current.selectedWorkout?.id == workoutId) {
                    current.copy(selectedWorkout = null)
                } else current
            }
            onDeleted()
        }
    }

    fun updateNotes(workoutId: String, notes: String?) {
        viewModelScope.launch {
            workoutRepository.updateSessionNotes(workoutId, notes)
            selectWorkout(workoutId)
        }
    }

    fun updateTitle(workoutId: String, title: String) {
        viewModelScope.launch {
            workoutRepository.updateSessionTitle(workoutId, title)
            selectWorkout(workoutId)
        }
    }

    fun updateSet(
        workoutId: String,
        setId: String,
        weightGrams: Int?,
        reps: Int?,
        durationSeconds: Int?,
        distanceMeters: Int?,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = workoutRepository.updateHistoricalSet(
                sessionId = workoutId,
                setId = setId,
                weightGrams = weightGrams,
                reps = reps,
                durationSeconds = durationSeconds,
                distanceMeters = distanceMeters
            )
            if (result.isSuccess) {
                selectWorkout(workoutId)
                onResult(Result.success(Unit))
            } else {
                onResult(Result.failure(result.exceptionOrNull() ?: Exception("Update failed")))
            }
        }
    }

    fun deleteSet(
        workoutId: String,
        setId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = workoutRepository.deleteHistoricalSet(workoutId, setId)
            if (result.isSuccess) {
                selectWorkout(workoutId)
                onResult(Result.success(Unit))
            } else {
                onResult(Result.failure(result.exceptionOrNull() ?: Exception("Delete failed")))
            }
        }
    }
}
