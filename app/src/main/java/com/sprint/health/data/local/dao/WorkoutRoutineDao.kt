package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sprint.health.data.local.entity.RoutineExerciseEntity
import com.sprint.health.data.local.entity.RoutineSetEntity
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.local.relation.RoutineWithExercises
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutRoutineDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(routine: WorkoutRoutineEntity)

    @Update
    suspend fun updateRoutine(routine: WorkoutRoutineEntity)

    @Query("DELETE FROM workout_routines WHERE id = :id")
    suspend fun deleteRoutineById(id: String): Int

    @Query("SELECT * FROM workout_routines WHERE id = :id LIMIT 1")
    suspend fun getRoutineById(id: String): WorkoutRoutineEntity?

    @Query("SELECT * FROM workout_routines WHERE id = :id LIMIT 1")
    fun observeRoutineById(id: String): Flow<WorkoutRoutineEntity?>

    @Query("SELECT * FROM workout_routines WHERE isCustom = 1 ORDER BY createdAtEpochMs DESC")
    fun observeCustomRoutines(): Flow<List<WorkoutRoutineEntity>>

    @Query("SELECT * FROM workout_routines WHERE isCustom = 1 ORDER BY createdAtEpochMs DESC")
    suspend fun getCustomRoutines(): List<WorkoutRoutineEntity>

    @Query("SELECT * FROM workout_routines ORDER BY createdAtEpochMs DESC")
    suspend fun getAllRoutines(): List<WorkoutRoutineEntity>

    @Transaction
    @Query("SELECT * FROM workout_routines WHERE isCustom = 1 ORDER BY createdAtEpochMs DESC")
    fun observeCustomRoutinesWithExercises(): Flow<List<RoutineWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_routines WHERE id = :id LIMIT 1")
    fun observeRoutineWithExercises(id: String): Flow<RoutineWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_routines WHERE id = :id LIMIT 1")
    suspend fun getRoutineWithExercises(id: String): RoutineWithExercises?

    // Routine Exercises
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercises(exercises: List<RoutineExerciseEntity>)

    @Query("SELECT * FROM routine_exercises WHERE routineId = :routineId ORDER BY displayOrder ASC")
    suspend fun getRoutineExercises(routineId: String): List<RoutineExerciseEntity>

    @Query("DELETE FROM routine_exercises WHERE routineId = :routineId")
    suspend fun deleteRoutineExercises(routineId: String): Int

    @Query("SELECT * FROM routine_exercises WHERE id = :id LIMIT 1")
    suspend fun getRoutineExerciseById(id: String): RoutineExerciseEntity?

    @Query("SELECT * FROM routine_sets WHERE id = :id LIMIT 1")
    suspend fun getRoutineSetById(id: String): RoutineSetEntity?

    @Query("DELETE FROM routine_exercises WHERE id = :id")
    suspend fun deleteRoutineExerciseById(id: String): Int

    @Query("DELETE FROM routine_sets WHERE id = :id")
    suspend fun deleteRoutineSetById(id: String): Int

    // Routine Sets
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineSets(sets: List<RoutineSetEntity>)

    @Query("SELECT * FROM routine_sets WHERE routineExerciseId = :routineExerciseId ORDER BY setNumber ASC")
    suspend fun getRoutineSetsForExercise(routineExerciseId: String): List<RoutineSetEntity>

    @Query("DELETE FROM routine_sets WHERE routineExerciseId = :routineExerciseId")
    suspend fun deleteRoutineSetsForExercise(routineExerciseId: String): Int
}
