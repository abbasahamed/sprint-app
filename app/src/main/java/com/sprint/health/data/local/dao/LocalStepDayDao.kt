package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.sprint.health.data.local.entity.LocalStepDayEntity

@Dao
interface LocalStepDayDao {
    @Query("SELECT * FROM local_step_days WHERE localDate IN (:dates)")
    suspend fun daysForDates(dates: List<String>): List<LocalStepDayEntity>

    @Query("SELECT * FROM local_step_days WHERE sessionId = :sessionId AND localDate IN (:dates)")
    suspend fun days(sessionId: String, dates: List<String>): List<LocalStepDayEntity>

    @Query("SELECT * FROM local_step_days WHERE sessionId = :sessionId AND localDate = :date AND timeZoneId = :zone LIMIT 1")
    suspend fun day(sessionId: String, date: String, zone: String): LocalStepDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replace(day: LocalStepDayEntity)

    /** A retention-clipped response may not erase a wider saved window. A genuine correction can decrease a total. */
    @Transaction
    suspend fun reconcile(candidate: LocalStepDayEntity) {
        require(candidate.count >= 0 && candidate.windowStart < candidate.windowEnd)
        val previous = day(candidate.sessionId, candidate.localDate, candidate.timeZoneId)
        if (previous == null || (candidate.queriedAt >= previous.queriedAt &&
                    candidate.windowStart <= previous.windowStart && candidate.windowEnd >= previous.windowEnd)) {
            replace(candidate)
        }
    }
}
