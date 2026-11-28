package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["createdAtEpochMs"]),
        Index(value = ["entityType", "entityId"])
    ]
)
data class SyncOutboxEntity(
    val id: String,
    val entityType: String, // STEP_GOAL, HYDRATION_GOAL, HYDRATION_ENTRY, BODY_WEIGHT_ENTRY, WORKOUT_SESSION, WORKOUT_ROUTINE, PROFILE
    val entityId: String,
    val mutationType: String, // UPSERT, DELETE
    val payloadJson: String,
    val createdAtEpochMs: Long,
    val attemptCount: Int = 0,
    val lastAttemptEpochMs: Long? = null,
    val errorMessage: String? = null,
    @PrimaryKey(autoGenerate = true) val enqueueSequence: Long = 0,
    val dispatchedGraphJson: String? = null
)
