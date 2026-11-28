package com.sprint.health.data.account

import android.content.Context
import com.sprint.health.BackendConfiguration
import com.sprint.health.data.auth.AuthRepository
import com.sprint.health.data.auth.RealSupabaseAuthService
import com.sprint.health.data.sync.RealSupabaseSyncService

/** One owner for account authentication and storage in the application process. */
internal class AccountRuntime private constructor(context: Context) {
    private val config = BackendConfiguration.load()
    val sessionStore = BackendConfiguration.sessionStore(context)
    val syncService = RealSupabaseSyncService(config)
    val authRepository by lazy {
        AuthRepository(
            RealSupabaseAuthService(config),
            sessionStore,
            AccountScopeCoordinator(context, syncService)
        )
    }

    companion object {
        private var runtime: AccountRuntime? = null

        @Synchronized
        fun get(context: Context): AccountRuntime =
            runtime ?: AccountRuntime(context.applicationContext).also { runtime = it }
    }
}
