package com.sprint.health.feature.profile

import com.sprint.health.data.sync.SyncStatus
import kotlinx.coroutines.CancellationException

/**
 * UI-boundary containment for account operations (sync, export, adoption).
 * Cancellation (navigation, lease revocation) propagates; [Error]s are not caught;
 * any other failure is reported through [onFailure] and yields null.
 */
internal inline fun <T> containAccountOperation(onFailure: (Exception) -> Unit = {}, block: () -> T): T? =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        runCatching { android.util.Log.w("SprintAccount", "Account operation failed: ${error.javaClass.simpleName}") }
        onFailure(error)
        null
    }

/**
 * Publishes SYNCING, then always leaves the loading state: [block]'s status on success,
 * ERROR on failure or cancellation.
 */
internal inline fun runSyncOperation(setStatus: (SyncStatus) -> Unit, block: () -> SyncStatus): SyncStatus {
    setStatus(SyncStatus.SYNCING)
    var final = SyncStatus.ERROR
    try {
        final = containAccountOperation { block() } ?: SyncStatus.ERROR
        return final
    } finally {
        setStatus(final)
    }
}
