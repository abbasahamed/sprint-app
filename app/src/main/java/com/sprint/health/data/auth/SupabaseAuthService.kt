package com.sprint.health.data.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class SupabaseConfig(
    val url: String,
    val anonKey: String
) {
    val isConfigured: Boolean
        get() = url.isNotBlank() && anonKey.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://"))

    companion object {
        val Unconfigured = SupabaseConfig(url = "", anonKey = "")
    }
}

sealed interface ProfileUpdateOutcome {
    data class Acknowledged(val profile: UserProfile) : ProfileUpdateOutcome
    data class Conflict(val remoteProfile: UserProfile) : ProfileUpdateOutcome
}

interface SupabaseAuthService {
    val isConfigured: Boolean
    suspend fun registerPkce(email: String, password: String, flow: PendingAuthFlow): Result<AuthRegistrationResult> = Result.failure(IllegalStateException("PKCE unavailable"))
    suspend fun recoverPkce(email: String, flow: PendingAuthFlow): Result<Unit> = Result.failure(IllegalStateException("PKCE unavailable"))
    suspend fun resendPkce(email: String, flow: PendingAuthFlow): Result<Unit> = Result.failure(IllegalStateException("PKCE unavailable"))
    suspend fun exchangeCode(code: String, verifier: String): Result<AuthSession> = Result.failure(IllegalStateException("PKCE unavailable"))
    suspend fun register(email: String, password: String): Result<AuthRegistrationResult>
    suspend fun login(email: String, password: String): Result<AuthSession>
    suspend fun loginWithGoogleIdToken(idToken: String, nonce: String? = null): Result<AuthSession>
    suspend fun refreshToken(refreshToken: String): Result<AuthSession>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    suspend fun resetPassword(newPassword: String, accessToken: String): Result<Unit>
    suspend fun resendConfirmationEmail(email: String): Result<Unit>
    suspend fun getUser(accessToken: String): Result<JSONObject>
    suspend fun signOut(accessToken: String): Result<Unit>
    suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?>
    suspend fun updateProfile(profile: UserProfile, accessToken: String): Result<UserProfile>
    suspend fun updateProfileWithVersion(
        profile: UserProfile,
        expectedVersion: Int,
        accessToken: String
    ): Result<ProfileUpdateOutcome> = updateProfile(profile, accessToken).map { ProfileUpdateOutcome.Acknowledged(it) }
}

