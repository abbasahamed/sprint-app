package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Detailed planned set configuration within a routine exercise.
 */
@Entity(
    tableName = "routine_sets",
    foreignKeys = [
        ForeignKey(
            entity = RoutineExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineExerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["routineExerciseId"]),
        Index(value = ["routineExerciseId", "setNumber"])
    ]
)
data class RoutineSetEntity(
    @PrimaryKey
    val id: String,
    val routineExerciseId: String,
    val setNumber: Int,
    val targetWeightGrams: Int? = null,
    val targetReps: Int? = null,
    val targetDurationSeconds: Int? = null
)
