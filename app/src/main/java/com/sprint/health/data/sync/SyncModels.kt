package com.sprint.health.data.sync

enum class SyncStatus {
    DISABLED,
    IDLE,
    SYNCING,
    SUCCESS,
    OFFLINE,
    ERROR
}

sealed class SyncResult {
    data class Success(val pushedCount: Int, val pulledCount: Int, val quarantinedCount: Int = 0, val pendingCount: Int = 0) : SyncResult()
    data class Failure(val message: String, val isNetworkError: Boolean = false, val isRetryable: Boolean = isNetworkError) : SyncResult()
}

object SyncEntityType {
    const val STEP_GOAL = "STEP_GOAL"
    const val HYDRATION_GOAL = "HYDRATION_GOAL"
    const val HYDRATION_ENTRY = "HYDRATION_ENTRY"
    const val BODY_WEIGHT_ENTRY = "BODY_WEIGHT_ENTRY"
    const val WORKOUT_SESSION = "WORKOUT_SESSION"
    const val WORKOUT_ROUTINE = "WORKOUT_ROUTINE"
    const val PROFILE = "PROFILE"
}

object SyncMutationType {
    const val UPSERT = "UPSERT"
    const val DELETE = "DELETE"
}

data class SyncStateInfo(
    val status: SyncStatus,
    val lastSyncTimestampEpochMs: Long?,
    val pendingMutationsCount: Int,
    val lastErrorMessage: String? = null,
    val quarantinedCount: Int = 0
)

enum class ConflictResolution {
    KEEP_LOCAL,
    KEEP_REMOTE
}

data class SyncConflictInfo(
    val entityType: String,
    val entityId: String,
    val errorMessage: String,
    val lastAttemptEpochMs: Long? = null
)


