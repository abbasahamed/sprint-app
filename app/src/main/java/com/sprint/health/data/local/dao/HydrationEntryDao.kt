package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sprint.health.data.local.entity.HydrationEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HydrationEntryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: HydrationEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<HydrationEntryEntity>)

    @Query("SELECT * FROM hydration_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: String): HydrationEntryEntity?

    @Query("DELETE FROM hydration_entries WHERE id = :id")
    suspend fun deleteEntryById(id: String): Int

    @Query("SELECT * FROM hydration_entries WHERE consumptionDate = :date ORDER BY consumedAt ASC")
    fun observeEntriesForDate(date: String): Flow<List<HydrationEntryEntity>>

    @Query("SELECT * FROM hydration_entries WHERE consumptionDate = :date ORDER BY consumedAt ASC")
    suspend fun getEntriesForDate(date: String): List<HydrationEntryEntity>

    @Query("SELECT SUM(amountMl) FROM hydration_entries WHERE consumptionDate = :date")
    fun observeTotalVolumeForDate(date: String): Flow<Int?>

    @Query("SELECT SUM(amountMl) FROM hydration_entries WHERE consumptionDate = :date")
    suspend fun getTotalVolumeForDate(date: String): Int?

    @Query("SELECT * FROM hydration_entries WHERE consumptionDate >= :startDate AND consumptionDate <= :endDate ORDER BY consumptionDate ASC, consumedAt ASC")
    fun observeEntriesBetweenDates(startDate: String, endDate: String): Flow<List<HydrationEntryEntity>>

    @Query("SELECT * FROM hydration_entries WHERE consumptionDate >= :startDate AND consumptionDate <= :endDate ORDER BY consumptionDate ASC, consumedAt ASC")
    suspend fun getEntriesBetweenDates(startDate: String, endDate: String): List<HydrationEntryEntity>

    @Query("SELECT * FROM hydration_entries ORDER BY consumedAt ASC")
    suspend fun getAllEntries(): List<HydrationEntryEntity>

    @Query("DELETE FROM hydration_entries")
    suspend fun deleteAllEntries()
}

