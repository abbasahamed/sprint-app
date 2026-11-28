package com.sprint.health.data.auth

data class AuthSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSeconds: Long
) {
    val isExpired: Boolean
        get() = (System.currentTimeMillis() / 1000L) >= (expiresAtEpochSeconds - 60L) // 60s buffer
}

data class UserProfile(
    val id: String,
    val displayName: String? = null,
    val dateOfBirth: String? = null, // ISO-8601 YYYY-MM-DD
    val heightMm: Int? = null, // Canonical integer millimeters (e.g. 1780 mm)
    val preferredUnits: String = "METRIC", // METRIC or IMPERIAL
    val fitnessGoals: List<String> = emptyList(),
    val weeklyWorkoutTarget: Int? = null,
    val onboardingCompleted: Boolean = false,
    val recordVersion: Int = 1
) {
    val calculatedAge: Int?
        get() {
            if (dateOfBirth.isNullOrBlank()) return null
            return try {
                val birthDate = java.time.LocalDate.parse(dateOfBirth)
                val today = java.time.LocalDate.now()
                if (birthDate.isAfter(today)) null
                else java.time.Period.between(birthDate, today).years
            } catch (e: Exception) {
                null
            }
        }
}

object FitnessGoalIds {
    const val STAY_ACTIVE = "STAY_ACTIVE"
    const val BUILD_STRENGTH = "BUILD_STRENGTH"
    const val IMPROVE_FITNESS = "IMPROVE_FITNESS"
    const val IMPROVE_ENDURANCE = "IMPROVE_ENDURANCE"
    const val MANAGE_WEIGHT = "MANAGE_WEIGHT"
    const val BUILD_HABITS = "BUILD_HABITS"

    val ALL = listOf(
        FitnessGoal(STAY_ACTIVE, "Stay Active", "Daily movement, energy & vitality"),
        FitnessGoal(BUILD_STRENGTH, "Build Strength", "Resistance training, muscle & power"),
        FitnessGoal(IMPROVE_FITNESS, "Improve Fitness", "Cardio health, agility & full-body fitness"),
        FitnessGoal(IMPROVE_ENDURANCE, "Improve Endurance", "Stamina, aerobic capacity & distance"),
        FitnessGoal(MANAGE_WEIGHT, "Manage Weight", "Healthy body composition & habit tracking"),
        FitnessGoal(BUILD_HABITS, "Build Habits", "Consistency, discipline & daily routines")
    )
}

data class FitnessGoal(
    val id: String,
    val title: String,
    val subtitle: String
)

data class OnboardingDraft(
    val step: Int = 1,
    val displayName: String = "",
    val dateOfBirth: String? = null,
    val heightMm: Int? = null,
    val weightGrams: Int? = null,
    val preferredUnits: String = "METRIC",
    val fitnessGoals: List<String> = emptyList(),
    val stepGoal: Long = 10_000L,
    val hydrationGoalMl: Int = 2_500,
    val weeklyWorkoutTarget: Int = 3,
    val activitySource: String? = null
)

data class AuthRegistrationResult(
    val session: AuthSession?,
    val isVerificationRequired: Boolean,
    val email: String
)

sealed class AuthError(override val message: String) : Exception(message) {
    class DeletionPending : AuthError("Account deletion is pending. Reopen Sprint to retry.")
    class RefreshRejected : AuthError("Your session ended. Sign in again.")
    class StorageUnavailable : AuthError("Secure session storage is unavailable. Please try again.")
    data class InvalidCredentials(override val message: String = "Incorrect email or password.") : AuthError(message)
    data class UserAlreadyExists(override val message: String = "An account with this email already exists.") : AuthError(message)
    data class EmailNotConfirmed(override val message: String = "Please verify your email address before signing in.") : AuthError(message)
    data class WeakPassword(override val message: String = "Password must be at least 8 characters.") : AuthError(message)
    data class NetworkUnavailable(override val message: String = "Unable to connect. Please check your internet connection.") : AuthError(message)
    data class ConfigurationMissing(override val message: String = "Supabase backend configuration is required.") : AuthError(message)
    data class RateLimited(override val message: String = "Too many attempts. Please try again later.", val retryAfterSeconds: Long? = null) : AuthError(message)
    data class UserCancelled(override val message: String = "Sign-in cancelled.") : AuthError(message)
    data class Unknown(override val message: String) : AuthError(message)
}

sealed interface AuthState {
    object Initializing : AuthState
    object ConfigurationRequired : AuthState
    object SignedOut : AuthState
    object Authenticating : AuthState
    data class VerificationRequired(val email: String) : AuthState
    data class OnboardingRequired(val session: AuthSession, val profile: UserProfile, val remoteAvailable: Boolean = true) : AuthState
    data class Ready(val session: AuthSession, val profile: UserProfile, val remoteAvailable: Boolean = true) : AuthState
    data class PasswordRecovery(val email: String? = null, val accessToken: String? = null) : AuthState
    data class RecoverableError(val error: AuthError, val fallbackState: AuthState = SignedOut) : AuthState
}
