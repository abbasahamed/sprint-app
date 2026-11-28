package com.sprint.health.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.auth.AuthError
import com.sprint.health.data.auth.AuthRepository
import com.sprint.health.data.auth.AuthState
import com.sprint.health.data.auth.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(
    val authRepository: AuthRepository,
    private val ownsRepository: Boolean = true
) : ViewModel() {

    override fun onCleared() {
        authRepository.invalidateInFlightAuthentication(keepApplicationAccount = !ownsRepository)
        super.onCleared()
    }

    val authState: StateFlow<AuthState> = authRepository.authState

    private val _isGuestMode = MutableStateFlow(false)
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    fun register(email: String, password: String) {
        viewModelScope.launch {
            _uiNotice.value = null
            authRepository.register(email, password)
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _uiNotice.value = null
            authRepository.login(email, password)
        }
    }

    fun loginWithGoogle(idToken: String, nonce: String? = null) {
        viewModelScope.launch {
            _uiNotice.value = null
            authRepository.loginWithGoogle(idToken, nonce)
        }
    }

    fun sendPasswordReset(email: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            _uiNotice.value = null
            val result = authRepository.sendPasswordReset(email)
            if (result.isSuccess) {
                _uiNotice.value = "Password reset instructions sent to $email."
            }
            onResult(result)
        }
    }

    fun handleAuthCallback(uri: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val result = authRepository.handleAuthCallback(uri)
            if (result.isFailure) _uiNotice.value = "This sign-in link is unavailable. Request a new email on this device."
            onComplete(result.isSuccess)
        }
    }

    fun resendConfirmationEmail(email: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            _uiNotice.value = null
            val result = authRepository.resendConfirmationEmail(email)
            if (result.isSuccess) {
                _uiNotice.value = "Verification email resent to $email."
            }
            onResult(result)
        }
    }

    fun resetPassword(newPassword: String, accessToken: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _uiNotice.value = null
            val result = authRepository.resetPassword(newPassword, accessToken)
            onComplete(result.isSuccess)
        }
    }

    fun completeOnboarding(
        profile: UserProfile,
        initialWeightGrams: Int? = null,
        stepGoal: Long = 10_000L,
        hydrationGoalMl: Int = 2_500,
        onResult: (Result<UserProfile>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiNotice.value = null
            val result = authRepository.completeOnboarding(
                profile = profile,
                initialWeightGrams = initialWeightGrams,
                stepGoal = stepGoal,
                hydrationGoalMl = hydrationGoalMl
            )
            onResult(result)
        }
    }

    fun updateProfile(profile: UserProfile, baseline: UserProfile? = null, onResult: (Result<UserProfile>) -> Unit = {}) {
        viewModelScope.launch {
            _uiNotice.value = null
            val result = authRepository.updateProfile(profile, baseline)
            onResult(result)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _uiNotice.value = null
            _isGuestMode.value = false
            authRepository.signOut()
        }
    }

    fun continueAsGuest() {
        _isGuestMode.value = true
    }

    fun exitGuestMode() {
        _isGuestMode.value = false
    }

    fun clearError() {
        _uiNotice.value = null
        authRepository.clearError()
    }
}

