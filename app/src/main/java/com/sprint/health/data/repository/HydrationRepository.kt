package com.sprint.health.data.repository

import com.sprint.health.data.local.TransactionRunner

import com.sprint.health.data.local.dao.HydrationEntryDao
import com.sprint.health.data.local.dao.HydrationGoalDao
import com.sprint.health.data.local.dao.SyncOutboxDao
import com.sprint.health.data.local.entity.HydrationEntryEntity
import com.sprint.health.data.local.entity.HydrationGoalEntity
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.sync.SyncEntityType
import com.sprint.health.data.sync.SyncMappers
import com.sprint.health.data.sync.SyncMutationType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

const val DEFAULT_HYDRATION_GOAL_ML = 2500
const val MIN_HYDRATION_ENTRY_ML = 1
const val MAX_HYDRATION_ENTRY_ML = 5000
const val MIN_HYDRATION_GOAL_ML = 100
const val MAX_HYDRATION_GOAL_ML = 10000

data class HydrationEntry(
    val id: String,
    val amountMl: Int,
    val consumedAt: Instant,
    val createdAt: Instant,
    val consumptionDate: LocalDate,
    val timeZoneId: String
)

interface HydrationRepository {
    fun observeTodayIntake(today: LocalDate): Flow<Int?>
    fun observeTotalIntakeForDate(date: LocalDate): Flow<Int?>
    fun observeEntriesForDate(date: LocalDate): Flow<List<HydrationEntry>>
    fun observeWeeklyIntake(weekDates: List<LocalDate>): Flow<Map<LocalDate, Int>>
    fun observeHydrationGoal(today: LocalDate): Flow<Int>
    suspend fun getEntriesForDate(date: LocalDate): List<HydrationEntry>
    suspend fun addEntry(
        amountMl: Int,
        consumedAt: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        id: String = UUID.randomUUID().toString()
    ): Result<String>
    suspend fun deleteEntry(id: String): Result<HydrationEntry?>
    suspend fun restoreEntry(entry: HydrationEntry): Result<Unit>
    suspend fun setHydrationGoal(
        targetMl: Int,
        effectiveDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): Result<Unit>
}

