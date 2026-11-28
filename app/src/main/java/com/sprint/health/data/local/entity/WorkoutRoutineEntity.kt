package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persisted custom workout routine template created by the user.
 */
@Entity(
    tableName = "workout_routines",
    indices = [
        Index(value = ["isCustom"])
    ]
)
data class WorkoutRoutineEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String,
    val targetMuscles: String,
    val equipment: String,
    val difficulty: String,
    val estimatedMinutes: Int,
    val isCustom: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
