package com.sprint.health.data.local.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.sprint.health.data.local.entity.RoutineExerciseEntity
import com.sprint.health.data.local.entity.RoutineSetEntity
import com.sprint.health.data.local.entity.WorkoutExerciseEntity
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.local.entity.WorkoutSetEntity

data class WorkoutExerciseWithSets(
    @Embedded
    val exercise: WorkoutExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "exerciseId"
    )
    val sets: List<WorkoutSetEntity>
)

data class WorkoutSessionWithExercises(
    @Embedded
    val session: WorkoutSessionEntity,
    @Relation(
        entity = WorkoutExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val exercises: List<WorkoutExerciseWithSets>
)

data class RoutineExerciseWithSets(
    @Embedded
    val exercise: RoutineExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "routineExerciseId"
    )
    val sets: List<RoutineSetEntity>
)

data class RoutineWithExercises(
    @Embedded
    val routine: WorkoutRoutineEntity,
    @Relation(
        entity = RoutineExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "routineId"
    )
    val exercises: List<RoutineExerciseWithSets>
)
