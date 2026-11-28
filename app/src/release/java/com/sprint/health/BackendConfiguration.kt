package com.sprint.health

import android.content.Context
import com.sprint.health.data.auth.EncryptedSessionStore
import com.sprint.health.data.auth.HostedBackendValidator
import com.sprint.health.data.auth.SessionStore
import com.sprint.health.data.auth.SupabaseConfig

internal object BackendConfiguration {
    fun load(): SupabaseConfig {
        check(BuildConfig.SPRINT_ENVIRONMENT in setOf("production", "unconfigured"))
        return HostedBackendValidator.validate(BuildConfig.SPRINT_ENVIRONMENT, BuildConfig.SPRINT_APPROVED_BACKEND_ORIGIN, BuildConfig.SPRINT_PROD_URL, BuildConfig.SPRINT_PROD_ANON_KEY)
    }

    fun sessionStore(context: Context): SessionStore = EncryptedSessionStore(context)
}
