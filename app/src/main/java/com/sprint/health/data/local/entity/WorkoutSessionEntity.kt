package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Durable Room entity representing an individual workout tracking session.
 *
 * Status states:
 * - ACTIVE: Currently in progress
 * - PAUSED: In progress but timer paused
 * - COMPLETED: Finished and saved to history
 */
@Entity(
    tableName = "workout_sessions",
    indices = [
        Index(value = ["status"]),
        Index(value = ["localDate"]),
        Index(value = ["startTimeEpochMs"])
    ]
)
data class WorkoutSessionEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val status: String,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long?,
    val elapsedSeconds: Long,
    val lastActiveEpochMs: Long?,
    val localDate: String,
    val timeZoneId: String,
    val notes: String? = null,
    val routineId: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
