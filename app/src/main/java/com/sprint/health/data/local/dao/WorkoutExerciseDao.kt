package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sprint.health.data.local.entity.WorkoutExerciseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutExerciseDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: WorkoutExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercises(exercises: List<WorkoutExerciseEntity>)

    @Update
    suspend fun updateExercise(exercise: WorkoutExerciseEntity)

    @Query("DELETE FROM workout_exercises WHERE id = :id")
    suspend fun deleteExerciseById(id: String): Int

    @Query("SELECT * FROM workout_exercises WHERE id = :id LIMIT 1")
    suspend fun getExerciseById(id: String): WorkoutExerciseEntity?

    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sessionId ORDER BY displayOrder ASC")
    fun observeExercisesForSession(sessionId: String): Flow<List<WorkoutExerciseEntity>>

    @Query("SELECT * FROM workout_exercises WHERE sessionId = :sessionId ORDER BY displayOrder ASC")
    suspend fun getExercisesForSession(sessionId: String): List<WorkoutExerciseEntity>

    @Query("DELETE FROM workout_exercises WHERE sessionId = :sessionId")
    suspend fun deleteExercisesForSession(sessionId: String): Int

    @Query(
        """
        DELETE FROM workout_exercises
        WHERE sessionId = :sessionId
          AND id NOT IN (SELECT DISTINCT exerciseId FROM workout_sets)
        """
    )
    suspend fun deleteEmptyExercisesForSession(sessionId: String): Int
}
