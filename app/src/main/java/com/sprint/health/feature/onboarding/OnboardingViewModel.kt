package com.sprint.health.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.data.auth.OnboardingDraft
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.feature.auth.AuthViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import kotlin.math.roundToInt

sealed interface OnboardingStep {
    object PersonalDetails : OnboardingStep   // Step 1
    object BodyMeasurements : OnboardingStep  // Step 2
    object FitnessGoals : OnboardingStep     // Step 3
    object Targets : OnboardingStep          // Step 4
    object ActivitySource : OnboardingStep   // Step 5
    object Review : OnboardingStep           // Step 6

    val stepNumber: Int
        get() = when (this) {
            PersonalDetails -> 1
            BodyMeasurements -> 2
            FitnessGoals -> 3
            Targets -> 4
            ActivitySource -> 5
            Review -> 6
        }
}

data class OnboardingUiState(
    val currentStep: OnboardingStep = OnboardingStep.PersonalDetails,
    val totalSteps: Int = 6,

    // Step 1: Personal Details
    val displayName: String = "",
    val birthYear: String = "",
    val birthMonth: String = "",
    val birthDay: String = "",
    val birthDateError: String? = null,

    // Step 2: Body Measurements
    val preferredUnits: String = "METRIC", // METRIC or IMPERIAL
    val heightCmInput: String = "",
    val heightFtInput: String = "",
    val heightInInput: String = "",
    val weightKgInput: String = "",
    val weightLbsInput: String = "",
    val measurementError: String? = null,

    // Step 3: Fitness Goals
    val selectedGoals: Set<String> = setOf(FitnessGoalIds.STAY_ACTIVE),

    // Step 4: Daily & Weekly Targets
    val stepTarget: Long = 10_000L,
    val hydrationTargetMl: Int = 2_500,
    val weeklyWorkoutTarget: Int = 3, // 0 = None

    // Step 5: Activity Source
    val selectedSource: String = "LATER", // "HEALTH_CONNECT", "PHONE_RECORDING", "LATER"

    // Action state
    val isSaving: Boolean = false,
    val errorMessage: String? = null
) {
    val stepNumber: Int get() = currentStep.stepNumber

    val calculatedDateOfBirth: LocalDate?
        get() {
            val y = birthYear.toIntOrNull() ?: return null
            val m = birthMonth.toIntOrNull() ?: return null
            val d = birthDay.toIntOrNull() ?: return null
            return try {
                LocalDate.of(y, m, d)
            } catch (e: Exception) {
                null
            }
        }

    val calculatedAge: Int?
        get() = calculatedDateOfBirth?.let {
            val today = LocalDate.now()
            if (it.isAfter(today)) null else Period.between(it, today).years
        }

    val canonicalHeightMm: Int?
        get() {
            return if (preferredUnits == "METRIC") {
                val cm = heightCmInput.toDoubleOrNull() ?: return null
                (cm * 10).roundToInt()
            } else {
                val ft = heightFtInput.toIntOrNull() ?: return null
                val inches = heightInInput.toDoubleOrNull() ?: 0.0
                val totalInches = (ft * 12) + inches
                (totalInches * 25.4).roundToInt()
            }
        }

    val canonicalWeightGrams: Int?
        get() {
            return if (preferredUnits == "METRIC") {
                val kg = weightKgInput.toDoubleOrNull() ?: return null
                (kg * 1000).roundToInt()
            } else {
                val lbs = weightLbsInput.toDoubleOrNull() ?: return null
                // 1 lb = 453.59237 grams
                (lbs * 453.59237).roundToInt()
            }
        }
}