class RoomHydrationRepository(
    private val entryDao: HydrationEntryDao,
    private val goalDao: HydrationGoalDao,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncOutboxDao: SyncOutboxDao? = null,
    private val transactions: TransactionRunner = TransactionRunner.Direct
) : HydrationRepository {

    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    override fun observeTodayIntake(today: LocalDate): Flow<Int?> {
        val dateStr = today.format(dateFormatter)
        return entryDao.observeTotalVolumeForDate(dateStr)
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override fun observeTotalIntakeForDate(date: LocalDate): Flow<Int?> {
        val dateStr = date.format(dateFormatter)
        return entryDao.observeTotalVolumeForDate(dateStr)
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override fun observeEntriesForDate(date: LocalDate): Flow<List<HydrationEntry>> {
        val dateStr = date.format(dateFormatter)
        return entryDao.observeEntriesForDate(dateStr)
            .map { entities -> entities.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override fun observeWeeklyIntake(weekDates: List<LocalDate>): Flow<Map<LocalDate, Int>> {
        if (weekDates.isEmpty()) {
            return kotlinx.coroutines.flow.flowOf(emptyMap())
        }
        val sortedDates = weekDates.sorted()
        val startStr = sortedDates.first().format(dateFormatter)
        val endStr = sortedDates.last().format(dateFormatter)

        return entryDao.observeEntriesBetweenDates(startStr, endStr)
            .map { entities ->
                val grouped = entities.groupBy { LocalDate.parse(it.consumptionDate) }
                weekDates.associateWith { date ->
                    grouped[date]?.sumOf { it.amountMl } ?: 0
                }
            }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override fun observeHydrationGoal(today: LocalDate): Flow<Int> {
        val dateStr = today.format(dateFormatter)
        return goalDao.observeLatestGoalForDate(dateStr)
            .map { it?.targetMl ?: DEFAULT_HYDRATION_GOAL_ML }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override suspend fun getEntriesForDate(date: LocalDate): List<HydrationEntry> = withContext(ioDispatcher) {
        val dateStr = date.format(dateFormatter)
        entryDao.getEntriesForDate(dateStr).map { it.toDomain() }
    }

    override suspend fun addEntry(
        amountMl: Int,
        consumedAt: Instant,
        zone: ZoneId,
        id: String
    ): Result<String> = withContext(ioDispatcher) {
        if (amountMl < MIN_HYDRATION_ENTRY_ML) {
            return@withContext Result.failure(IllegalArgumentException("Amount must be at least $MIN_HYDRATION_ENTRY_ML mL"))
        }
        if (amountMl > MAX_HYDRATION_ENTRY_ML) {
            return@withContext Result.failure(IllegalArgumentException("Amount cannot exceed $MAX_HYDRATION_ENTRY_ML mL"))
        }

        val now = clock.instant()
        // Allow a 5-minute clock drift tolerance
        if (consumedAt.isAfter(now.plus(Duration.ofMinutes(5)))) {
            return@withContext Result.failure(IllegalArgumentException("Future consumption times are not supported"))
        }

        val consumptionDate = consumedAt.atZone(zone).toLocalDate()
        val entryId = id.ifBlank { UUID.randomUUID().toString() }
        val entity = HydrationEntryEntity(
            id = entryId,
            amountMl = amountMl,
            consumedAt = consumedAt.toEpochMilli(),
            createdAt = now.toEpochMilli(),
            consumptionDate = consumptionDate.format(dateFormatter),
            timeZoneId = zone.id
        )

        try {
            transactions.inTransaction {
            entryDao.insertEntry(entity)
            syncOutboxDao?.insert(
                SyncOutboxEntity(
                    id = UUID.randomUUID().toString(),
                    entityType = SyncEntityType.HYDRATION_ENTRY,
                    entityId = entryId,
                    mutationType = SyncMutationType.UPSERT,
                    payloadJson = SyncMappers.hydrationEntryToJson(entity, "").toString(),
                    createdAtEpochMs = entity.createdAt
                )
            )
            }
            Result.success(entryId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteEntry(id: String): Result<HydrationEntry?> = withContext(ioDispatcher) {
        try {
            transactions.inTransaction {
            val existing = entryDao.getEntryById(id)
            if (existing != null) {
                entryDao.deleteEntryById(id)
                syncOutboxDao?.insert(
                    SyncOutboxEntity(
                        id = UUID.randomUUID().toString(),
                        entityType = SyncEntityType.HYDRATION_ENTRY,
                        entityId = id,
                        mutationType = SyncMutationType.DELETE,
                        payloadJson = SyncMappers.hydrationEntryToJson(existing, "", isDeleted = true).toString(),
                        createdAtEpochMs = clock.millis()
                    )
                )
                Result.success(existing.toDomain())
            } else {
                Result.success(null)
            }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun restoreEntry(entry: HydrationEntry): Result<Unit> = withContext(ioDispatcher) {
        try {
            val entity = entry.toEntity().let { original ->
                // Undo is an explicit recreation. A synchronized deleted ID stays deleted.
                if (syncOutboxDao == null) original else original.copy(
                    id = UUID.nameUUIDFromBytes(("restore:" + original.id).toByteArray(Charsets.UTF_8)).toString())
            }
            transactions.inTransaction {
            entryDao.insertEntry(entity)
            syncOutboxDao?.insert(
                SyncOutboxEntity(
                    id = UUID.randomUUID().toString(),
                    entityType = SyncEntityType.HYDRATION_ENTRY,
                    entityId = entity.id,
                    mutationType = SyncMutationType.UPSERT,
                    payloadJson = SyncMappers.hydrationEntryToJson(entity, "").toString(),
                    createdAtEpochMs = entity.createdAt
                )
            )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setHydrationGoal(
        targetMl: Int,
        effectiveDate: LocalDate,
        zone: ZoneId
    ): Result<Unit> = withContext(ioDispatcher) {
        if (targetMl < MIN_HYDRATION_GOAL_ML) {
            return@withContext Result.failure(IllegalArgumentException("Hydration goal must be at least $MIN_HYDRATION_GOAL_ML mL"))
        }
        if (targetMl > MAX_HYDRATION_GOAL_ML) {
            return@withContext Result.failure(IllegalArgumentException("Hydration goal cannot exceed $MAX_HYDRATION_GOAL_ML mL"))
        }

        val entity = HydrationGoalEntity(
            id = UUID.randomUUID().toString(),
            targetMl = targetMl,
            effectiveDate = effectiveDate.format(dateFormatter),
            createdAt = clock.millis(),
            timeZoneId = zone.id
        )
        try {
            transactions.inTransaction {
            goalDao.insertGoal(entity)
            syncOutboxDao?.insert(
                SyncOutboxEntity(
                    id = UUID.randomUUID().toString(),
                    entityType = SyncEntityType.HYDRATION_GOAL,
                    entityId = entity.id,
                    mutationType = SyncMutationType.UPSERT,
                    payloadJson = SyncMappers.hydrationGoalToJson(entity, "").toString(),
                    createdAtEpochMs = entity.createdAt
                )
            )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun HydrationEntryEntity.toDomain(): HydrationEntry = HydrationEntry(
        id = id,
        amountMl = amountMl,
        consumedAt = Instant.ofEpochMilli(consumedAt),
        createdAt = Instant.ofEpochMilli(createdAt),
        consumptionDate = LocalDate.parse(consumptionDate),
        timeZoneId = timeZoneId
    )

    private fun HydrationEntry.toEntity(): HydrationEntryEntity = HydrationEntryEntity(
        id = id,
        amountMl = amountMl,
        consumedAt = consumedAt.toEpochMilli(),
        createdAt = createdAt.toEpochMilli(),
        consumptionDate = consumptionDate.format(dateFormatter),
        timeZoneId = timeZoneId
    )
}
