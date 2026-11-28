package com.sprint.health.feature.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.repository.WeightUnitPreferenceRepository
import com.sprint.health.data.workout.CustomWorkoutRoutine
import com.sprint.health.data.workout.PreviousSetPerformance
import com.sprint.health.data.workout.RoutineRepository
import com.sprint.health.data.workout.WorkoutMeasurementType
import com.sprint.health.data.workout.WorkoutRepository
import com.sprint.health.data.workout.WorkoutSession
import com.sprint.health.data.workout.WorkoutSet
import com.sprint.health.data.workout.WorkoutStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

class TrainingViewModel(
    private val workoutRepository: WorkoutRepository? = null,
    private val routineRepository: RoutineRepository? = null,
    private val weightUnitPreferenceRepository: WeightUnitPreferenceRepository? = null,
    private val profileRepository: com.sprint.health.data.account.AccountProfileRepository? = null,
    private val customScope: CoroutineScope? = null
) : ViewModel() {

    constructor(customScope: CoroutineScope?) : this(
        workoutRepository = null,
        routineRepository = null,
        weightUnitPreferenceRepository = null,
        profileRepository = null,
        customScope = customScope
    )

    private val effectiveScope: CoroutineScope get() = customScope ?: viewModelScope
    private val _uiState = MutableStateFlow(TrainingUiState())
    val uiState: StateFlow<TrainingUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var restTimerJob: Job? = null

    // For in-memory fallback
    private var startNanoTime: Long = 0L
    private var accumulatedNanos: Long = 0L
    private var isTimerRunning: Boolean = false

    init {
        // Observe custom routines if repository provided
        if (routineRepository != null) {
            effectiveScope.launch {
                routineRepository.getCustomRoutines().collect { customRoutines ->
                    _uiState.update { it.copy(customRoutines = customRoutines) }
                }
            }
        }

        // Observe weight unit preference if provided
        if (weightUnitPreferenceRepository != null) {
            effectiveScope.launch {
                weightUnitPreferenceRepository.weightUnit.collect { unit ->
                    _uiState.update { it.copy(weightUnit = unit) }
                }
            }
        }

        // Observe profile weekly target if provided
        if (profileRepository != null) {
            effectiveScope.launch {
                profileRepository.profile.collect { prof ->
                    _uiState.update { it.copy(weeklyWorkoutTarget = prof?.weeklyWorkoutTarget) }
                }
            }
        }

        // Observe completed workouts to calculate current weekly sessions
        if (workoutRepository != null) {
            effectiveScope.launch {
                workoutRepository.getCompletedWorkouts().collect { workouts ->
                    val today = LocalDate.now()
                    val weekStart = today.minusDays(today.dayOfWeek.value.toLong() - 1)
                    val weekEnd = weekStart.plusDays(6)
                    val count = workouts.count { w ->
                        !w.localDate.isBefore(weekStart) && !w.localDate.isAfter(weekEnd)
                    }
                    _uiState.update { it.copy(weeklyCompletedWorkouts = count) }
                }
            }
        }

        // Observe active session from Room database if repository provided
        if (workoutRepository != null) {
            effectiveScope.launch {
                workoutRepository.getActiveSession().collect { session ->
                    _uiState.update { current ->
                        current.copy(
                            activeWorkoutSession = session,
                            workoutTitleDraft = current.workoutTitleDraft.takeIf { current.activeWorkoutSession?.id == session?.id },
                            activeSession = session?.toLegacyActiveSession()
                        )
                    }

                    if (session != null) {
                        // Fetch previous performances for each exercise in session
                        loadPreviousPerformances(session)

                        if (session.status == WorkoutStatus.ACTIVE) {
                            val now = System.currentTimeMillis()
                            val gapMs = if (session.lastActiveEpochMs != null) now - session.lastActiveEpochMs else 0L
                            // Discontinuity/long absence protection: if app was dead for > 4 hours, auto-pause
                            if (gapMs > 4 * 3600 * 1000L) {
                                effectiveScope.launch {
                                    workoutRepository.updateSessionStatus(session.id, WorkoutStatus.PAUSED, session.elapsedSeconds)
                                }
                                stopTimerTicker()
                            } else {
                                startPersistentTimerTicker(session)
                            }
                        } else {
                            stopTimerTicker()
                        }
                    } else {
                        stopTimerTicker()
                    }
                }
            }
        }
    }

    private fun loadPreviousPerformances(session: WorkoutSession) {
        val repo = workoutRepository ?: return
        effectiveScope.launch {
            val perfMap = mutableMapOf<String, List<PreviousSetPerformance>>()
            for (exercise in session.exercises) {
                val perfs = repo.getPreviousPerformance(exercise.exerciseCatalogId)
                perfMap[exercise.exerciseCatalogId] = perfs
            }
            _uiState.update { it.copy(previousPerformances = perfMap) }
        }
    }

    private fun startPersistentTimerTicker(session: WorkoutSession) {
        if (timerJob?.isActive == true) return
        timerJob = effectiveScope.launch {
            while (isActive) {
                delay(1000L)
                val currentSession = _uiState.value.activeWorkoutSession ?: break
                if (currentSession.status == WorkoutStatus.ACTIVE) {
                    val additional = if (currentSession.lastActiveEpochMs != null) {
                        val delta = (System.currentTimeMillis() - currentSession.lastActiveEpochMs) / 1000L
                        delta.coerceIn(0L, 14400L) // Defensive cap against clock changes/reboots
                    } else 0L
                    val currentElapsed = currentSession.elapsedSeconds + additional

                    _uiState.update { current ->
                        current.copy(
                            activeSession = current.activeSession?.copy(elapsedSeconds = currentElapsed)
                        )
                    }
                }
            }
        }
    }

    private fun stopTimerTicker() {
        timerJob?.cancel()
        timerJob = null
    }

    // --- Search & Filters ---

    fun selectMuscle(muscle: MuscleGroup) {
        _uiState.update { current ->
            current.copy(
                selectedMuscle = muscle,
                filteredExercises = ExerciseCatalog.filter(muscle, current.searchQuery)
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                filteredExercises = ExerciseCatalog.filter(current.selectedMuscle, query)
            )
        }
    }

    fun clearSearch() {
        setSearchQuery("")
    }

    // --- Starting Workouts ---

    fun startWorkout(routine: WorkoutRoutine) {
        if (workoutRepository != null) {
            effectiveScope.launch {
                val session = workoutRepository.startFromRoutine(routine)
                loadPreviousPerformances(session)
            }
        } else {
            startInMemoryWorkout(routine)
        }
    }

    fun startEmptyWorkout(title: String = "Quick Workout") {
        if (workoutRepository != null) {
            effectiveScope.launch {
                workoutRepository.startEmptySession(title)
            }
        }
    }

    fun startCustomRoutineWorkout(customRoutine: CustomWorkoutRoutine) {
        if (workoutRepository != null) {
            effectiveScope.launch {
                val session = workoutRepository.startFromCustomRoutine(customRoutine)
                loadPreviousPerformances(session)
            }
        }
    }

    fun startExerciseWorkout(exercise: Exercise) {
        if (workoutRepository != null) {
            effectiveScope.launch {
                val session = workoutRepository.startEmptySession(title = exercise.name)
                val measurementType = when (exercise.mode) {
                    ExerciseMode.Duration, ExerciseMode.Hold -> WorkoutMeasurementType.DURATION
                    ExerciseMode.Distance -> WorkoutMeasurementType.DISTANCE_AND_TIME
                    else -> if (exercise.equipment.equals("Bodyweight", ignoreCase = true)) {
                        WorkoutMeasurementType.BODYWEIGHT_REPS
                    } else {
                        WorkoutMeasurementType.WEIGHT_AND_REPS
                    }
                }
                val added = workoutRepository.addExerciseToSession(
                    sessionId = session.id,
                    exerciseCatalogId = exercise.id,
                    name = exercise.name,
                    measurementType = measurementType
                )
                // Add default sets
                repeat(exercise.defaultSets.coerceIn(1, 10)) {
                    workoutRepository.addSetToExercise(
                        exerciseId = added.id,
                        weightGrams = null,
                        reps = exercise.defaultRepsOrDuration.filter { it.isDigit() }.toIntOrNull() ?: 10
                    )
                }
                loadPreviousPerformances(session)
            }
        } else {
            val customRoutine = WorkoutRoutine(
                id = "custom_${exercise.id}",
                name = exercise.name,
                description = exercise.description,
                targetMuscles = listOf(exercise.primaryMuscle),
                equipment = exercise.equipment,
                difficulty = exercise.difficulty,
                estimatedMinutes = 15,
                exercises = listOf(RoutineExerciseConfig(exercise.id, exercise.defaultSets, exercise.defaultRepsOrDuration, exercise.defaultRestSeconds))
            )
            startInMemoryWorkout(customRoutine)
        }
    }

    // --- Active Workout Exercise & Set Operations ---

    fun addExerciseToActiveWorkout(exercise: Exercise) {
        val repo = workoutRepository ?: return
        val session = _uiState.value.activeWorkoutSession ?: return
        effectiveScope.launch {
            val measurementType = when (exercise.mode) {
                ExerciseMode.Duration, ExerciseMode.Hold -> WorkoutMeasurementType.DURATION
                ExerciseMode.Distance -> WorkoutMeasurementType.DISTANCE_AND_TIME
                else -> if (exercise.equipment.equals("Bodyweight", ignoreCase = true)) {
                    WorkoutMeasurementType.BODYWEIGHT_REPS
                } else {
                    WorkoutMeasurementType.WEIGHT_AND_REPS
                }
            }
            val added = repo.addExerciseToSession(
                sessionId = session.id,
                exerciseCatalogId = exercise.id,
                name = exercise.name,
                measurementType = measurementType
            )
            // Add default sets
            repeat(exercise.defaultSets.coerceIn(1, 5)) {
                repo.addSetToExercise(
                    exerciseId = added.id,
                    weightGrams = null,
                    reps = exercise.defaultRepsOrDuration.filter { it.isDigit() }.toIntOrNull() ?: 10
                )
            }
            // Load previous performance for this exercise
            val perfs = repo.getPreviousPerformance(exercise.id)
            _uiState.update { current ->
                current.copy(
                    previousPerformances = current.previousPerformances + (exercise.id to perfs)
                )
            }
        }
    }

    fun removeExercise(exerciseId: String) {
        val repo = workoutRepository ?: return
        effectiveScope.launch {
            repo.removeExerciseFromSession(exerciseId)
        }
    }

    fun addSet(exerciseId: String) {
        val repo = workoutRepository ?: return
        effectiveScope.launch {
            repo.addSetToExercise(exerciseId)
        }
    }

    fun removeSet(setId: String) {
        val repo = workoutRepository ?: return
        effectiveScope.launch {
            repo.removeSet(setId)
        }
    }

    fun updateSet(set: WorkoutSet) {
        val repo = workoutRepository ?: return
        effectiveScope.launch {
            repo.updateSet(set)
        }
    }

    fun toggleSetComplete(set: WorkoutSet, isCompleted: Boolean, restSeconds: Int = 60) {
        val repo = workoutRepository ?: return
        effectiveScope.launch {
            repo.toggleSetCompletion(set.id, isCompleted)
            if (isCompleted) {
                startRestTimer(restSeconds)
            } else {
                skipRestTimer()
            }
        }
    }

    fun editWorkoutTitleDraft(title: String?) {
        _uiState.update { it.copy(workoutTitleDraft = title) }
    }

    fun editSummaryNotes(notes: String) {
        _uiState.update { it.copy(summaryNotesDraft = notes) }
        val sessionId = _uiState.value.lastSummary?.workoutSessionId ?: return
        effectiveScope.launch { workoutRepository?.updateSessionNotes(sessionId, notes) }
    }

    fun updateSessionTitle(title: String) {
        val repo = workoutRepository ?: return
        val session = _uiState.value.activeWorkoutSession ?: return
        effectiveScope.launch {
            repo.updateSessionTitle(session.id, title)
        }
    }

    fun updateSessionNotes(notes: String?) {
        val repo = workoutRepository ?: return
        val session = _uiState.value.activeWorkoutSession ?: return
        effectiveScope.launch {
            repo.updateSessionNotes(session.id, notes)
        }
    }

    // --- Rest Timer ---

    fun startRestTimer(seconds: Int) {
        restTimerJob?.cancel()
        val targetEpochMs = System.currentTimeMillis() + (seconds * 1000L)
        _uiState.update { it.copy(restTimerRemainingSeconds = seconds) }
        restTimerJob = effectiveScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val remainingSeconds = ((targetEpochMs - now + 999L) / 1000L).toInt()
                if (remainingSeconds <= 0) {
                    _uiState.update { it.copy(restTimerRemainingSeconds = null) }
                    break
                }
                _uiState.update { it.copy(restTimerRemainingSeconds = remainingSeconds) }
                delay(500L)
            }
        }
    }

    fun skipRestTimer() {
        restTimerJob?.cancel()
        restTimerJob = null
        _uiState.update { current ->
            current.copy(
                restTimerRemainingSeconds = null,
                activeSession = current.activeSession?.copy(restTimerRemainingSeconds = null)
            )
        }
    }

    // --- Pause / Resume ---

    fun togglePause() {
        if (workoutRepository != null) {
            val session = _uiState.value.activeWorkoutSession ?: return
            effectiveScope.launch {
                val additional = if (session.lastActiveEpochMs != null) {
                    maxOf(0L, (System.currentTimeMillis() - session.lastActiveEpochMs) / 1000L)
                } else 0L
                val currentElapsed = session.elapsedSeconds + additional

                if (session.status == WorkoutStatus.ACTIVE) {
                    workoutRepository.updateSessionStatus(session.id, WorkoutStatus.PAUSED, currentElapsed)
                } else {
                    workoutRepository.updateSessionStatus(session.id, WorkoutStatus.ACTIVE, currentElapsed)
                }
            }
        } else {
            // In-memory pause
            val session = _uiState.value.activeSession ?: return
            if (session.isPaused) {
                startNanoTime = System.nanoTime()
                isTimerRunning = true
                _uiState.update { it.copy(activeSession = session.copy(isPaused = false)) }
            } else {
                accumulatedNanos += (System.nanoTime() - startNanoTime)
                isTimerRunning = false
                _uiState.update { it.copy(activeSession = session.copy(isPaused = true)) }
            }
        }
    }

    // --- Finish Workout ---

    fun finishWorkout(onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        if (workoutRepository != null) {
            val session = _uiState.value.activeWorkoutSession
            if (session == null) {
                onResult(false, "No active workout to finish.")
                return
            }

            val completedSetsCount = session.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
            if (completedSetsCount == 0) {
                onResult(false, "Complete at least one set before finishing the workout.")
                return
            }

            val additional = if (session.lastActiveEpochMs != null) {
                maxOf(0L, (System.currentTimeMillis() - session.lastActiveEpochMs) / 1000L)
            } else 0L
            val currentElapsed = session.elapsedSeconds + additional

            effectiveScope.launch {
                val result = workoutRepository.finishSession(session.id, currentElapsed)
                if (result.isSuccess) {
                    val finished = result.getOrThrow()
                    stopTimerTicker()
                    skipRestTimer()

                    val allSets = finished.exercises.flatMap { it.sets }.filter { it.isCompleted }
                    val totalReps = allSets.sumOf { it.reps ?: 0 }
                    val totalVolumeKg = allSets.sumOf { (it.weightGrams ?: 0).toLong() * (it.reps ?: 0) } / 1000.0

                    val summary = WorkoutSummary(
                        routineName = finished.title,
                        totalDurationSeconds = finished.elapsedSeconds,
                        totalSetsCompleted = allSets.size,
                        totalReps = totalReps,
                        totalVolumeKg = totalVolumeKg,
                        exerciseCount = finished.exercises.size,
                        workoutSessionId = finished.id
                    )

                    _uiState.update {
                        it.copy(
                            activeWorkoutSession = null,
                            activeSession = null,
                            lastSummary = summary
                        )
                    }
                    onResult(true, null)
                } else {
                    onResult(false, result.exceptionOrNull()?.message ?: "Failed to save workout.")
                }
            }
        } else {
            // In-memory finish
            val session = _uiState.value.activeSession ?: return
            stopTimerTicker()
            isTimerRunning = false

            val duration = session.elapsedSeconds
            val totalSets = session.completedSets.size
            val totalReps = session.completedSets.sumOf { it.reps }
            val totalVolume = session.completedSets.sumOf { (it.weightKg ?: 0.0) * it.reps }
            val distinctExercises = session.completedSets.map { it.exerciseId }.distinct().size

            val summary = WorkoutSummary(
                routineName = session.routine.name,
                totalDurationSeconds = duration,
                totalSetsCompleted = totalSets,
                totalReps = totalReps,
                totalVolumeKg = totalVolume,
                exerciseCount = distinctExercises.coerceAtLeast(if (totalSets > 0) 1 else 0)
            )

            _uiState.update {
                it.copy(
                    activeSession = null,
                    lastSummary = summary
                )
            }
            onResult(true, null)
        }
    }

    fun discardWorkout() {
        if (workoutRepository != null) {
            val session = _uiState.value.activeWorkoutSession ?: return
            stopTimerTicker()
            skipRestTimer()
            effectiveScope.launch {
                workoutRepository.discardSession(session.id)
                _uiState.update {
                    it.copy(
                        activeWorkoutSession = null,
                        activeSession = null
                    )
                }
            }
        } else {
            stopTimerTicker()
            isTimerRunning = false
            _uiState.update {
                it.copy(
                    activeSession = null,
                    lastSummary = null
                )
            }
        }
    }

    fun dismissSummary() {
        _uiState.update { it.copy(lastSummary = null, summaryNotesDraft = "") }
    }

    // --- In-Memory Fallback Implementation ---

    private fun startInMemoryWorkout(routine: WorkoutRoutine) {
        stopTimerTicker()
        accumulatedNanos = 0L
        startNanoTime = System.nanoTime()
        isTimerRunning = true

        val initialExercise = routine.exercises.firstOrNull()
        val totalSets = initialExercise?.targetSets ?: 3

        _uiState.update { current ->
            current.copy(
                activeSession = ActiveWorkoutSession(
                    routine = routine,
                    currentExerciseIndex = 0,
                    currentSetNumber = 1,
                    totalSetsForCurrentExercise = totalSets,
                    completedSets = emptyList(),
                    elapsedSeconds = 0L,
                    isPaused = false,
                    restTimerRemainingSeconds = null
                ),
                lastSummary = null
            )
        }

        timerJob = effectiveScope.launch {
            while (isActive) {
                delay(1000L)
                if (isTimerRunning) {
                    val currentElapsedNanos = accumulatedNanos + (System.nanoTime() - startNanoTime)
                    val seconds = (currentElapsedNanos / 1_000_000_000L).coerceAtLeast(0L)
                    _uiState.update { current ->
                        current.activeSession?.let { session ->
                            val updatedRest = session.restTimerRemainingSeconds?.let { rest ->
                                if (rest > 1) rest - 1 else null
                            }
                            current.copy(
                                activeSession = session.copy(
                                    elapsedSeconds = seconds,
                                    restTimerRemainingSeconds = updatedRest
                                )
                            )
                        } ?: current
                    }
                }
            }
        }
    }

    fun completeSet(reps: Int, weightKg: Double?) {
        val session = _uiState.value.activeSession ?: return
        val currentConfig = session.routine.exercises.getOrNull(session.currentExerciseIndex) ?: return
        val exercise = ExerciseCatalog.getById(currentConfig.exerciseId)

        val newCompletedSet = CompletedSet(
            exerciseId = currentConfig.exerciseId,
            exerciseName = exercise?.name ?: "Exercise",
            setNumber = session.currentSetNumber,
            reps = reps.coerceAtLeast(1),
            weightKg = weightKg?.takeIf { it > 0 }
        )

        val updatedCompletedSets = session.completedSets + newCompletedSet

        if (session.currentSetNumber < session.totalSetsForCurrentExercise) {
            _uiState.update {
                it.copy(
                    activeSession = session.copy(
                        currentSetNumber = session.currentSetNumber + 1,
                        completedSets = updatedCompletedSets,
                        restTimerRemainingSeconds = currentConfig.restSeconds
                    )
                )
            }
        } else {
            if (session.currentExerciseIndex + 1 < session.routine.exercises.size) {
                val nextIndex = session.currentExerciseIndex + 1
                val nextConfig = session.routine.exercises[nextIndex]
                _uiState.update {
                    it.copy(
                        activeSession = session.copy(
                            currentExerciseIndex = nextIndex,
                            currentSetNumber = 1,
                            totalSetsForCurrentExercise = nextConfig.targetSets,
                            completedSets = updatedCompletedSets,
                            restTimerRemainingSeconds = currentConfig.restSeconds
                        )
                    )
                }
            } else {
                finishWorkout()
            }
        }
    }

    private fun WorkoutSession.toLegacyActiveSession(): ActiveWorkoutSession {
        val routine = WorkoutRoutine(
            id = this.routineId ?: "workout_${this.id}",
            name = this.title,
            description = this.notes ?: "",
            targetMuscles = emptyList(),
            equipment = "Gym Equipment",
            difficulty = Difficulty.Intermediate,
            estimatedMinutes = 45,
            exercises = this.exercises.map { ex ->
                RoutineExerciseConfig(
                    exerciseId = ex.exerciseCatalogId,
                    targetSets = ex.sets.size.coerceAtLeast(3),
                    targetRepsOrDuration = "10–12",
                    restSeconds = 60
                )
            }
        )

        val completed = this.exercises.flatMap { ex ->
            ex.sets.filter { it.isCompleted }.map { s ->
                CompletedSet(
                    exerciseId = ex.exerciseCatalogId,
                    exerciseName = ex.exerciseNameSnapshot,
                    setNumber = s.setNumber,
                    reps = s.reps ?: 0,
                    weightKg = s.weightGrams?.let { it / 1000.0 }
                )
            }
        }

        return ActiveWorkoutSession(
            routine = routine,
            currentExerciseIndex = 0,
            currentSetNumber = 1,
            totalSetsForCurrentExercise = this.exercises.firstOrNull()?.sets?.size ?: 3,
            completedSets = completed,
            elapsedSeconds = this.elapsedSeconds,
            isPaused = this.status == WorkoutStatus.PAUSED,
            restTimerRemainingSeconds = _uiState.value.restTimerRemainingSeconds
        )
    }
}
