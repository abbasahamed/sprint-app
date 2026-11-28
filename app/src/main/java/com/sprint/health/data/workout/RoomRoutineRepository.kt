package com.sprint.health.data.workout

import androidx.room.withTransaction

import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.RoutineExerciseEntity
import com.sprint.health.data.local.entity.RoutineSetEntity
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.sync.SyncEntityType
import com.sprint.health.data.sync.SyncMappers
import com.sprint.health.data.sync.SyncMutationType
import com.sprint.health.data.local.relation.RoutineExerciseWithSets
import com.sprint.health.data.local.relation.RoutineWithExercises
import com.sprint.health.feature.training.Difficulty
import com.sprint.health.feature.training.MuscleGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.util.UUID

class RoomRoutineRepository(
    private val database: SprintDatabase
) : RoutineRepository {

    private val routineDao = database.workoutRoutineDao()

    override fun getCustomRoutines(): Flow<List<CustomWorkoutRoutine>> {
        return routineDao.observeCustomRoutinesWithExercises().map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun getCustomRoutineById(id: String): Flow<CustomWorkoutRoutine?> {
        return routineDao.observeRoutineWithExercises(id).map { it?.toDomain() }
    }

    override suspend fun getCustomRoutineSnapshot(id: String): CustomWorkoutRoutine? {
        return routineDao.getRoutineWithExercises(id)?.toDomain()
    }

    override suspend fun saveCustomRoutine(routine: CustomWorkoutRoutine): String = database.withTransaction {
        val routineId = routine.id.ifBlank { UUID.randomUUID().toString() }
        val now = System.currentTimeMillis()

        val entity = WorkoutRoutineEntity(
            id = routineId,
            name = routine.name.ifBlank { "Custom Routine" },
            description = routine.description,
            targetMuscles = routine.targetMuscles.joinToString(",") { it.name },
            equipment = routine.equipment,
            difficulty = routine.difficulty.name,
            estimatedMinutes = routine.estimatedMinutes,
            isCustom = true,
            createdAtEpochMs = if (routine.createdAtEpochMs > 0) routine.createdAtEpochMs else now,
            updatedAtEpochMs = now
        )

        routineDao.insertRoutine(entity)

        // Clear previous exercises if updating
        routineDao.deleteRoutineExercises(routineId)

        // Insert exercises & sets
        routine.exercises.forEachIndexed { index, ex ->
            val exId = if (ex.id.isNotBlank()) ex.id else UUID.randomUUID().toString()
            val exEntity = RoutineExerciseEntity(
                id = exId,
                routineId = routineId,
                exerciseCatalogId = ex.exerciseCatalogId,
                exerciseName = ex.exerciseName,
                displayOrder = index,
                targetSets = ex.targetSets,
                targetRepsOrDuration = ex.targetRepsOrDuration,
                restSeconds = ex.restSeconds
            )
            routineDao.insertRoutineExercises(listOf(exEntity))

            val setEntities = if (ex.sets.isNotEmpty()) {
                ex.sets.mapIndexed { setIndex, s ->
                    RoutineSetEntity(
                        id = if (s.id.isNotBlank()) s.id else UUID.randomUUID().toString(),
                        routineExerciseId = exId,
                        setNumber = setIndex + 1,
                        targetWeightGrams = s.targetWeightGrams,
                        targetReps = s.targetReps,
                        targetDurationSeconds = s.targetDurationSeconds
                    )
                }
            } else {
                (1..ex.targetSets).map { setNum ->
                    RoutineSetEntity(
                        id = UUID.randomUUID().toString(),
                        routineExerciseId = exId,
                        setNumber = setNum,
                        targetWeightGrams = null,
                        targetReps = null,
                        targetDurationSeconds = null
                    )
                }
            }
            routineDao.insertRoutineSets(setEntities)
        }

        database.syncStateDao().deleteState("training_metadata:WORKOUT_ROUTINE:$routineId")
        com.sprint.health.data.sync.TrainingGraph.enqueue(database, SyncEntityType.WORKOUT_ROUTINE, routineId)

        return@withTransaction routineId
    }

    override suspend fun deleteCustomRoutine(id: String) = database.withTransaction {
        val existing = routineDao.getRoutineById(id) ?: return@withTransaction
        routineDao.deleteRoutineById(id)
        database.syncOutboxDao().insert(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = SyncEntityType.WORKOUT_ROUTINE,
                entityId = id,
                mutationType = SyncMutationType.DELETE,
                payloadJson = SyncMappers.workoutRoutineToJson(existing, "", isDeleted = true).toString(),
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    // Mapping helpers
    private fun RoutineWithExercises.toDomain(): CustomWorkoutRoutine {
        val muscles = routine.targetMuscles.split(",")
            .mapNotNull { name ->
                try { MuscleGroup.valueOf(name.trim()) } catch (_: Exception) { null }
            }

        val domainExercises = exercises.sortedBy { it.exercise.displayOrder }.map { exWithSets ->
            CustomRoutineExercise(
                id = exWithSets.exercise.id,
                routineId = exWithSets.exercise.routineId,
                exerciseCatalogId = exWithSets.exercise.exerciseCatalogId,
                exerciseName = exWithSets.exercise.exerciseName,
                displayOrder = exWithSets.exercise.displayOrder,
                targetSets = exWithSets.exercise.targetSets,
                targetRepsOrDuration = exWithSets.exercise.targetRepsOrDuration,
                restSeconds = exWithSets.exercise.restSeconds,
                sets = exWithSets.sets.sortedBy { it.setNumber }.map { s ->
                    CustomRoutineSet(
                        id = s.id,
                        routineExerciseId = s.routineExerciseId,
                        setNumber = s.setNumber,
                        targetWeightGrams = s.targetWeightGrams,
                        targetReps = s.targetReps,
                        targetDurationSeconds = s.targetDurationSeconds
                    )
                }
            )
        }

        return CustomWorkoutRoutine(
            id = routine.id,
            name = routine.name,
            description = routine.description,
            targetMuscles = muscles,
            equipment = routine.equipment,
            difficulty = try { Difficulty.valueOf(routine.difficulty) } catch (_: Exception) { Difficulty.Intermediate },
            estimatedMinutes = routine.estimatedMinutes,
            isCustom = routine.isCustom,
            exercises = domainExercises,
            createdAtEpochMs = routine.createdAtEpochMs,
            updatedAtEpochMs = routine.updatedAtEpochMs
        )
    }
}
