package com.sprint.health.data.repository

import com.sprint.health.data.local.TransactionRunner

import com.sprint.health.data.local.dao.BodyWeightEntryDao
import com.sprint.health.data.local.dao.SyncOutboxDao
import com.sprint.health.data.local.entity.BodyWeightEntryEntity
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.sync.SyncEntityType
import com.sprint.health.data.sync.SyncMappers
import com.sprint.health.data.sync.SyncMutationType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

class RoomBodyWeightRepository(
    private val dao: BodyWeightEntryDao,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val syncOutboxDao: SyncOutboxDao? = null,
    private val transactions: TransactionRunner = TransactionRunner.Direct
) : BodyWeightRepository {

    private fun BodyWeightEntryEntity.toDomain(): BodyWeightRecord {
        val parsedZone = runCatching { ZoneId.of(timeZoneId) }.getOrDefault(ZoneId.systemDefault())
        return BodyWeightRecord(
            id = id,
            weightGrams = weightGrams,
            measuredAt = Instant.ofEpochMilli(measuredAt),
            measurementDate = LocalDate.parse(measurementDate, DateTimeFormatter.ISO_LOCAL_DATE),
            createdAt = Instant.ofEpochMilli(createdAt),
            note = note,
            zone = parsedZone
        )
    }

    private fun BodyWeightRecord.toEntity(): BodyWeightEntryEntity {
        return BodyWeightEntryEntity(
            id = id,
            weightGrams = weightGrams,
            measuredAt = measuredAt.toEpochMilli(),
            measurementDate = measurementDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
            createdAt = createdAt.toEpochMilli(),
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            timeZoneId = zone.id
        )
    }

    override fun observeLatestRecord(): Flow<BodyWeightRecord?> =
        dao.observeLatestEntry().map { it?.toDomain() }

    override suspend fun getLatestRecord(): BodyWeightRecord? =
        dao.getLatestEntry()?.toDomain()

    override fun observeAllRecords(): Flow<List<BodyWeightRecord>> =
        dao.observeAllEntries().map { list -> list.map { it.toDomain() } }

    override suspend fun getAllRecords(): List<BodyWeightRecord> =
        dao.getAllEntries().map { it.toDomain() }

    override fun observeRecordsBetween(startDate: LocalDate, endDate: LocalDate): Flow<List<BodyWeightRecord>> =
        dao.observeEntriesBetweenDates(
            startDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        ).map { list -> list.map { it.toDomain() } }

    override suspend fun getRecordsBetween(startDate: LocalDate, endDate: LocalDate): List<BodyWeightRecord> =
        dao.getEntriesBetweenDates(
            startDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        ).map { it.toDomain() }

    override fun observeRecordsForDate(date: LocalDate): Flow<List<BodyWeightRecord>> =
        dao.observeEntriesForDate(date.format(DateTimeFormatter.ISO_LOCAL_DATE))
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getRecordsForDate(date: LocalDate): List<BodyWeightRecord> =
        dao.getEntriesForDate(date.format(DateTimeFormatter.ISO_LOCAL_DATE))
            .map { it.toDomain() }

    override suspend fun addRecord(
        weightGrams: Int,
        measuredAt: Instant,
        note: String?,
        zone: ZoneId,
        id: String
    ): Result<String> {
        val now = clock.instant()
        if (weightGrams < BodyWeightRecord.MIN_WEIGHT_GRAMS || weightGrams > BodyWeightRecord.MAX_WEIGHT_GRAMS) {
            return Result.failure(
                IllegalArgumentException("Weight must be between ${BodyWeightRecord.MIN_WEIGHT_GRAMS}g and ${BodyWeightRecord.MAX_WEIGHT_GRAMS}g, got $weightGrams")
            )
        }
        val maxAllowedTime = now.plus(Duration.ofMinutes(5))
        if (measuredAt.isAfter(maxAllowedTime)) {
            return Result.failure(
                IllegalArgumentException("Measurement timestamp cannot be in the future beyond 5 minutes drift tolerance")
            )
        }

        val measurementDate = measuredAt.atZone(zone).toLocalDate()
        val cleanedNote = note?.trim()?.take(BodyWeightRecord.MAX_NOTE_LENGTH)?.takeIf { it.isNotEmpty() }
        val entity = BodyWeightEntryEntity(
            id = id,
            weightGrams = weightGrams,
            measuredAt = measuredAt.toEpochMilli(),
            measurementDate = measurementDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
            createdAt = now.toEpochMilli(),
            note = cleanedNote,
            timeZoneId = zone.id
        )

        transactions.inTransaction {
        dao.insertEntry(entity)
        syncOutboxDao?.insert(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = SyncEntityType.BODY_WEIGHT_ENTRY,
                entityId = id,
                mutationType = SyncMutationType.UPSERT,
                payloadJson = SyncMappers.bodyWeightEntryToJson(entity, "").toString(),
                createdAtEpochMs = entity.createdAt
            )
        )
        }
        return Result.success(id)
    }

    override suspend fun updateRecord(
        id: String,
        weightGrams: Int,
        measuredAt: Instant,
        note: String?,
        zone: ZoneId
    ): Result<Unit> {
        val existing = dao.getEntryById(id)
            ?: return Result.failure(NoSuchElementException("No weight record found with ID $id"))

        val now = clock.instant()
        if (weightGrams < BodyWeightRecord.MIN_WEIGHT_GRAMS || weightGrams > BodyWeightRecord.MAX_WEIGHT_GRAMS) {
            return Result.failure(
                IllegalArgumentException("Weight must be between ${BodyWeightRecord.MIN_WEIGHT_GRAMS}g and ${BodyWeightRecord.MAX_WEIGHT_GRAMS}g, got $weightGrams")
            )
        }
        val maxAllowedTime = now.plus(Duration.ofMinutes(5))
        if (measuredAt.isAfter(maxAllowedTime)) {
            return Result.failure(
                IllegalArgumentException("Measurement timestamp cannot be in the future beyond 5 minutes drift tolerance")
            )
        }

        val measurementDate = measuredAt.atZone(zone).toLocalDate()
        val cleanedNote = note?.trim()?.take(BodyWeightRecord.MAX_NOTE_LENGTH)?.takeIf { it.isNotEmpty() }
        val updated = existing.copy(
            weightGrams = weightGrams,
            measuredAt = measuredAt.toEpochMilli(),
            measurementDate = measurementDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
            note = cleanedNote,
            timeZoneId = zone.id
        )

        transactions.inTransaction {
        dao.updateEntry(updated)
        syncOutboxDao?.insert(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = SyncEntityType.BODY_WEIGHT_ENTRY,
                entityId = id,
                mutationType = SyncMutationType.UPSERT,
                payloadJson = SyncMappers.bodyWeightEntryToJson(updated, "").toString(),
                createdAtEpochMs = now.toEpochMilli()
            )
        )
        }
        return Result.success(Unit)
    }

    override suspend fun deleteRecord(id: String): Result<BodyWeightRecord> = transactions.inTransaction deletion@{
        val existing = dao.getEntryById(id)
            ?: return@deletion Result.failure(NoSuchElementException("No weight record found with ID $id"))

        // Local delete and tombstone mutation commit together, so a remote record can never
        // be resurrected by a later pull because its DELETE was lost.
        val deletedCount = dao.deleteEntryById(id)
        if (deletedCount > 0) {
            syncOutboxDao?.insert(
                SyncOutboxEntity(
                    id = UUID.randomUUID().toString(),
                    entityType = SyncEntityType.BODY_WEIGHT_ENTRY,
                    entityId = id,
                    mutationType = SyncMutationType.DELETE,
                    payloadJson = SyncMappers.bodyWeightEntryToJson(existing, "", isDeleted = true).toString(),
                    createdAtEpochMs = clock.millis()
                )
            )
            Result.success(existing.toDomain())
        } else {
            Result.failure(IllegalStateException("Failed to delete record $id"))
        }
    }

    override suspend fun restoreRecord(record: BodyWeightRecord): Result<Unit> {
        val entity = record.toEntity().let { original ->
                // Undo is an explicit recreation. A synchronized deleted ID stays deleted.
                if (syncOutboxDao == null) original else original.copy(
                    id = UUID.nameUUIDFromBytes(("restore:" + original.id).toByteArray(Charsets.UTF_8)).toString())
            }
        transactions.inTransaction {
        dao.insertEntry(entity)
        syncOutboxDao?.insert(
            SyncOutboxEntity(
                id = UUID.randomUUID().toString(),
                entityType = SyncEntityType.BODY_WEIGHT_ENTRY,
                entityId = entity.id,
                mutationType = SyncMutationType.UPSERT,
                payloadJson = SyncMappers.bodyWeightEntryToJson(entity, "").toString(),
                createdAtEpochMs = record.createdAt.toEpochMilli()
            )
        )
        }
        return Result.success(Unit)
    }
}

