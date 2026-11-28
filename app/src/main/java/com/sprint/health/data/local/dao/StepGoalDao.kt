package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sprint.health.data.local.entity.StepGoalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StepGoalDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: StepGoalEntity)

    @Query("SELECT * FROM step_goals WHERE effectiveDate <= :date ORDER BY effectiveDate DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestGoalForDate(date: String): StepGoalEntity?

    @Query("SELECT * FROM step_goals WHERE effectiveDate <= :date ORDER BY effectiveDate DESC, createdAt DESC LIMIT 1")
    fun observeLatestGoalForDate(date: String): Flow<StepGoalEntity?>

    @Query("SELECT * FROM step_goals ORDER BY effectiveDate DESC, createdAt DESC LIMIT 1")
    fun observeLatestGoal(): Flow<StepGoalEntity?>

    @Query("SELECT * FROM step_goals ORDER BY effectiveDate ASC, createdAt ASC")
    fun observeAllGoals(): Flow<List<StepGoalEntity>>

    @Query("SELECT * FROM step_goals ORDER BY effectiveDate ASC, createdAt ASC")
    suspend fun getAllGoals(): List<StepGoalEntity>

    @Query("DELETE FROM step_goals WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM step_goals")
    suspend fun deleteAllGoals()
}

