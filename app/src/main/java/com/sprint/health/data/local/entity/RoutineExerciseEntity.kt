package com.sprint.health.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Planned exercise item within a persistent workout routine.
 */
@Entity(
    tableName = "routine_exercises",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutRoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["routineId"]),
        Index(value = ["routineId", "displayOrder"])
    ]
)
data class RoutineExerciseEntity(
    @PrimaryKey
    val id: String,
    val routineId: String,
    val exerciseCatalogId: String,
    val exerciseName: String,
    val displayOrder: Int,
    val targetSets: Int = 3,
    val targetRepsOrDuration: String = "10–12 reps",
    val restSeconds: Int = 60
)
