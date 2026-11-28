package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sprint.health.data.local.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: WorkoutSetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteSetById(id: String): Int

    @Query("SELECT * FROM workout_sets WHERE id = :id LIMIT 1")
    suspend fun getSetById(id: String): WorkoutSetEntity?

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :exerciseId ORDER BY setNumber ASC")
    fun observeSetsForExercise(exerciseId: String): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :exerciseId ORDER BY setNumber ASC")
    suspend fun getSetsForExercise(exerciseId: String): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets WHERE exerciseId = :exerciseId AND isCompleted = 1 ORDER BY setNumber ASC")
    suspend fun getCompletedSetsForExercise(exerciseId: String): List<WorkoutSetEntity>

    @Query(
        """
        SELECT s.* FROM workout_sets s
        INNER JOIN workout_exercises e ON e.id = s.exerciseId
        WHERE e.sessionId = :sessionId
        ORDER BY e.displayOrder ASC, s.setNumber ASC
        """
    )
    fun observeSetsForSession(sessionId: String): Flow<List<WorkoutSetEntity>>

    @Query(
        """
        SELECT s.* FROM workout_sets s
        INNER JOIN workout_exercises e ON e.id = s.exerciseId
        WHERE e.sessionId = :sessionId
        ORDER BY e.displayOrder ASC, s.setNumber ASC
        """
    )
    suspend fun getSetsForSession(sessionId: String): List<WorkoutSetEntity>

    @Query("DELETE FROM workout_sets WHERE exerciseId = :exerciseId")
    suspend fun deleteSetsForExercise(exerciseId: String): Int

    // Previous performance: find completed sets for the most recent completed workout containing this catalog exercise
    @Query(
        """
        SELECT s.* FROM workout_sets s
        INNER JOIN workout_exercises e ON e.id = s.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = e.sessionId
        WHERE ws.status = 'COMPLETED'
          AND e.exerciseCatalogId = :exerciseCatalogId
          AND ws.id = (
              SELECT ws2.id FROM workout_sessions ws2
              INNER JOIN workout_exercises e2 ON e2.sessionId = ws2.id
              WHERE ws2.status = 'COMPLETED' AND e2.exerciseCatalogId = :exerciseCatalogId
              ORDER BY ws2.startTimeEpochMs DESC
              LIMIT 1
          )
        ORDER BY s.setNumber ASC
        """
    )
    suspend fun getPreviousCompletedSets(exerciseCatalogId: String): List<WorkoutSetEntity>

    // Exercise progression queries
    @Query(
        """
        SELECT MAX(s.weightGrams) FROM workout_sets s
        INNER JOIN workout_exercises e ON e.id = s.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = e.sessionId
        WHERE ws.status = 'COMPLETED'
          AND e.exerciseCatalogId = :exerciseCatalogId
          AND s.isCompleted = 1
          AND s.setCategory != 'WARMUP'
          AND s.weightGrams IS NOT NULL
        """
    )
    suspend fun getMaxWeightGrams(exerciseCatalogId: String): Int?

    @Query(
        """
        SELECT MAX(s.reps) FROM workout_sets s
        INNER JOIN workout_exercises e ON e.id = s.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = e.sessionId
        WHERE ws.status = 'COMPLETED'
          AND e.exerciseCatalogId = :exerciseCatalogId
          AND s.isCompleted = 1
          AND s.setCategory != 'WARMUP'
          AND s.reps IS NOT NULL
        """
    )
    suspend fun getMaxReps(exerciseCatalogId: String): Int?

    @Query(
        """
        SELECT MAX(CAST(s.weightGrams AS REAL) * s.reps) FROM workout_sets s
        INNER JOIN workout_exercises e ON e.id = s.exerciseId
        INNER JOIN workout_sessions ws ON ws.id = e.sessionId
        WHERE ws.status = 'COMPLETED'
          AND e.exerciseCatalogId = :exerciseCatalogId
          AND s.isCompleted = 1
          AND s.setCategory != 'WARMUP'
          AND s.weightGrams IS NOT NULL
          AND s.reps IS NOT NULL
        """
    )
    suspend fun getMaxSetVolume(exerciseCatalogId: String): Double?

    @Query(
        """
        DELETE FROM workout_sets WHERE id IN (
            SELECT s.id FROM workout_sets s
            INNER JOIN workout_exercises e ON e.id = s.exerciseId
            WHERE e.sessionId = :sessionId AND s.isCompleted = 0
        )
        """
    )
    suspend fun deleteIncompleteSetsForSession(sessionId: String): Int
}