class RealSupabaseAuthService(
    private val config: SupabaseConfig = SupabaseConfig.Unconfigured
) : SupabaseAuthService {

    override val isConfigured: Boolean
        get() = config.isConfigured

    override suspend fun register(email: String, password: String): Result<AuthRegistrationResult> = registerRequest(email, password, null)
    override suspend fun registerPkce(email: String, password: String, flow: PendingAuthFlow) = registerRequest(email, password, flow)
    private suspend fun registerRequest(email: String, password: String, flow: PendingAuthFlow?): Result<AuthRegistrationResult> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("email", email)
            put("password", password)
            if (flow != null) { put("code_challenge", flow.challenge); put("code_challenge_method", "s256") }
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/signup" + (flow?.let { redirectQuery(it) } ?: "")
        executePost(endpoint, body, null).fold(
            onSuccess = { responseJson ->
                val userObj = responseJson.optJSONObject("user") ?: responseJson
                val userId = userObj.optString("id", "")
                val accessToken = responseJson.optString("access_token", "")
                val refreshToken = responseJson.optString("refresh_token", "")
                val expiresIn = responseJson.optLong("expires_in", 3600L)

                if (accessToken.isNotBlank() && refreshToken.isNotBlank() && userId.isNotBlank()) {
                    val session = AuthSession(
                        userId = userId,
                        email = email,
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn
                    )
                    Result.success(AuthRegistrationResult(session, isVerificationRequired = false, email = email))
                } else {
                    // Email verification required
                    Result.success(AuthRegistrationResult(null, isVerificationRequired = true, email = email))
                }
            },
            onFailure = { error ->
                Result.failure(mapHttpError(error))
            }
        )
    }

    override suspend fun login(email: String, password: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("email", email)
            put("password", password)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/token?grant_type=password"
        executePost(endpoint, body, null).fold(
            onSuccess = { responseJson ->
                parseSession(responseJson, email)
            },
            onFailure = { error ->
                Result.failure(mapHttpError(error))
            }
        )
    }

    override suspend fun loginWithGoogleIdToken(idToken: String, nonce: String?): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("provider", "google")
            put("id_token", idToken)
            if (nonce != null) put("nonce", nonce)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/token?grant_type=id_token"
        executePost(endpoint, body, null).fold(
            onSuccess = { responseJson ->
                parseSession(responseJson)
            },
            onFailure = { error ->
                Result.failure(mapHttpError(error))
            }
        )
    }

    override suspend fun refreshToken(refreshToken: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("refresh_token", refreshToken)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/token?grant_type=refresh_token"
        executePost(endpoint, body, null).fold(
            onSuccess = { responseJson ->
                parseSession(responseJson)
            },
            onFailure = { error ->
                Result.failure(mapRefreshError(error))
            }
        )
    }

    private fun redirectQuery(flow: PendingAuthFlow) = "?redirect_to=" + java.net.URLEncoder.encode(flow.redirectUrl, "UTF-8")

    override suspend fun recoverPkce(email: String, flow: PendingAuthFlow): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())
        val body = JSONObject().put("email", email).put("code_challenge", flow.challenge).put("code_challenge_method", "s256").toString()
        executePost("${config.url.trimEnd('/')}/auth/v1/recover" + redirectQuery(flow), body, null).map { Unit }
    }
    override suspend fun resendPkce(email: String, flow: PendingAuthFlow): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())
        // Resend retains the original signup flow's challenge and verifier, not a new flow.
        executePost("${config.url.trimEnd('/')}/auth/v1/resend" + redirectQuery(flow),
            JSONObject().put("email", email).put("type", "signup").toString(), null).map { Unit }
    }
    override suspend fun exchangeCode(code: String, verifier: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())
        executePost("${config.url.trimEnd('/')}/auth/v1/token?grant_type=pkce",
            JSONObject().put("auth_code", code).put("code_verifier", verifier).toString(), null).fold(
                onSuccess = { parseSession(it) }, onFailure = { Result.failure(mapHttpError(it)) })
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("email", email)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/recover"
        executePost(endpoint, body, null).fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error -> Result.failure(mapHttpError(error)) }
        )
    }

    override suspend fun resetPassword(newPassword: String, accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("password", newPassword)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/user"
        executePut(endpoint, body, accessToken).fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error -> Result.failure(mapHttpError(error)) }
        )
    }

    override suspend fun resendConfirmationEmail(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            put("type", "signup")
            put("email", email)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/resend"
        executePost(endpoint, body, null).fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error -> Result.failure(mapHttpError(error)) }
        )
    }

    override suspend fun getUser(accessToken: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/user"
        executeGet(endpoint, accessToken).fold(
            onSuccess = { jsonStr ->
                try {
                    Result.success(JSONObject(jsonStr))
                } catch (e: Exception) {
                    Result.failure(AuthError.Unknown("Malformed user JSON: ${e.message}"))
                }
            },
            onFailure = { error -> Result.failure(mapHttpError(error)) }
        )
    }

    override suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(Unit)

        val endpoint = "${config.url.trimEnd('/')}/auth/v1/logout"
        executePost(endpoint, "{}", accessToken).fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.success(Unit) } // Sign-out succeeds locally regardless of remote status
        )
    }

    private fun parseProfileJson(obj: JSONObject): UserProfile {
        fun nullableString(key: String): String? = obj.get(key).let { if (it == JSONObject.NULL) null else it as String }
        fun nullableInt(key: String): Int? = obj.get(key).let { if (it == JSONObject.NULL) null else it as Int }
        val id = (obj.get("id") as String).also { require(it.isNotBlank()) }
        val version = (obj.get("record_version") as Int).also { require(it > 0) }
        val goals = obj.getJSONArray("fitness_goals")
        val height = obj.get("height_cm").let { if (it == JSONObject.NULL) null else (it as Number).toDouble() }
        val units = (obj.get("preferred_units") as String).also { require(it in setOf("METRIC", "IMPERIAL")) }
        return UserProfile(
            id = id, displayName = nullableString("display_name"), dateOfBirth = nullableString("date_of_birth"),
            heightMm = height?.let { require(it in 50.0..300.0); Math.round(it * 10).toInt() },
            preferredUnits = units, fitnessGoals = (0 until goals.length()).map { goals.get(it) as String },
            weeklyWorkoutTarget = nullableInt("weekly_workout_target"),
            onboardingCompleted = obj.get("onboarding_completed") as Boolean, recordVersion = version
        )
    }

    override suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(null)

        val endpoint = "${config.url.trimEnd('/')}/rest/v1/profiles?id=eq.$userId&select=*"
        executeGet(endpoint, accessToken).fold(
            onSuccess = { responseText ->
                try {
                    val array = JSONArray(responseText)
                    if (array.length() == 0) return@fold Result.success(null)
                    require(array.length() == 1)
                    Result.success(parseProfileJson(array.getJSONObject(0)).also { require(it.id == userId) })
                } catch (e: Exception) {
                    Result.failure(e)
                }
            },
            onFailure = { error -> Result.failure(mapHttpError(error)) }
        )
    }

    override suspend fun updateProfile(profile: UserProfile, accessToken: String): Result<UserProfile> {
        return updateProfileWithVersion(profile, profile.recordVersion.coerceAtLeast(1), accessToken).fold(
            onSuccess = { outcome ->
                when (outcome) {
                    is ProfileUpdateOutcome.Acknowledged -> Result.success(outcome.profile)
                    is ProfileUpdateOutcome.Conflict -> Result.failure(AuthError.Unknown("Profile conflict at version ${outcome.remoteProfile.recordVersion}"))
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun updateProfileWithVersion(
        profile: UserProfile,
        expectedVersion: Int,
        accessToken: String
    ): Result<ProfileUpdateOutcome> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(AuthError.ConfigurationMissing())

        val body = JSONObject().apply {
            if (profile.displayName != null) put("p_display_name", profile.displayName) else put("p_display_name", JSONObject.NULL)
            if (profile.dateOfBirth != null) put("p_date_of_birth", profile.dateOfBirth) else put("p_date_of_birth", JSONObject.NULL)
            if (profile.heightMm != null) put("p_height_cm", profile.heightMm / 10.0) else put("p_height_cm", JSONObject.NULL)
            put("p_preferred_units", profile.preferredUnits)
            val goalsArray = JSONArray()
            profile.fitnessGoals.forEach { goalsArray.put(it) }
            put("p_fitness_goals", goalsArray)
            if (profile.weeklyWorkoutTarget != null) put("p_weekly_workout_target", profile.weeklyWorkoutTarget) else put("p_weekly_workout_target", JSONObject.NULL)
            put("p_onboarding_completed", profile.onboardingCompleted)
            put("p_expected_version", expectedVersion)
        }.toString()

        val endpoint = "${config.url.trimEnd('/')}/rest/v1/rpc/upsert_profile_v2"
        executePost(endpoint, body, accessToken).fold(
            onSuccess = { responseJson ->
                try {
                    val status = responseJson.optString("status", "")
                    val profileObj = responseJson.optJSONObject("profile")
                        ?: return@fold Result.failure(AuthError.Unknown("Malformed profile acknowledgment from server."))
                    val serverProfile = parseProfileJson(profileObj)
                    if (serverProfile.id != profile.id || serverProfile.recordVersion < expectedVersion) {
                        return@fold Result.failure(AuthError.Unknown("Malformed profile version from server."))
                    }
                    when (status) {
                        "acknowledged" -> {
                            if (!matchesProfileFields(profile, serverProfile)) {
                                Result.failure(AuthError.Unknown("Profile acknowledgment mismatch."))
                            } else {
                                Result.success(ProfileUpdateOutcome.Acknowledged(serverProfile))
                            }
                        }
                        "conflict" -> {
                            if (matchesProfileFields(profile, serverProfile)) {
                                Result.success(ProfileUpdateOutcome.Acknowledged(serverProfile))
                            } else {
                                Result.success(ProfileUpdateOutcome.Conflict(serverProfile))
                            }
                        }
                        else -> Result.failure(AuthError.Unknown("Malformed profile acknowledgment status."))
                    }
                } catch (e: Exception) {
                    Result.failure(AuthError.Unknown("Malformed profile acknowledgment from server."))
                }
            },
            onFailure = { error -> Result.failure(mapHttpError(error)) }
        )
    }

    private fun parseSession(responseJson: JSONObject, fallbackEmail: String = ""): Result<AuthSession> {
        val accessToken = responseJson.optString("access_token", "")
        val refreshToken = responseJson.optString("refresh_token", "")
        val expiresIn = responseJson.optLong("expires_in", 3600L)
        val userObj = responseJson.optJSONObject("user")

        val userId = userObj?.optString("id", "") ?: responseJson.optString("user_id", "")
        val email = userObj?.optString("email", fallbackEmail) ?: fallbackEmail

        return if (accessToken.isNotBlank() && refreshToken.isNotBlank() && userId.isNotBlank()) {
            Result.success(
                AuthSession(
                    userId = userId,
                    email = email,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn
                )
            )
        } else {
            Result.failure(AuthError.Unknown("Malformed session response from server."))
        }
    }

    private fun executePost(
        endpoint: String,
        body: String,
        accessToken: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): Result<JSONObject> {
        return try {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", config.anonKey)
                if (accessToken != null) setRequestProperty("Authorization", "Bearer $accessToken")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            OutputStreamWriter(connection.outputStream).use { it.write(body); it.flush() }

            val responseCode = connection.responseCode
            val responseStream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.let { stream ->
                BufferedReader(InputStreamReader(stream)).use { it.readText() }
            } ?: "{}"

            if (responseCode in 200..299) {
                val json = if (responseText.trim().startsWith("[")) {
                    val arr = JSONArray(responseText)
                    if (arr.length() > 0) arr.getJSONObject(0) else JSONObject()
                } else if (responseText.trim().startsWith("{")) {
                    JSONObject(responseText)
                } else JSONObject()
                Result.success(json)
            } else {
                Result.failure(HttpException(responseCode, responseText, connection.getHeaderField("Retry-After")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executePut(endpoint: String, body: String, accessToken: String): Result<JSONObject> {
        return try {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "PUT"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("apikey", config.anonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }

            OutputStreamWriter(connection.outputStream).use { it.write(body); it.flush() }

            val responseCode = connection.responseCode
            val responseStream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.let { stream ->
                BufferedReader(InputStreamReader(stream)).use { it.readText() }
            } ?: "{}"

            if (responseCode in 200..299) {
                Result.success(if (responseText.trim().startsWith("{")) JSONObject(responseText) else JSONObject())
            } else {
                Result.failure(HttpException(responseCode, responseText, connection.getHeaderField("Retry-After")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeGet(endpoint: String, accessToken: String): Result<String> {
        return try {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("apikey", config.anonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
            }

            val responseCode = connection.responseCode
            val responseStream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.let { stream ->
                BufferedReader(InputStreamReader(stream)).use { it.readText() }
            } ?: "[]"

            if (responseCode in 200..299) {
                Result.success(responseText)
            } else {
                Result.failure(HttpException(responseCode, responseText, connection.getHeaderField("Retry-After")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapRefreshError(error: Throwable): AuthError {
        if (error !is HttpException) return AuthError.NetworkUnavailable()
        if (error.code == 429) return AuthError.RateLimited()
        if (error.code >= 500) return AuthError.NetworkUnavailable()
        val response = runCatching { JSONObject(error.body) }.getOrNull()
        val rejection = response?.optString("error_code")
        val grant = response?.optString("error")
        return if (error.code in setOf(400, 401, 403) &&
            (rejection in setOf("refresh_token_not_found", "refresh_token_already_used", "session_not_found", "user_not_found", "session_expired", "user_banned") ||
                grant == "invalid_grant"))
            AuthError.RefreshRejected()
        else AuthError.Unknown("Session refresh unavailable (${error.code}).")
    }

    private fun mapHttpError(throwable: Throwable): AuthError {
        if (throwable !is HttpException) {
            return AuthError.NetworkUnavailable()
        }

        val code = throwable.code
        val body = throwable.body.lowercase()

        return when {
            code == 429 -> AuthError.RateLimited(retryAfterSeconds = com.sprint.health.data.sync.parseRetryAfter(throwable.retryAfter))
            code >= 500 -> AuthError.NetworkUnavailable()
            body.contains("invalid login credentials") || body.contains("invalid_grant") -> AuthError.InvalidCredentials()
            body.contains("user already registered") || body.contains("already exists") -> AuthError.UserAlreadyExists()
            body.contains("email not confirmed") -> AuthError.EmailNotConfirmed()
            body.contains("password should be at least") -> AuthError.WeakPassword()
            else -> AuthError.Unknown("Authentication error ($code).")
        }
    }

    private class HttpException(val code: Int, val body: String, val retryAfter: String?) : Exception("HTTP $code")
}

internal fun matchesProfileFields(local: UserProfile, remote: UserProfile): Boolean =
    remote == local.copy(recordVersion = remote.recordVersion,
        onboardingCompleted = local.onboardingCompleted || remote.onboardingCompleted)
