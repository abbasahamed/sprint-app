package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.local.relation.WorkoutSessionWithExercises
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: String): Int

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: String): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    fun observeSessionById(id: String): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startTimeEpochMs DESC LIMIT 1")
    suspend fun getActiveSession(): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startTimeEpochMs DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startTimeEpochMs DESC LIMIT 1")
    fun observeActiveSessionWithExercises(): Flow<WorkoutSessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED') ORDER BY startTimeEpochMs DESC LIMIT 1")
    suspend fun getActiveSessionWithExercises(): WorkoutSessionWithExercises?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    fun observeSessionWithExercises(id: String): Flow<WorkoutSessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionWithExercises(id: String): WorkoutSessionWithExercises?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY startTimeEpochMs DESC")
    fun observeCompletedSessionsWithExercises(): Flow<List<WorkoutSessionWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY startTimeEpochMs DESC")
    suspend fun getCompletedSessionsWithExercises(): List<WorkoutSessionWithExercises>

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY startTimeEpochMs DESC")
    fun observeCompletedSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY startTimeEpochMs DESC")
    suspend fun getCompletedSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' AND localDate BETWEEN :startDate AND :endDate ORDER BY startTimeEpochMs DESC")
    fun observeCompletedSessionsBetweenDates(startDate: String, endDate: String): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' AND localDate BETWEEN :startDate AND :endDate ORDER BY startTimeEpochMs DESC")
    suspend fun getCompletedSessionsBetweenDates(startDate: String, endDate: String): List<WorkoutSessionEntity>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = 'COMPLETED'")
    suspend fun getCompletedSessionsCount(): Int

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE status = 'COMPLETED' AND localDate BETWEEN :startDate AND :endDate")
    suspend fun getCompletedSessionsCountBetweenDates(startDate: String, endDate: String): Int

    @Query("SELECT DISTINCT localDate FROM workout_sessions WHERE status = 'COMPLETED' AND localDate BETWEEN :startDate AND :endDate")
    suspend fun getCompletedDatesBetweenDates(startDate: String, endDate: String): List<String>

    @Query("DELETE FROM workout_sessions WHERE status IN ('ACTIVE', 'PAUSED')")
    suspend fun deleteAllActiveSessions(): Int

    @Query("DELETE FROM workout_sessions")
    suspend fun deleteAllSessions(): Int
}
