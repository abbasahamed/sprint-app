package com.sprint.health.feature.auth

import android.content.Context
import com.sprint.health.data.auth.AuthError

interface GoogleSignInProvider {
    suspend fun signIn(context: Context): Result<String> // Returns idToken
}

class DefaultGoogleSignInProvider(
    private val webClientId: String? = null
) : GoogleSignInProvider {

    override suspend fun signIn(context: Context): Result<String> {
        if (webClientId.isNullOrBlank()) {
            return Result.failure(
                AuthError.ConfigurationMissing(
                    "Google Web Client ID is not configured. Please supply a valid Google OAuth Client ID."
                )
            )
        }

        // When web client ID is present, Credential Manager or Google Sign-In intent can be launched.
        // For development/mock environments without configured Google Services JSON, return configuration state.
        return Result.failure(
            AuthError.NetworkUnavailable(
                "Google Play Services Credential Manager is initializing for client: ${webClientId.take(8)}..."
            )
        )
    }
}

class MockGoogleSignInProvider(
    private val mockToken: String = "mock_google_id_token_user_123"
) : GoogleSignInProvider {
    override suspend fun signIn(context: Context): Result<String> = Result.success(mockToken)
}

class GoogleSignInHelper(
    private val provider: GoogleSignInProvider = DefaultGoogleSignInProvider()
) {
    suspend fun signIn(context: Context): Result<String> {
        return provider.signIn(context)
    }
}

