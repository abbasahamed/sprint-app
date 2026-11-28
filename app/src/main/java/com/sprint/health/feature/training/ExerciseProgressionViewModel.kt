package com.sprint.health.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.workout.ExerciseProgression
import com.sprint.health.data.workout.WorkoutRepository
import com.sprint.health.data.workout.WorkoutSetCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseProgressionUiState(
    val isLoading: Boolean = false,
    val progression: ExerciseProgression? = null,
    val estimated1RMKg: Double? = null
)

class ExerciseProgressionViewModel(
    private val workoutRepository: WorkoutRepository,
    private val customScope: CoroutineScope? = null
) : ViewModel() {

    private val effectiveScope: CoroutineScope get() = customScope ?: viewModelScope
    private val _uiState = MutableStateFlow(ExerciseProgressionUiState())
    val uiState: StateFlow<ExerciseProgressionUiState> = _uiState.asStateFlow()

    fun loadProgression(exerciseCatalogId: String, exerciseName: String) {
        _uiState.update { it.copy(isLoading = true) }
        effectiveScope.launch {
            val prog = workoutRepository.getExerciseProgression(exerciseCatalogId, exerciseName)

            // Calculate best estimated 1RM across all completed sets in history
            // Constraints: externally loaded exercises only (not bodyweight/cardio),
            // working sets only (setCategory != WARMUP), and reps strictly in 1..10.
            val catalogEx = ExerciseCatalog.getById(exerciseCatalogId)
            val isExternallyLoaded = catalogEx != null &&
                !catalogEx.equipment.equals("Bodyweight", ignoreCase = true) &&
                catalogEx.mode == ExerciseMode.Reps

            var best1RMKg: Double? = null
            if (isExternallyLoaded) {
                for (history in prog.history) {
                    for (set in history.sets) {
                        if (set.setCategory == WorkoutSetCategory.WARMUP) continue
                        val weightKg = (set.weightGrams ?: 0) / 1000.0
                        val reps = set.reps ?: 0
                        if (weightKg > 0.0 && reps in 1..10) {
                            val est = if (reps == 1) weightKg else weightKg * (1.0 + reps / 30.0)
                            if (best1RMKg == null || est > best1RMKg) {
                                best1RMKg = est
                            }
                        }
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    progression = prog,
                    estimated1RMKg = best1RMKg
                )
            }
        }
    }
}
