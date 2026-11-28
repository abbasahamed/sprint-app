package com.sprint.health.data.repository

import com.sprint.health.data.local.TransactionRunner

import com.sprint.health.data.local.dao.StepGoalDao
import com.sprint.health.data.local.dao.SyncOutboxDao
import com.sprint.health.data.local.entity.StepGoalEntity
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
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

const val DEFAULT_STEP_GOAL = 10_000L
const val MIN_STEP_GOAL = 1L
const val MAX_STEP_GOAL = 100_000L

interface StepGoalRepository {
    fun observeCurrentGoal(today: LocalDate): Flow<Long>
    fun observeGoalForDate(date: LocalDate): Flow<Long>
    fun observeGoalMap(dates: Collection<LocalDate>): Flow<Map<LocalDate, Long>>
    suspend fun getGoalForDate(date: LocalDate): Long
    suspend fun setGoal(targetSteps: Long, effectiveDate: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Result<Unit>
}

class RoomStepGoalRepository(
    private val stepGoalDao: StepGoalDao,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val syncOutboxDao: SyncOutboxDao? = null,
    private val transactions: TransactionRunner = TransactionRunner.Direct
) : StepGoalRepository {

    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    override fun observeCurrentGoal(today: LocalDate): Flow<Long> {
        val dateStr = today.format(dateFormatter)
        return stepGoalDao.observeLatestGoalForDate(dateStr)
            .map { it?.targetSteps ?: DEFAULT_STEP_GOAL }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override fun observeGoalForDate(date: LocalDate): Flow<Long> {
        val dateStr = date.format(dateFormatter)
        return stepGoalDao.observeLatestGoalForDate(dateStr)
            .map { it?.targetSteps ?: DEFAULT_STEP_GOAL }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override fun observeGoalMap(dates: Collection<LocalDate>): Flow<Map<LocalDate, Long>> {
        return stepGoalDao.observeAllGoals()
            .map { allGoals ->
                resolveGoalMap(dates, allGoals)
            }
            .distinctUntilChanged()
            .flowOn(ioDispatcher)
    }

    override suspend fun getGoalForDate(date: LocalDate): Long = withContext(ioDispatcher) {
        val dateStr = date.format(dateFormatter)
        val goalEntity = stepGoalDao.getLatestGoalForDate(dateStr)
        goalEntity?.targetSteps ?: DEFAULT_STEP_GOAL
    }

    override suspend fun setGoal(
        targetSteps: Long,
        effectiveDate: LocalDate,
        zone: ZoneId
    ): Result<Unit> = withContext(ioDispatcher) {
        if (targetSteps < MIN_STEP_GOAL) {
            return@withContext Result.failure(IllegalArgumentException("Step goal must be at least $MIN_STEP_GOAL"))
        }
        if (targetSteps > MAX_STEP_GOAL) {
            return@withContext Result.failure(IllegalArgumentException("Step goal cannot exceed $MAX_STEP_GOAL"))
        }

        try {
            val entity = StepGoalEntity(
                id = UUID.randomUUID().toString(),
                targetSteps = targetSteps,
                effectiveDate = effectiveDate.format(dateFormatter),
                createdAt = clock.millis(),
                timeZoneId = zone.id
            )
            transactions.inTransaction {
            stepGoalDao.insertGoal(entity)
            syncOutboxDao?.insert(
                SyncOutboxEntity(
                    id = UUID.randomUUID().toString(),
                    entityType = SyncEntityType.STEP_GOAL,
                    entityId = entity.id,
                    mutationType = SyncMutationType.UPSERT,
                    payloadJson = SyncMappers.stepGoalToJson(entity, "").toString(),
                    createdAtEpochMs = entity.createdAt
                )
            )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun resolveGoalMap(
            dates: Collection<LocalDate>,
            allGoals: List<StepGoalEntity>
        ): Map<LocalDate, Long> {
            val sortedGoals = allGoals.sortedWith(
                compareBy<StepGoalEntity> { LocalDate.parse(it.effectiveDate) }
                    .thenBy { it.createdAt }
            )

            val result = mutableMapOf<LocalDate, Long>()
            for (date in dates) {
                val applicable = sortedGoals.lastOrNull {
                    val eff = LocalDate.parse(it.effectiveDate)
                    !eff.isAfter(date)
                }
                result[date] = applicable?.targetSteps ?: DEFAULT_STEP_GOAL
            }
            return result
        }
    }
}