class OnboardingViewModel(
    val session: AuthSession,
    val initialProfile: UserProfile,
    private val profileRepository: AccountProfileRepository?,
    private val authViewModel: AuthViewModel
) : ViewModel() {

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        restoreDraftIfAvailable()
    }

    private fun createInitialState(): OnboardingUiState {
        val fallbackName = initialProfile.displayName
            ?: session.email.substringBefore("@").replace(".", " ")
                .split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

        return OnboardingUiState(
            displayName = fallbackName,
            preferredUnits = initialProfile.preferredUnits
        )
    }

    private fun restoreDraftIfAvailable() {
        val draft = profileRepository?.getDraft() ?: return
        val step = when (draft.step) {
            1 -> OnboardingStep.PersonalDetails
            2 -> OnboardingStep.BodyMeasurements
            3 -> OnboardingStep.FitnessGoals
            4 -> OnboardingStep.Targets
            5 -> OnboardingStep.ActivitySource
            6 -> OnboardingStep.Review
            else -> OnboardingStep.PersonalDetails
        }

        var year = ""
        var month = ""
        var day = ""
        if (!draft.dateOfBirth.isNullOrBlank()) {
            val parts = draft.dateOfBirth.split("-")
            if (parts.size == 3) {
                year = parts[0]
                month = parts[1].trimStart('0')
                day = parts[2].trimStart('0')
            }
        }

        var heightCm = ""
        var heightFt = ""
        var heightIn = ""
        if (draft.heightMm != null) {
            if (draft.preferredUnits == "METRIC") {
                heightCm = (draft.heightMm / 10.0).toString()
            } else {
                val totalInches = draft.heightMm / 25.4
                val feet = (totalInches / 12).toInt()
                val inches = (totalInches % 12).roundToInt()
                heightFt = feet.toString()
                heightIn = inches.toString()
            }
        }

        var weightKg = ""
        var weightLbs = ""
        if (draft.weightGrams != null) {
            if (draft.preferredUnits == "METRIC") {
                weightKg = (draft.weightGrams / 1000.0).toString()
            } else {
                val lbs = draft.weightGrams / 453.59237
                weightLbs = "%.1f".format(java.util.Locale.US, lbs)
            }
        }

        _uiState.update { current ->
            current.copy(
                currentStep = step,
                displayName = draft.displayName.ifBlank { current.displayName },
                birthYear = year,
                birthMonth = month,
                birthDay = day,
                preferredUnits = draft.preferredUnits,
                heightCmInput = heightCm,
                heightFtInput = heightFt,
                heightInInput = heightIn,
                weightKgInput = weightKg,
                weightLbsInput = weightLbs,
                selectedGoals = if (draft.fitnessGoals.isNotEmpty()) draft.fitnessGoals.toSet() else current.selectedGoals,
                stepTarget = draft.stepGoal,
                hydrationTargetMl = draft.hydrationGoalMl,
                weeklyWorkoutTarget = draft.weeklyWorkoutTarget,
                selectedSource = draft.activitySource ?: "LATER"
            )
        }
    }

    private fun persistDraft() {
        val s = _uiState.value
        val draft = OnboardingDraft(
            step = s.stepNumber,
            displayName = s.displayName,
            dateOfBirth = s.calculatedDateOfBirth?.toString(),
            heightMm = s.canonicalHeightMm,
            weightGrams = s.canonicalWeightGrams,
            preferredUnits = s.preferredUnits,
            fitnessGoals = s.selectedGoals.toList(),
            stepGoal = s.stepTarget,
            hydrationGoalMl = s.hydrationTargetMl,
            weeklyWorkoutTarget = s.weeklyWorkoutTarget,
            activitySource = s.selectedSource
        )
        profileRepository?.saveDraft(draft)
    }

    // Step 1: Personal Details
    fun updateDisplayName(name: String) {
        _uiState.update { it.copy(displayName = name, errorMessage = null) }
    }

    fun updateBirthDate(year: String, month: String, day: String) {
        _uiState.update {
            it.copy(
                birthYear = year.filter { c -> c.isDigit() }.take(4),
                birthMonth = month.filter { c -> c.isDigit() }.take(2),
                birthDay = day.filter { c -> c.isDigit() }.take(2),
                birthDateError = null
            )
        }
    }

    fun validatePersonalDetails(): Boolean {
        val s = _uiState.value
        if (s.displayName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter your display name.") }
            return false
        }

        // Validate birth date if partially or fully entered
        if (s.birthYear.isNotBlank() || s.birthMonth.isNotBlank() || s.birthDay.isNotBlank()) {
            val date = s.calculatedDateOfBirth
            if (date == null) {
                _uiState.update { it.copy(birthDateError = "Please enter a valid calendar date (DD/MM/YYYY).") }
                return false
            }
            val today = LocalDate.now()
            if (date.isAfter(today)) {
                _uiState.update { it.copy(birthDateError = "Date of birth cannot be in the future.") }
                return false
            }
            val age = Period.between(date, today).years
            if (age < 13) {
                _uiState.update { it.copy(birthDateError = "Sprint requires athletes to be at least 13 years old.") }
                return false
            }
            if (age > 120) {
                _uiState.update { it.copy(birthDateError = "Please enter a realistic date of birth.") }
                return false
            }
        }
        return true
    }

    // Step 2: Body Measurements
    fun updatePreferredUnits(units: String) {
        _uiState.update { current ->
            current.copy(preferredUnits = units, measurementError = null)
        }
    }

    fun updateHeight(cm: String = "", ft: String = "", inches: String = "") {
        _uiState.update {
            it.copy(
                heightCmInput = cm,
                heightFtInput = ft,
                heightInInput = inches,
                measurementError = null
            )
        }
    }

    fun updateWeight(kg: String = "", lbs: String = "") {
        _uiState.update {
            it.copy(
                weightKgInput = kg,
                weightLbsInput = lbs,
                measurementError = null
            )
        }
    }

    fun validateBodyMeasurements(): Boolean {
        val s = _uiState.value
        val heightMm = s.canonicalHeightMm
        if (heightMm != null) {
            val cm = heightMm / 10.0
            if (cm < 50.0 || cm > 300.0) {
                _uiState.update { it.copy(measurementError = "Height must be between 50 cm and 300 cm.") }
                return false
            }
        }

        val weightGrams = s.canonicalWeightGrams
        if (weightGrams != null) {
            if (weightGrams < 20_000 || weightGrams > 350_000) {
                _uiState.update { it.copy(measurementError = "Body weight must be between 20 kg (44 lbs) and 350 kg (770 lbs).") }
                return false
            }
        }
        return true
    }

    // Step 3: Fitness Goals
    fun toggleGoal(goalId: String) {
        _uiState.update { current ->
            val set = current.selectedGoals.toMutableSet()
            if (set.contains(goalId)) {
                if (set.size > 1) set.remove(goalId) // Keep at least one goal
            } else {
                set.add(goalId)
            }
            current.copy(selectedGoals = set)
        }
    }

    // Step 4: Daily & Weekly Targets
    fun updateStepTarget(steps: Long) {
        val clamped = steps.coerceIn(1_000L, 100_000L)
        _uiState.update { it.copy(stepTarget = clamped) }
    }

    fun updateHydrationTarget(ml: Int) {
        val clamped = ml.coerceIn(500, 10_000)
        _uiState.update { it.copy(hydrationTargetMl = clamped) }
    }

    fun updateWeeklyWorkoutTarget(sessions: Int) {
        val clamped = sessions.coerceIn(0, 14)
        _uiState.update { it.copy(weeklyWorkoutTarget = clamped) }
    }

    // Step 5: Activity Source
    fun selectActivitySource(source: String) {
        _uiState.update { it.copy(selectedSource = source) }
    }

    // Navigation
    fun nextStep(): Boolean {
        val current = _uiState.value.currentStep
        when (current) {
            OnboardingStep.PersonalDetails -> {
                if (!validatePersonalDetails()) return false
                _uiState.update { it.copy(currentStep = OnboardingStep.BodyMeasurements, errorMessage = null) }
            }
            OnboardingStep.BodyMeasurements -> {
                if (!validateBodyMeasurements()) return false
                _uiState.update { it.copy(currentStep = OnboardingStep.FitnessGoals, errorMessage = null) }
            }
            OnboardingStep.FitnessGoals -> {
                _uiState.update { it.copy(currentStep = OnboardingStep.Targets, errorMessage = null) }
            }
            OnboardingStep.Targets -> {
                _uiState.update { it.copy(currentStep = OnboardingStep.ActivitySource, errorMessage = null) }
            }
            OnboardingStep.ActivitySource -> {
                _uiState.update { it.copy(currentStep = OnboardingStep.Review, errorMessage = null) }
            }
            OnboardingStep.Review -> {
                // Done via completeSetup()
            }
        }
        persistDraft()
        return true
    }

    fun skipStep() {
        val current = _uiState.value.currentStep
        when (current) {
            OnboardingStep.BodyMeasurements -> {
                // Clear inputs if skipped
                _uiState.update {
                    it.copy(
                        heightCmInput = "",
                        heightFtInput = "",
                        heightInInput = "",
                        weightKgInput = "",
                        weightLbsInput = "",
                        measurementError = null,
                        currentStep = OnboardingStep.FitnessGoals
                    )
                }
            }
            OnboardingStep.ActivitySource -> {
                _uiState.update {
                    it.copy(
                        selectedSource = "LATER",
                        currentStep = OnboardingStep.Review
                    )
                }
            }
            else -> nextStep()
        }
        persistDraft()
    }

    fun previousStep(): Boolean {
        val current = _uiState.value.currentStep
        when (current) {
            OnboardingStep.PersonalDetails -> return false
            OnboardingStep.BodyMeasurements -> _uiState.update { it.copy(currentStep = OnboardingStep.PersonalDetails) }
            OnboardingStep.FitnessGoals -> _uiState.update { it.copy(currentStep = OnboardingStep.BodyMeasurements) }
            OnboardingStep.Targets -> _uiState.update { it.copy(currentStep = OnboardingStep.FitnessGoals) }
            OnboardingStep.ActivitySource -> _uiState.update { it.copy(currentStep = OnboardingStep.Targets) }
            OnboardingStep.Review -> _uiState.update { it.copy(currentStep = OnboardingStep.ActivitySource) }
        }
        persistDraft()
        return true
    }

    fun goToStep(step: OnboardingStep) {
        _uiState.update { it.copy(currentStep = step) }
        persistDraft()
    }

    fun completeSetup(onSuccess: () -> Unit) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }

        val s = _uiState.value
        val updatedProfile = UserProfile(
            id = session.userId,
            displayName = s.displayName.trim(),
            dateOfBirth = s.calculatedDateOfBirth?.toString(),
            heightMm = s.canonicalHeightMm,
            preferredUnits = s.preferredUnits,
            fitnessGoals = s.selectedGoals.toList(),
            weeklyWorkoutTarget = s.weeklyWorkoutTarget,
            onboardingCompleted = true,
            recordVersion = initialProfile.recordVersion + 1
        )

        authViewModel.completeOnboarding(
            profile = updatedProfile,
            initialWeightGrams = s.canonicalWeightGrams,
            stepGoal = s.stepTarget,
            hydrationGoalMl = s.hydrationTargetMl
        ) { result ->
            result.fold(
                onSuccess = {
                    profileRepository?.clearDraft()
                    _uiState.update { it.copy(isSaving = false) }
                    onSuccess()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "Failed to save profile. Please try again."
                        )
                    }
                }
            )
        }
    }
}
