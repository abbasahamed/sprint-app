package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sprint.health.data.local.entity.BodyWeightEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyWeightEntryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: BodyWeightEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<BodyWeightEntryEntity>)

    @Update
    suspend fun updateEntry(entry: BodyWeightEntryEntity)

    @Query("SELECT * FROM body_weight_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: String): BodyWeightEntryEntity?

    @Query("DELETE FROM body_weight_entries WHERE id = :id")
    suspend fun deleteEntryById(id: String): Int

    @Query("SELECT * FROM body_weight_entries ORDER BY measuredAt DESC, createdAt DESC LIMIT 1")
    fun observeLatestEntry(): Flow<BodyWeightEntryEntity?>

    @Query("SELECT * FROM body_weight_entries ORDER BY measuredAt DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestEntry(): BodyWeightEntryEntity?

    @Query("SELECT * FROM body_weight_entries ORDER BY measuredAt DESC, createdAt DESC")
    fun observeAllEntries(): Flow<List<BodyWeightEntryEntity>>

    @Query("SELECT * FROM body_weight_entries ORDER BY measuredAt DESC, createdAt DESC")
    suspend fun getAllEntries(): List<BodyWeightEntryEntity>

    @Query("SELECT * FROM body_weight_entries WHERE measurementDate BETWEEN :startDate AND :endDate ORDER BY measuredAt ASC, createdAt ASC")
    fun observeEntriesBetweenDates(startDate: String, endDate: String): Flow<List<BodyWeightEntryEntity>>

    @Query("SELECT * FROM body_weight_entries WHERE measurementDate BETWEEN :startDate AND :endDate ORDER BY measuredAt ASC, createdAt ASC")
    suspend fun getEntriesBetweenDates(startDate: String, endDate: String): List<BodyWeightEntryEntity>

    @Query("SELECT * FROM body_weight_entries WHERE measurementDate = :date ORDER BY measuredAt DESC, createdAt DESC")
    fun observeEntriesForDate(date: String): Flow<List<BodyWeightEntryEntity>>

    @Query("SELECT * FROM body_weight_entries WHERE measurementDate = :date ORDER BY measuredAt DESC, createdAt DESC")
    suspend fun getEntriesForDate(date: String): List<BodyWeightEntryEntity>

    @Query("DELETE FROM body_weight_entries")
    suspend fun deleteAllEntries()
}

