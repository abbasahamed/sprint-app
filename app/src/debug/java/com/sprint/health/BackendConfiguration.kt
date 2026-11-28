package com.sprint.health

import android.content.Context
import android.os.Build
import com.sprint.buildpolicy.BackendPolicy
import com.sprint.health.data.auth.EncryptedSessionStore
import com.sprint.health.data.auth.HostedBackendValidator
import com.sprint.health.data.auth.SessionStore
import com.sprint.health.data.auth.SupabaseConfig

/** Intentionally selected at build time; unavailable in release source sets. */
internal object BackendConfiguration {
    private val isEmulator: Boolean
        get() = Build.HARDWARE.contains("ranchu") ||
            Build.HARDWARE.contains("goldfish") ||
            Build.PRODUCT.contains("sdk") ||
            Build.MODEL.contains("google_sdk") ||
            Build.MODEL.lowercase().contains("emulator")

    fun load(): SupabaseConfig = when (BuildConfig.SPRINT_ENVIRONMENT) {
        "local" -> {
            check(BuildConfig.SPRINT_LOCAL_BACKEND && !BuildConfig.SPRINT_HOSTED_DEBUG)
            check(BuildConfig.SPRINT_APPROVED_BACKEND_ORIGIN.isEmpty() && BuildConfig.SPRINT_PROD_URL.isEmpty() && BuildConfig.SPRINT_PROD_ANON_KEY.isEmpty())
            BackendPolicy.requireClientKey(BuildConfig.SPRINT_LOCAL_ANON_KEY)
            val host = if (isEmulator) "10.0.2.2" else "127.0.0.1"
            SupabaseConfig("http://$host:54321", BuildConfig.SPRINT_LOCAL_ANON_KEY)
        }
        "staging" -> {
            check(BuildConfig.SPRINT_HOSTED_DEBUG && !BuildConfig.SPRINT_LOCAL_BACKEND)
            check(BuildConfig.SPRINT_LOCAL_ANON_KEY.isEmpty())
            HostedBackendValidator.validate("staging", BuildConfig.SPRINT_APPROVED_BACKEND_ORIGIN, BuildConfig.SPRINT_PROD_URL, BuildConfig.SPRINT_PROD_ANON_KEY)
        }
        "offline" -> {
            check(!BuildConfig.SPRINT_HOSTED_DEBUG && !BuildConfig.SPRINT_LOCAL_BACKEND)
            check(BuildConfig.SPRINT_LOCAL_ANON_KEY.isEmpty() && BuildConfig.SPRINT_APPROVED_BACKEND_ORIGIN.isEmpty() &&
                BuildConfig.SPRINT_PROD_URL.isEmpty() && BuildConfig.SPRINT_PROD_ANON_KEY.isEmpty())
            SupabaseConfig.Unconfigured
        }
        else -> error("Invalid debug backend mode")
    }

    fun sessionStore(context: Context): SessionStore = if (BuildConfig.SPRINT_LOCAL_BACKEND) {
        EncryptedSessionStore(context, keyAlias = "SprintLocalDebugAuthKeyAlias", prefName = "sprint_local_debug_auth_secure")
    } else {
        EncryptedSessionStore(context)
    }
}
