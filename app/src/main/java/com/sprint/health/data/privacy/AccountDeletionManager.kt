package com.sprint.health.data.privacy

import com.sprint.health.data.auth.AuthRepository
import com.sprint.health.data.sync.SupabaseSyncService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AccountDeletionManager(
    private val authRepository: AuthRepository,
    private val syncService: SupabaseSyncService
) {

    suspend fun deleteAccount(userId: String, accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        authRepository.deleteAccountData(userId, accessToken,
            remote = { authorizedToken ->
                check(syncService.isConfigured && authorizedToken.isNotBlank()) { "Remote deletion unavailable" }
                syncService.deleteUserAccount(authorizedToken).getOrThrow()
            },
            local = {}
        )
    }
}
