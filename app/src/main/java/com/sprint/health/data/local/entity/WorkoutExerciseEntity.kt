package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Ordered exercise within an active or completed workout session.
 * Retains a snapshot of the exercise name so future catalog changes do not corrupt past logs.
 */
@Entity(
    tableName = "workout_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["exerciseCatalogId"]),
        Index(value = ["sessionId", "displayOrder"])
    ]
)
data class WorkoutExerciseEntity(
    @PrimaryKey
    val id: String,
    val sessionId: String,
    val exerciseCatalogId: String,
    val exerciseNameSnapshot: String,
    val displayOrder: Int,
    val measurementType: String,
    val notes: String? = null
)
