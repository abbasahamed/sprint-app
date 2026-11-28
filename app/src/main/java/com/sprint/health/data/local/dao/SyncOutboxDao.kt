package com.sprint.health.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sprint.health.data.local.entity.SyncOutboxEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncOutboxDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SyncOutboxEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<SyncOutboxEntity>)

    @Query("SELECT * FROM sync_outbox ORDER BY enqueueSequence ASC LIMIT :limit")
    suspend fun getPendingMutations(limit: Int = 100): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE attemptCount < :maxAttempts ORDER BY enqueueSequence ASC LIMIT :limit")
    suspend fun getActivePendingMutations(maxAttempts: Int = 5, limit: Int = 100): List<SyncOutboxEntity>

    @Query("""
        SELECT item.* FROM sync_outbox AS item
        WHERE item.attemptCount < :maxAttempts
        AND NOT EXISTS (
            SELECT 1 FROM sync_outbox AS held
            WHERE held.entityType = item.entityType AND held.entityId = item.entityId
              AND (item.mutationType <> 'DELETE' OR held.mutationType = 'DELETE')
              AND (held.errorMessage LIKE 'Conflict%'
                   OR held.errorMessage LIKE 'Pending: PROTOCOL%'
                   OR held.errorMessage LIKE 'Pending: COMPATIBILITY%')
        )
        ORDER BY item.enqueueSequence ASC LIMIT :limit
    """)
    suspend fun getAutomaticMutations(maxAttempts: Int, limit: Int): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE entityType = :entityType AND entityId = :entityId ORDER BY enqueueSequence ASC")
    suspend fun getMutationsForEntity(entityType: String, entityId: String): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE id = :id")
    suspend fun getMutation(id: String): SyncOutboxEntity?

    @Query("UPDATE sync_outbox SET payloadJson = :payload WHERE id = :id AND dispatchedGraphJson IS NULL")
    suspend fun upgradePayload(id: String, payload: String)

    @Query("UPDATE sync_outbox SET dispatchedGraphJson = :payload WHERE id = :id AND dispatchedGraphJson IS NULL")
    suspend fun pinGraphPayload(id: String, payload: String): Int

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM sync_outbox WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM sync_outbox WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun deleteByEntity(entityType: String, entityId: String)

    @Query("UPDATE sync_outbox SET attemptCount = :attemptCount, lastAttemptEpochMs = :lastAttemptEpochMs, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateAttempt(id: String, attemptCount: Int, lastAttemptEpochMs: Long, errorMessage: String?)

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun countPending(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox")
    suspend fun countPendingDirect(): Int

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE attemptCount >= :maxAttempts")
    fun countQuarantined(maxAttempts: Int = 5): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE attemptCount >= :maxAttempts")
    suspend fun countQuarantinedDirect(maxAttempts: Int = 5): Int

    @Query("DELETE FROM sync_outbox")
    suspend fun clearAll()
}

