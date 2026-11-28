package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sprint.health.data.local.entity.HydrationGoalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HydrationGoalDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: HydrationGoalEntity)

    @Query("SELECT * FROM hydration_goals WHERE effectiveDate <= :date ORDER BY effectiveDate DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestGoalForDate(date: String): HydrationGoalEntity?

    @Query("SELECT * FROM hydration_goals WHERE effectiveDate <= :date ORDER BY effectiveDate DESC, createdAt DESC LIMIT 1")
    fun observeLatestGoalForDate(date: String): Flow<HydrationGoalEntity?>

    @Query("SELECT * FROM hydration_goals ORDER BY effectiveDate DESC, createdAt DESC LIMIT 1")
    fun observeLatestGoal(): Flow<HydrationGoalEntity?>

    @Query("SELECT * FROM hydration_goals ORDER BY effectiveDate ASC, createdAt ASC")
    suspend fun getAllGoals(): List<HydrationGoalEntity>

    @Query("DELETE FROM hydration_goals WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM hydration_goals")
    suspend fun deleteAllGoals()
}

