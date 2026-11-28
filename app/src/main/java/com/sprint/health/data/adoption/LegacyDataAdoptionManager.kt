package com.sprint.health.data.adoption

import androidx.room.withTransaction
import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.sync.SyncEntityType
import com.sprint.health.data.sync.SyncMappers
import com.sprint.health.data.sync.SyncMutationType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.sprint.health.data.account.SharedPreferencesAccountProfileRepository
import com.sprint.health.data.local.entity.SyncStateEntity
import java.util.UUID

data class LegacyDataSummary(
    val stepGoalsCount: Int,
    val hydrationGoalsCount: Int,
    val hydrationEntriesCount: Int,
    val weightEntriesCount: Int,
    val workoutSessionsCount: Int,
    val customRoutinesCount: Int,
    val totalCount: Int
) {
    val hasDataToAdopt: Boolean get() = totalCount > 0
}

data class AdoptionResult(
    val totalAdopted: Int,
    val message: String
)

class LegacyDataAdoptionManager(
    private val legacyDatabase: SprintDatabase,
    private val targetDatabase: SprintDatabase,
    private val profileRepository: AccountProfileRepository,
    private val lease: com.sprint.health.data.account.AccountLease? = null,
    private val afterTargetCommit: suspend () -> Unit = {}
) {

    private suspend fun <T> accountIO(block: suspend () -> T): T =
        if (lease != null) lease.run { withContext(Dispatchers.IO) { block() } }
        else withContext(Dispatchers.IO) { block() }

    private data class Record(val kind: String, val id: String) {
        val key get() = "${GuestAdoptionLedger.PREFIX}$kind:$id"
    }

    private suspend fun records(): List<Record> = buildList {
        legacyDatabase.stepGoalDao().getAllGoals().forEach { add(Record("step", it.id)) }
        legacyDatabase.hydrationGoalDao().getAllGoals().forEach { add(Record("hydration_goal", it.id)) }
        legacyDatabase.hydrationEntryDao().getAllEntries().forEach { add(Record("hydration", it.id)) }
        legacyDatabase.bodyWeightEntryDao().getAllEntries().forEach { add(Record("weight", it.id)) }
        legacyDatabase.workoutSessionDao().getCompletedSessions().forEach { add(Record("workout", it.id)) }
        legacyDatabase.workoutRoutineDao().getCustomRoutines().forEach { add(Record("routine", it.id)) }
    }

    suspend fun checkAvailableLegacyData(): LegacyDataSummary = accountIO {
        lease?.requireActive()
        val owner = lease?.userId?.let(SharedPreferencesAccountProfileRepository::hashAccountId)
        val available = legacyDatabase.withTransaction {
            records().filter {
                val claim = legacyDatabase.syncStateDao().getState(it.key)?.value
                claim == null || claim == owner
            }
        }
        val sg = available.count { it.kind == "step" }
        val hg = available.count { it.kind == "hydration_goal" }
        val he = available.count { it.kind == "hydration" }
        val bw = available.count { it.kind == "weight" }
        val ws = available.count { it.kind == "workout" }
        val wr = available.count { it.kind == "routine" }
        val total = sg + hg + he + bw + ws + wr

        lease?.requireActive()
        LegacyDataSummary(
            stepGoalsCount = sg,
            hydrationGoalsCount = hg,
            hydrationEntriesCount = he,
            weightEntriesCount = bw,
            workoutSessionsCount = ws,
            customRoutinesCount = wr,
            totalCount = total
        )
    }

    suspend fun adoptLegacyData(userId: String): Result<AdoptionResult> = accountIO {
        lease?.requireActive()
        try {
            lease?.requireActive(userId)
            adoptionMutex.withLock {
                check(legacyDatabase !== targetDatabase) { "Adoption requires separate account storage" }
                val owner = SharedPreferencesAccountProfileRepository.hashAccountId(userId)
                val now = System.currentTimeMillis()
                var totalAdopted = 0

                val claimed = legacyDatabase.withTransaction {
                    lease?.requireActive(userId)
                    val ledger = legacyDatabase.syncStateDao()
                    records().filter { record ->
                        val existing = ledger.getState(record.key)?.value
                        if (existing == null) ledger.setState(SyncStateEntity(record.key, owner, now))
                        existing == null || existing == owner
                    }.toSet()
                }
                if (claimed.isEmpty()) return@accountIO Result.success(AdoptionResult(0, "No records available to adopt"))

                targetDatabase.withTransaction {
                    lease?.requireActive(userId)
                    val receipts = targetDatabase.syncStateDao()
                    suspend fun shouldCopy(kind: String, id: String): Boolean {
                        val record = Record(kind, id)
                        return record in claimed && receipts.getState(record.key) == null
                    }
                    val outboxDao = targetDatabase.syncOutboxDao()

                    // 1. Step Goals
                    val stepGoals = legacyDatabase.stepGoalDao().getAllGoals()
                    for (goal in stepGoals) {
                        if (!shouldCopy("step", goal.id)) continue
                        check(!(targetDatabase.stepGoalDao().getAllGoals().any { it.id == goal.id })) { "A guest record conflicts with existing account data" }
                        targetDatabase.stepGoalDao().insertGoal(goal)
                        outboxDao.insert(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                entityType = SyncEntityType.STEP_GOAL,
                                entityId = goal.id,
                                mutationType = SyncMutationType.UPSERT,
                                payloadJson = SyncMappers.stepGoalToJson(goal, userId).toString(),
                                createdAtEpochMs = now
                            )
                        )
                        totalAdopted++
                    }

                    // 2. Hydration Goals
                    val hydrationGoals = legacyDatabase.hydrationGoalDao().getAllGoals()
                    for (goal in hydrationGoals) {
                        if (!shouldCopy("hydration_goal", goal.id)) continue
                        check(!(targetDatabase.hydrationGoalDao().getAllGoals().any { it.id == goal.id })) { "A guest record conflicts with existing account data" }
                        targetDatabase.hydrationGoalDao().insertGoal(goal)
                        outboxDao.insert(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                entityType = SyncEntityType.HYDRATION_GOAL,
                                entityId = goal.id,
                                mutationType = SyncMutationType.UPSERT,
                                payloadJson = SyncMappers.hydrationGoalToJson(goal, userId).toString(),
                                createdAtEpochMs = now
                            )
                        )
                        totalAdopted++
                    }

                    // 3. Hydration Entries
                    val hydrationEntries = legacyDatabase.hydrationEntryDao().getAllEntries()
                    for (entry in hydrationEntries) {
                        if (!shouldCopy("hydration", entry.id)) continue
                        check(!(targetDatabase.hydrationEntryDao().getEntryById(entry.id) != null)) { "A guest record conflicts with existing account data" }
                        targetDatabase.hydrationEntryDao().insertEntry(entry)
                        outboxDao.insert(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                entityType = SyncEntityType.HYDRATION_ENTRY,
                                entityId = entry.id,
                                mutationType = SyncMutationType.UPSERT,
                                payloadJson = SyncMappers.hydrationEntryToJson(entry, userId).toString(),
                                createdAtEpochMs = now
                            )
                        )
                        totalAdopted++
                    }

                    // 4. Body Weight Entries
                    val weightEntries = legacyDatabase.bodyWeightEntryDao().getAllEntries()
                    for (entry in weightEntries) {
                        if (!shouldCopy("weight", entry.id)) continue
                        check(!(targetDatabase.bodyWeightEntryDao().getEntryById(entry.id) != null)) { "A guest record conflicts with existing account data" }
                        targetDatabase.bodyWeightEntryDao().insertEntry(entry)
                        outboxDao.insert(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                entityType = SyncEntityType.BODY_WEIGHT_ENTRY,
                                entityId = entry.id,
                                mutationType = SyncMutationType.UPSERT,
                                payloadJson = SyncMappers.bodyWeightEntryToJson(entry, userId).toString(),
                                createdAtEpochMs = now
                            )
                        )
                        totalAdopted++
                    }

                    // 5. Workout Sessions with Exercises and Sets
                    val sessionsWithEx = legacyDatabase.workoutSessionDao().getCompletedSessionsWithExercises()
                    for (sWithEx in sessionsWithEx) {
                        if (!shouldCopy("workout", sWithEx.session.id)) continue
                        check(!(targetDatabase.workoutSessionDao().getSessionById(sWithEx.session.id) != null)) { "A guest record conflicts with existing account data" }
                        targetDatabase.workoutSessionDao().insertSession(sWithEx.session)
                        for (exWithSets in sWithEx.exercises) {
                            targetDatabase.workoutExerciseDao().insertExercise(exWithSets.exercise)
                            targetDatabase.workoutSetDao().insertSets(exWithSets.sets)
                        }
                        outboxDao.insert(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                entityType = SyncEntityType.WORKOUT_SESSION,
                                entityId = sWithEx.session.id,
                                mutationType = SyncMutationType.UPSERT,
                                payloadJson = com.sprint.health.data.sync.TrainingGraph.workout(sWithEx, userId).toString(),
                                createdAtEpochMs = now
                            )
                        )
                        totalAdopted++
                    }

                    // 6. Custom Workout Routines with Exercises and Sets
                    val customRoutines = legacyDatabase.workoutRoutineDao().getCustomRoutines()
                    for (routine in customRoutines) {
                        if (!shouldCopy("routine", routine.id)) continue
                        check(!(targetDatabase.workoutRoutineDao().getRoutineById(routine.id) != null)) { "A guest record conflicts with existing account data" }
                        targetDatabase.workoutRoutineDao().insertRoutine(routine)
                        val exercises = legacyDatabase.workoutRoutineDao().getRoutineExercises(routine.id)
                        targetDatabase.workoutRoutineDao().insertRoutineExercises(exercises)
                        for (ex in exercises) {
                            val sets = legacyDatabase.workoutRoutineDao().getRoutineSetsForExercise(ex.id)
                            targetDatabase.workoutRoutineDao().insertRoutineSets(sets)
                        }
                        outboxDao.insert(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                entityType = SyncEntityType.WORKOUT_ROUTINE,
                                entityId = routine.id,
                                mutationType = SyncMutationType.UPSERT,
                                payloadJson = com.sprint.health.data.sync.TrainingGraph.routine(checkNotNull(targetDatabase.workoutRoutineDao().getRoutineWithExercises(routine.id)), userId).toString(),
                                createdAtEpochMs = now
                            )
                        )
                        totalAdopted++
                    }
                    lease?.requireActive(userId)
                    for (record in claimed) receipts.setState(SyncStateEntity(record.key, owner, now))
                }

                lease?.requireActive(userId)
                afterTargetCommit()
                // Target rows, outbox and receipts committed together. Source removal is repeatable.
                legacyDatabase.withTransaction {
                    lease?.requireActive(userId)
                    for (record in claimed) {
                        when (record.kind) {
                            "step" -> legacyDatabase.stepGoalDao().deleteById(record.id)
                            "hydration_goal" -> legacyDatabase.hydrationGoalDao().deleteById(record.id)
                            "hydration" -> legacyDatabase.hydrationEntryDao().deleteEntryById(record.id)
                            "weight" -> legacyDatabase.bodyWeightEntryDao().deleteEntryById(record.id)
                            "workout" -> legacyDatabase.workoutSessionDao().deleteSessionById(record.id)
                            "routine" -> legacyDatabase.workoutRoutineDao().deleteRoutineById(record.id)
                        }
                    }
                    lease?.requireActive(userId)
                }
                profileRepository.setLegacyDataAdopted(true)

                Result.success(
                    AdoptionResult(
                        totalAdopted = totalAdopted,
                        message = "Successfully adopted $totalAdopted records into your account."
                    )
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // Any committed claims and target receipts remain recoverable by this owner.
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    private companion object {
        val adoptionMutex = Mutex()
    }

}
