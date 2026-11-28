package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Individual set logged for an exercise in a workout session.
 * External lifted weight is stored in canonical integer grams (1 lb = 453.59237 g).
 */
@Entity(
    tableName = "workout_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["exerciseId"]),
        Index(value = ["exerciseId", "setNumber"])
    ]
)
data class WorkoutSetEntity(
    @PrimaryKey
    val id: String,
    val exerciseId: String,
    val setNumber: Int,
    val setCategory: String = "NORMAL",
    val weightGrams: Int? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val distanceMeters: Int? = null,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null,
    val rpe: Double? = null
)
