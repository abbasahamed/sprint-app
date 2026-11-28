package com.sprint.health.data.sync

import android.content.Context
import androidx.work.*
import com.sprint.health.data.account.AccountRuntime
import com.sprint.health.data.auth.AuthError
import com.sprint.health.data.auth.AuthRepository
import com.sprint.health.data.auth.SessionStorageException
import com.sprint.health.data.auth.SessionStore
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.SyncStateEntity
import com.sprint.health.data.privacy.DeletionJournal
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Background delivery for a single account. Work data holds identity and schedule only. */
class SyncWork(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID)?.takeIf { it.isNotBlank() } ?: return Result.success()
        val runtime = AccountRuntime.get(applicationContext)
        return execute(applicationContext, userId, { isStopped },
            { runtime.authRepository }, { runtime.sessionStore })
    }

    companion object {
        const val KEY_USER_ID = "sync_user_id"
        private const val WORK_PREFIX = "sprint_cloud_sync_"
        private const val RECOVERY_INTERVAL_MINUTES = 15L
        private const val PROFILE_HELD = "background_profile_held_sequence"
        private const val OUTCOME = "delivery_status"

        internal fun workName(userId: String) = "$WORK_PREFIX${SprintDatabase.hashAccountId(userId)}"
        internal fun recoveryName(userId: String) = "${workName(userId)}_recovery"

        internal suspend fun execute(
            context: Context,
            userId: String,
            isStopped: () -> Boolean = { false },
            authRepositoryProvider: () -> AuthRepository,
            sessionStoreProvider: () -> SessionStore
        ): Result {
            val journal = DeletionJournal(context)
            val store = sessionStoreProvider()

            suspend fun valid(): Boolean {
                currentCoroutineContext().ensureActive()
                if (isStopped()) throw CancellationException("Sync work stopped")
                return journal.stage(userId) == null && store.getSession()?.userId == userId
            }

            try {
                // The cold path must not even construct auth for a foreign or fenced request.
                if (!valid()) return Result.success()
                val auth = authRepositoryProvider()
                auth.awaitInitialization()
                if (!valid()) return Result.success()
                val scope = auth.accountScopeCoordinator.currentScope()?.takeIf { it.userId == userId }
                    ?: return Result.success()
                val lease = scope.lease
                return lease.run { scope.sync.runBackgroundDelivery delivery@{
                    lease.requireActive(userId)
                    val state = scope.database.syncStateDao()
                    var retryProfile = false
                    val pending = scope.profile.getPendingProfileMutation()
                    val heldSequence = state.getState(PROFILE_HELD)?.value?.toLongOrNull()
                    if (pending != null && !pending.requiresVerifiedBaseline && pending.sequence != heldSequence) {
                        if (!valid()) return@delivery Result.success()
                        val outcome = auth.flushPendingProfile(lease)
                        if (!valid()) return@delivery Result.success()
                        val error = outcome.exceptionOrNull()
                        if (error is CancellationException) throw error
                        retryProfile = SyncFailures.toResult(error).isRetryable || error is AuthError.StorageUnavailable
                        if (error != null && !retryProfile) {
                            state.setState(SyncStateEntity(PROFILE_HELD, pending.sequence.toString(), System.currentTimeMillis()))
                        }
                    }
                    if (!valid()) return@delivery Result.success()
                    val fitnessAllowed = scope.profile.isSyncEnabled()
                    if (fitnessAllowed && scope.sync.hasAutomaticWork()) {
                        val result = scope.sync.syncAutomatically(userId) {
                            auth.activeSessionSnapshot()?.takeIf { it.userId == userId }?.accessToken
                        }
                        if (!valid()) return@delivery Result.success()
                        if (result is SyncResult.Failure && result.isRetryable) return@delivery Result.retry()
                        if (scope.profile.isSyncEnabled() && scope.sync.hasAutomaticWork()) return@delivery Result.retry()
                        if (result is SyncResult.Failure && !retryProfile) return@delivery held()
                    }
                    when {
                        retryProfile -> Result.retry()
                        scope.profile.getPendingProfileMutation() != null ||
                            (fitnessAllowed && scope.sync.getPendingCount() > 0) -> held()
                        else -> Result.success()
                    }
                } }
            } catch (_: SessionStorageException) {
                return Result.retry()
            }
        }

        private fun held() = Result.success(workDataOf(OUTCOME to "held"))

        private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context, userId: String) {
            ensureRecovery(context, userId)
            val request = OneTimeWorkRequestBuilder<SyncWork>()
                .setInputData(workDataOf(KEY_USER_ID to userId))
                .setConstraints(connected)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(workName(userId), ExistingWorkPolicy.KEEP, request)
        }

        /** Durable safety net for missed enqueue calls and edits committed during worker completion. */
        fun ensureRecovery(context: Context, userId: String) {
            val request = PeriodicWorkRequestBuilder<SyncWork>(RECOVERY_INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setInitialDelay(RECOVERY_INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_USER_ID to userId))
                .setConstraints(connected)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(recoveryName(userId), ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context, userId: String) {
            val manager = WorkManager.getInstance(context.applicationContext)
            manager.cancelUniqueWork(workName(userId))
            manager.cancelUniqueWork(recoveryName(userId))
        }
    }
}
