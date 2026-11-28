package com.sprint.health.data.sync

import androidx.room.withTransaction
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.SyncOutboxEntity
import com.sprint.health.data.local.entity.SyncStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID

class SyncRepository(
    private val database: SprintDatabase,
    private val syncService: SupabaseSyncService,
    private val lease: com.sprint.health.data.account.AccountLease? = null,
    private val isSyncAllowed: () -> Boolean = { true },
    private val tokenRefresher: (suspend () -> Result<String>)? = null,
    private val isAccountAvailable: () -> Boolean = { true }
) {
    private suspend fun <T> accountIO(block: suspend () -> T): T =
        if (lease != null) lease.run { withContext(Dispatchers.IO) { block() } }
        else withContext(Dispatchers.IO) { block() }

    private fun authorize(userId: String) { lease?.requireActive(userId) }
    private fun authorizeFitness(userId: String) {
        authorize(userId)
        check(isAccountAvailable()) { "Account unavailable" }
        check(isSyncAllowed()) { "Cloud Sync consent required" }
    }

    private suspend fun <T> request(userId: String, token: String, call: suspend () -> Result<T>): Result<T> {
        val authorization = SyncRequestAuthorization {
            authorizeFitness(userId)
            if (lease?.canAuthorizeRemote(token) == false) throw UnauthorizedException()
        }
        authorization.check()
        return withContext(authorization) { call() }.also {
            val error = it.exceptionOrNull()
            if (error is kotlinx.coroutines.CancellationException) throw error
            authorizeFitness(userId)
        }
    }

    private val backgroundMutex = kotlinx.coroutines.sync.Mutex()
    internal suspend fun <T> runBackgroundDelivery(block: suspend () -> T): T = backgroundMutex.withLock { block() }

    private val syncMutex = kotlinx.coroutines.sync.Mutex()
    private val outboxDao = database.syncOutboxDao()
    private val stateDao = database.syncStateDao()

    private suspend fun <T> executeWithAuthRetry(
        userId: String,
        initialToken: String,
        onTokenRefreshed: (String) -> Unit = {},
        block: suspend (token: String) -> Result<T>
    ): Result<T> {
        if (!isAccountAvailable() || !isSyncAllowed()) return Result.failure(IllegalStateException("Cloud Sync consent required"))
        if (lease?.canAuthorizeRemote(initialToken) == false) {
            val refreshed = tokenRefresher?.invoke()
                ?: return Result.failure(IllegalStateException("Remote authentication requires refresh"))
            val token = refreshed.getOrElse { return Result.failure(it) }
            authorize(userId)
            lease.requireRemoteToken(token)
            onTokenRefreshed(token)
            return block(token)
        }
        val firstResult = block(initialToken)
        if (firstResult.isSuccess) return firstResult

        val error = firstResult.exceptionOrNull()
        val is401 = SyncFailures.classify(error) == SyncFailureKind.AUTHENTICATION

        if (is401 && tokenRefresher != null) {
            authorizeFitness(userId)
            val refreshRes = tokenRefresher.invoke()
            if (refreshRes.isSuccess) {
                val newToken = refreshRes.getOrThrow()
                onTokenRefreshed(newToken)
                authorize(userId)
                lease?.requireRemoteToken(newToken)
                return block(newToken)
            }
            return Result.failure(requireNotNull(refreshRes.exceptionOrNull()))
        }
        return firstResult
    }

    fun observePendingCount(): Flow<Int> = outboxDao.countPending()

    suspend fun getPendingCount(): Int = accountIO {
        lease?.requireActive()
        outboxDao.countPendingDirect().also { lease?.requireActive() }
    }

    suspend fun hasActivePendingMutations(): Boolean = accountIO {
        lease?.requireActive()
        outboxDao.getActivePendingMutations(maxAttempts = MAX_OUTBOX_ATTEMPTS, limit = 1).isNotEmpty()
            .also { lease?.requireActive() }
    }

    internal suspend fun hasAutomaticWork(): Boolean = accountIO {
        hasAutomaticMutations() || stateDao.getState(KEY_AUTOMATIC_PULL_NEEDED) != null
    }

    private suspend fun hasAutomaticMutations() = outboxDao.getAutomaticMutations(MAX_OUTBOX_ATTEMPTS, 1).isNotEmpty()

    fun observeQuarantinedCount(): Flow<Int> = outboxDao.countQuarantined(MAX_OUTBOX_ATTEMPTS)

    suspend fun getQuarantinedCount(): Int = accountIO {
        lease?.requireActive()
        outboxDao.countQuarantinedDirect(MAX_OUTBOX_ATTEMPTS).also { lease?.requireActive() }
    }

    suspend fun getConflicts(userId: String): List<SyncConflictInfo> = accountIO {
        authorize(userId)
        outboxDao.getPendingMutations(Int.MAX_VALUE)
            .filter { it.errorMessage?.contains("Conflict", ignoreCase = true) == true }
            .map { SyncConflictInfo(it.entityType, it.entityId, SyncFailures.sanitizeStored(it.errorMessage) ?: "", it.lastAttemptEpochMs) }
    }

    suspend fun resolveConflict(
        userId: String,
        entityType: String,
        entityId: String,
        resolution: ConflictResolution,
        accessToken: String? = null
    ): Result<Unit> = syncMutex.withLock { accountIO {
        authorize(userId)
        SyncFailures.contain {
            database.withTransaction {
                authorize(userId)
                val mutations = outboxDao.getMutationsForEntity(entityType, entityId)
                if (mutations.isEmpty()) return@withTransaction
                when (resolution) {
                    ConflictResolution.KEEP_REMOTE -> {
                        outboxDao.deleteByEntity(entityType, entityId)
                        stateDao.deleteState("remote_revision:$entityType:$entityId")
                        stateDao.deleteState("remote_observed_revision:$entityType:$entityId")
                        stateDao.deleteState(appliedGraphKey(entityType, entityId))
                    }
                    ConflictResolution.KEEP_LOCAL -> {
                        val revisionKey = "remote_revision:$entityType:$entityId"
                        val observedKey = "remote_observed_revision:$entityType:$entityId"
                        val revision = if (TrainingGraph.isTraining(entityType)) {
                            val observed = stateDao.getState(observedKey)
                            if (observed != null) {
                                stateDao.setState(SyncStateEntity(revisionKey, observed.value, System.currentTimeMillis()))
                                stateDao.deleteState(observedKey)
                            }
                            stateDao.getState(revisionKey)?.value?.toIntOrNull()
                        } else null
                        val timestamp = Instant.now().toString()
                        for (item in mutations) {
                            val payload = JSONObject(item.payloadJson).apply {
                                put("updated_at", timestamp)
                                if (revision != null) put("expected_revision", revision)
                            }
                            outboxDao.deleteById(item.id)
                            outboxDao.insert(item.copy(
                                id = UUID.randomUUID().toString(),
                                enqueueSequence = 0,
                                dispatchedGraphJson = null,
                                payloadJson = payload.toString(),
                                errorMessage = null,
                                attemptCount = 0,
                                lastAttemptEpochMs = 0
                            ))
                        }
                    }
                }
                authorize(userId)
            }
            if (resolution == ConflictResolution.KEEP_REMOTE && accessToken != null) {
                pullRemoteChanges(userId, accessToken).getOrThrow()
            }
            Result.success(Unit)
        }
    } }

    suspend fun getLastSyncTimestampEpochMs(): Long? = accountIO {
        lease?.requireActive()
        stateDao.getState(KEY_LAST_SYNC_EPOCH_MS)?.value?.toLongOrNull().also { lease?.requireActive() }
    }

    suspend fun setLastSyncTimestampEpochMs(epochMs: Long) = accountIO {
        stateDao.setState(
            SyncStateEntity(
                key = KEY_LAST_SYNC_EPOCH_MS,
                value = epochMs.toString(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun enqueueMutation(
        entityType: String,
        entityId: String,
        mutationType: String,
        payload: JSONObject
    ) = accountIO {
        val outbox = SyncOutboxEntity(
            id = UUID.randomUUID().toString(),
            entityType = entityType,
            entityId = entityId,
            mutationType = mutationType,
            payloadJson = payload.toString(),
            createdAtEpochMs = System.currentTimeMillis(),
            attemptCount = 0
        )
        outboxDao.insert(outbox)
    }

    /**
     * Seeds the outbox with all existing account-scoped local data.
     * Used when cloud sync is first enabled or when legacy data is adopted.
     */
    suspend fun enqueueAllAccountData(userId: String) = accountIO {
        authorize(userId)
        database.withTransaction {
            val now = System.currentTimeMillis()

            // 1. Step Goals
            val stepGoals = database.stepGoalDao().getAllGoals()
            stepGoals.forEach { goal ->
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
            }

            // 2. Hydration Goals
            val hydrationGoals = database.hydrationGoalDao().getAllGoals()
            hydrationGoals.forEach { goal ->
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
            }

            // 3. Hydration Entries
            val hydrationEntries = database.hydrationEntryDao().getAllEntries()
            hydrationEntries.forEach { entry ->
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
            }

            // 4. Body Weight Entries
            val weightEntries = database.bodyWeightEntryDao().getAllEntries()
            weightEntries.forEach { entry ->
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
            }

            // 5. Workout Routines
            val routines = database.workoutRoutineDao().getCustomRoutines()
            routines.forEach { routine ->
                val graph=checkNotNull(database.workoutRoutineDao().getRoutineWithExercises(routine.id))
                if(graph.exercises.isEmpty() && stateDao.getState("training_metadata:WORKOUT_ROUTINE:${routine.id}")!=null) return@forEach
                outboxDao.insert(
                    SyncOutboxEntity(
                        id = UUID.randomUUID().toString(),
                        entityType = SyncEntityType.WORKOUT_ROUTINE,
                        entityId = routine.id,
                        mutationType = SyncMutationType.UPSERT,
                        payloadJson = TrainingGraph.routine(checkNotNull(database.workoutRoutineDao().getRoutineWithExercises(routine.id)), userId).toString(),
                        createdAtEpochMs = now
                    )
                )
            }

            // 6. Workout Sessions (Completed only)
            val sessions = database.workoutSessionDao().getCompletedSessions()
            sessions.forEach { session ->
                outboxDao.insert(
                    SyncOutboxEntity(
                        id = UUID.randomUUID().toString(),
                        entityType = SyncEntityType.WORKOUT_SESSION,
                        entityId = session.id,
                        mutationType = SyncMutationType.UPSERT,
                        payloadJson = TrainingGraph.workout(checkNotNull(database.workoutSessionDao().getSessionWithExercises(session.id)), userId).toString(),
                        createdAtEpochMs = now
                    )
                )
            }
        }
    }

    suspend fun pushPendingMutations(userId: String, accessToken: String, automatic: Boolean = false): Result<Int> = accountIO {
        authorize(userId)
        lease?.requireToken(accessToken)
        if (lease?.canAuthorizeRemote(accessToken) == false)
            return@accountIO Result.failure(IllegalStateException("Remote authentication requires refresh"))
        if (!isSyncAllowed()) return@accountIO Result.failure(IllegalStateException("Cloud Sync consent required"))
        if (!syncService.isConfigured) {
            return@accountIO Result.failure(IllegalStateException("Supabase sync service is not configured"))
        }
        // Entry guards above throw for ownership/lease violations. Below, operational failures
        // (network, storage, malformed server data) become a failed Result; cancellation propagates.
        SyncFailures.contain {

        backoffRemaining()?.let { return@accountIO Result.failure(it) } // honour Retry-After without a request
        var pushedCount = 0
        var firstFailure: Throwable? = null
        upgradeTrainingOutbox(userId)
        val pending = if (automatic) outboxDao.getAutomaticMutations(MAX_OUTBOX_ATTEMPTS, OUTBOX_PAGE_SIZE)
        else outboxDao.getActivePendingMutations(MAX_OUTBOX_ATTEMPTS, OUTBOX_PAGE_SIZE)
        if (pending.isEmpty()) return@accountIO Result.success(0)

        for ((type, mutations) in pending.groupBy { it.entityType }) {
            val tableName = tableFor(type) ?: continue
            // One decision per entity in this bounded page. The chosen version is the terminal delete or the
            // newest queued version (queue order, never a client timestamp). Settlement never reaches versions
            // queued after it.
            val versionsByEntity = mutations.groupBy { it.entityId }
            val chosen = versionsByEntity.mapValues { (_, versions) ->
                versions.lastOrNull { it.mutationType == SyncMutationType.DELETE }
                    ?: versions.firstOrNull { it.dispatchedGraphJson != null }
                    ?: versions.last()
            }
            val records = LinkedHashMap<String, JSONObject>()
            for ((entityId, mutation) in chosen) {
                // Unreadable, foreign-owned or identity-mismatched local payloads are isolated and never sent.
                val record = try {
                    TrainingGraph.owned(JSONObject(mutation.payloadJson), userId).apply {
                        val owner = optString("user_id")
                        if (owner.isNotBlank() && owner != userId) throw org.json.JSONException("Outbox owner mismatch")
                        if (opt("id") != entityId) throw org.json.JSONException("Outbox identity mismatch")
                        put("user_id", userId)
                        val tombstone = opt("deleted_at")
                        when (mutation.mutationType) {
                            SyncMutationType.DELETE -> require(tombstone is String && ServerTimestamps.parseOrNull(tombstone) != null)
                            SyncMutationType.UPSERT -> {
                                require(isNull("deleted_at"))
                                if (!TrainingGraph.isTraining(type) || optInt("graph_version", 0) == 0) {
                                    put("deleted_at", JSONObject.NULL)
                                    require(hasMaterialFields(tableName, this))
                                }
                            }
                            else -> error("Unsupported outbox action")
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
                } catch (invalid: Exception) {
                    recordFailure(versionsByEntity.getValue(entityId), SyncFailureKind.VALIDATION, invalid); firstFailure = firstFailure ?: invalid
                    null
                }
                if (record != null) records[entityId] = record
            }
            if (records.isEmpty()) continue
            authorize(userId)
            if (lease?.canAuthorizeRemote(accessToken) == false)
                return@accountIO Result.failure(UnauthorizedException())

            if (TrainingGraph.isTraining(type)) {
                // Each graph is its own authoritative server transaction and its own outcome.
                for ((entityId, record) in records) {
                    authorize(userId)
                    if (!isSyncAllowed()) return@accountIO Result.failure(IllegalStateException("Cloud Sync consent required"))
                    if (lease?.canAuthorizeRemote(accessToken) == false) return@accountIO Result.failure(UnauthorizedException())
                    val versions = versionsByEntity.getValue(entityId)
                    val chosenMutation = chosen.getValue(entityId)
                    val outcome = try { Result.success(pushTrainingRecord(userId, type, tableName, record, accessToken, chosenMutation.id)) }
                        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (error: Exception) { Result.failure(error) }
                    authorize(userId)
                    val error = outcome.exceptionOrNull()
                    if (error == null) { pushedCount += settle(type, entityId, chosenMutation, versions, outcome.getOrThrow()); continue }
                    val kind = SyncFailures.classify(error)
                    recordFailure(versions, kind, error)
                    if (kind.transient) return@accountIO Result.failure(error)
                    firstFailure = firstFailure ?: error
                    if (kind == SyncFailureKind.COMPATIBILITY) break // remaining graphs stay queued untouched
                }
                continue
            }

            // Scalar families: one batch request. On a record-specific rejection, each record is
            // re-sent once on its own; this never becomes an unbounded retry loop.
            val outcomes = LinkedHashMap<String, Result<JSONArray>>()
            val batch = request(userId, accessToken) { syncService.upsertRecords(tableName, records.values.toList(), accessToken) }
            if (batch.isSuccess) {
                records.keys.forEach { outcomes[it] = batch }
            } else {
                val batchError = checkNotNull(batch.exceptionOrNull())
                if (SyncFailures.classify(batchError).transient || records.size == 1) {
                    records.keys.forEach { outcomes[it] = Result.failure(batchError) }
                } else for ((entityId, record) in records) {
                    authorize(userId)
                    if (lease?.canAuthorizeRemote(accessToken) == false) return@accountIO Result.failure(UnauthorizedException())
                    val single = request(userId, accessToken) { syncService.upsertRecords(tableName, listOf(record), accessToken) }
                    outcomes[entityId] = single
                    if (single.isFailure && SyncFailures.classify(single.exceptionOrNull()).transient) {
                        records.keys.filter { it !in outcomes }.forEach { outcomes[it] = Result.failure(checkNotNull(single.exceptionOrNull())) }
                        break
                    }
                }
            }
            authorize(userId)
            var transientFailure: Throwable? = null
            for ((entityId, outcome) in outcomes) {
                val versions = versionsByEntity.getValue(entityId)
                val chosenMutation = chosen.getValue(entityId)
                val error = outcome.exceptionOrNull()
                if (error != null) {
                    val kind = SyncFailures.classify(error)
                    recordFailure(versions, kind, error)
                    if (kind.transient) transientFailure = transientFailure ?: error else firstFailure = firstFailure ?: error
                    continue
                }
                // A terminal delete is proven by the receipt RPC's success. A live write needs its own row
                // to come back with the same owner and the same material values; timestamps prove nothing.
                val ack = if (chosenMutation.mutationType == SyncMutationType.DELETE) Acknowledgment.MATCH
                    else verifyAcknowledgment(tableName, records.getValue(entityId), outcome.getOrThrow())
                when (ack) {
                    Acknowledgment.MATCH -> pushedCount += settle(type, entityId, chosenMutation, versions, Settlement.NONE)
                    Acknowledgment.DIFFERS -> {
                        // The server kept a different version (e.g. guard_sync_record): genuine conflict, kept for the user.
                        val now = System.currentTimeMillis()
                        versions.forEach { outboxDao.updateAttempt(it.id, it.attemptCount, now, SyncFailures.REMOTE_DIFFERS) }
                        firstFailure = firstFailure ?: SyncRemoteDiffersException()
                    }
                    Acknowledgment.INVALID -> {
                        val protocol = SyncProtocolException("acknowledgment")
                        recordFailure(versions, SyncFailureKind.PROTOCOL, protocol)
                        firstFailure = firstFailure ?: protocol
                    }
                }
            }
            transientFailure?.let { return@accountIO Result.failure(it) }
        }

        firstFailure?.let { return@accountIO Result.failure(it) }
        Result.success(pushedCount)
        }
    }

    /** Local state applied together with an acknowledged mutation, in the same Room transaction. */
    private data class Settlement(val setState: List<SyncStateEntity> = emptyList(), val deleteState: List<String> = emptyList()) {
        companion object { val NONE = Settlement() }
    }

    internal enum class Acknowledgment { MATCH, DIFFERS, INVALID }

    /**
     * B1: one Room transaction removes exactly the acknowledged mutation, plus the older queued versions
     * of the same entity from this page and older held versions, and applies the acknowledged state.
     * Versions queued after the chosen one, and unrelated entities, are never removed.
     */
    private suspend fun settle(type: String, entityId: String, chosen: SyncOutboxEntity, pageVersions: List<SyncOutboxEntity>, settlement: Settlement): Int =
        database.withTransaction {
            lease?.let { authorizeFitness(it.userId) }
            val queue = outboxDao.getMutationsForEntity(type, entityId)
            val position = queue.indexOfFirst { it.id == chosen.id }
            if (position < 0) return@withTransaction 0 // already settled or replaced (e.g. KEEP_LOCAL): settle nothing
            val pageIds = pageVersions.mapTo(HashSet()) { it.id }
            val ids = queue.take(position + 1).filter { it.id in pageIds || it.attemptCount >= MAX_OUTBOX_ATTEMPTS }.map { it.id }
            outboxDao.deleteByIds(ids)
            settlement.setState.forEach { stateDao.setState(it) }
            settlement.deleteState.forEach { stateDao.deleteState(it) }
            lease?.let { authorizeFitness(it.userId) }
            ids.size
        }

    /** F-08 per-record bookkeeping. Sanitized and structured; never stores response bodies. */
    private suspend fun recordFailure(versions: List<SyncOutboxEntity>, kind: SyncFailureKind, error: Throwable?) {
        val now = System.currentTimeMillis()
        val text = SyncFailures.outboxError(kind, error)
        for (item in versions) {
            val attempts = when (kind) {
                SyncFailureKind.VALIDATION, SyncFailureKind.AUTHORIZATION -> MAX_OUTBOX_ATTEMPTS // this record only
                SyncFailureKind.UNKNOWN, SyncFailureKind.MALFORMED_REMOTE -> item.attemptCount + 1 // bounded
                else -> item.attemptCount // transient, conflict, protocol, compatibility: kept at no attempt cost
            }
            outboxDao.updateAttempt(item.id, attempts, now, text)
        }
    }

    /**
     * B1: proof of persistence for a live scalar or metadata write. Exactly one returned row must have
     * the sent ID and owner, must not be deleted, and must hold the same canonical material values.
     * Absent optional values count as null. Timestamps are not evidence.
     */
    internal fun verifyAcknowledgment(tableName: String, sent: JSONObject, returned: JSONArray): Acknowledgment {
        val id = sent.optString("id")
        if (id.isBlank()) return Acknowledgment.INVALID
        val rows = (0 until returned.length()).mapNotNull { returned.optJSONObject(it) }.filter { it.optString("id") == id }
        if (rows.size != 1) return Acknowledgment.INVALID
        val row = rows.single()
        val owner = sent.opt("user_id") as? String ?: return Acknowledgment.INVALID
        if (owner.isBlank() || row.opt("user_id") != owner || row.opt("id") != id || !row.has("deleted_at"))
            return Acknowledgment.INVALID
        if (!row.isNull("deleted_at")) return Acknowledgment.DIFFERS
        val fields = MATERIAL_FIELDS[tableName] ?: return Acknowledgment.INVALID
        if (!hasMaterialFields(tableName, sent) || !hasMaterialFields(tableName, row)) return Acknowledgment.INVALID
        for (field in fields) {
            if (canonical(sent.opt(field)) != canonical(row.opt(field))) return Acknowledgment.DIFFERS
        }
        return Acknowledgment.MATCH
    }

    private fun hasMaterialFields(tableName: String, row: JSONObject): Boolean {
        val fields = MATERIAL_FIELDS[tableName] ?: return false
        val optional = OPTIONAL_FIELDS[tableName].orEmpty()
        return fields.all { field ->
            val value = row.opt(field)
            when {
                value == null || value == JSONObject.NULL -> field in optional
                field in NUMERIC_FIELDS -> value is Number
                field == "is_custom" -> value is Boolean
                else -> value is String
            }
        }
    }

    private fun canonical(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is Number -> java.math.BigDecimal(value.toString()).stripTrailingZeros()
        else -> value
    }

    /**
     * Pushes one training root or graph and returns the state to settle with it.
     * - Delete: the terminal receipt RPC proves it.
     * - Metadata-only legacy root: verified like a scalar write.
     * - Complete graph: put_training_graph_v3 returns the committed revision, or the historical
     *   revision on a payload-identical replay. Nothing is guessed, cleared or assumed.
     */
    private suspend fun pushTrainingRecord(userId: String, type: String, tableName: String, record: JSONObject, accessToken: String, mutationId: String): Settlement {
        val id = record.getString("id")
        val revKey = "remote_revision:$type:$id"
        val observedKey = "remote_observed_revision:$type:$id"
        if (!record.isNull("deleted_at")) {
            request(userId, accessToken) { syncService.upsertRecords(tableName, listOf(record), accessToken) }.getOrThrow()
            return Settlement(deleteState = listOf(revKey, observedKey, appliedGraphKey(type, id)))
        }
        if (record.optInt("graph_version", 0) == 0) {
            val metadata = JSONObject(record.toString()); metadata.remove("exercises"); metadata.remove("sets")
            val returned = request(userId, accessToken) { syncService.upsertRecords(tableName, listOf(metadata), accessToken) }.getOrThrow()
            when (verifyAcknowledgment(tableName, metadata, returned)) {
                Acknowledgment.MATCH -> return Settlement.NONE
                Acknowledgment.DIFFERS -> throw SyncRemoteDiffersException()
                Acknowledgment.INVALID -> throw SyncProtocolException("acknowledgment")
            }
        }
        val known = stateDao.getState(revKey)?.value?.toIntOrNull()
        val pinned = database.withTransaction {
            lease?.requireActive()
            val queued = outboxDao.getMutation(mutationId) ?: throw SyncProtocolException("mutation replaced")
            queued.dispatchedGraphJson ?: run {
                known?.let { record.put("expected_revision", it) }
                TrainingGraph.validate(type, record, record.getString("user_id"))
                record.toString().also { check(outboxDao.pinGraphPayload(mutationId, it) == 1) }
            }
        }
        if (lease?.canAuthorizeRemote(accessToken) == false) throw UnauthorizedException()
        val commit = request(userId, accessToken) { syncService.commitTrainingGraph(type, JSONObject(pinned), accessToken, mutationId) }.getOrThrow()
        // A replay reports the historical revision of this mutation. It never moves the known revision backwards.
        val revision = if (commit.replayed) maxOf(known ?: 0, commit.revision) else commit.revision
        return Settlement(setState = listOf(SyncStateEntity(revKey, revision.toString(), System.currentTimeMillis())), deleteState = listOf(observedKey))
    }

    private suspend fun backoffRemaining(): SyncHttpException? {
        val until = stateDao.getState(KEY_BACKOFF_UNTIL_EPOCH_MS)?.value?.toLongOrNull() ?: return null
        val remainingMs = until - System.currentTimeMillis()
        if (remainingMs <= 0) { stateDao.deleteState(KEY_BACKOFF_UNTIL_EPOCH_MS); return null }
        return LocalSyncCooldown((remainingMs - 1) / 1000 + 1)
    }

    /** Records a bounded server-requested pause (Retry-After, or a default for 429). */
    private suspend fun noteBackoff(error: Throwable?) {
        val seconds = when (error) {
            is LocalSyncCooldown -> return
            is SyncHttpException -> error.retryAfterSeconds ?: if (error.status == 429) DEFAULT_RATE_LIMIT_SECONDS else return
            is com.sprint.health.data.auth.AuthError.RateLimited -> error.retryAfterSeconds ?: DEFAULT_RATE_LIMIT_SECONDS
            else -> return
        }
        val now = System.currentTimeMillis()
        stateDao.setState(SyncStateEntity(KEY_BACKOFF_UNTIL_EPOCH_MS, retryAfterDeadline(now, seconds).toString(), now))
    }

    private fun tableFor(type: String) = when (type) {
        SyncEntityType.STEP_GOAL -> "user_step_goals"
        SyncEntityType.HYDRATION_GOAL -> "user_hydration_goals"
        SyncEntityType.HYDRATION_ENTRY -> "user_hydration_entries"
        SyncEntityType.BODY_WEIGHT_ENTRY -> "user_body_weight_entries"
        SyncEntityType.WORKOUT_SESSION -> "user_workout_sessions"
        SyncEntityType.WORKOUT_ROUTINE -> "user_workout_routines"
        else -> null
    }

    /** Gives held items a fresh bounded retry budget. Returns 0 without changes while a sync is running. */
    suspend fun retryQuarantined(userId: String): Int = accountIO {
        authorize(userId)
        if (!syncMutex.tryLock()) return@accountIO 0
        try {
            database.withTransaction {
                val quarantined = outboxDao.getPendingMutations(Int.MAX_VALUE).filter { it.attemptCount >= MAX_OUTBOX_ATTEMPTS }
                val now = System.currentTimeMillis()
                quarantined.forEach { outboxDao.updateAttempt(it.id, 0, now, null) }
                quarantined.size
            }
        } finally { syncMutex.unlock() }
    }

    suspend fun pullRemoteChanges(userId: String, accessToken: String, recordCompletion: Boolean = true): Result<Int> = accountIO {
        authorize(userId)
        lease?.requireToken(accessToken)
        if (lease?.canAuthorizeRemote(accessToken) == false)
            return@accountIO Result.failure(IllegalStateException("Remote authentication requires refresh"))
        if (!isSyncAllowed()) return@accountIO Result.failure(IllegalStateException("Cloud Sync consent required"))
        if (!syncService.isConfigured) {
            return@accountIO Result.failure(IllegalStateException("Supabase sync service is not configured"))
        }
        // Entry guards above throw for ownership/lease violations. Below, operational failures
        // (network, storage, malformed server data) become a failed Result; cancellation propagates.
        SyncFailures.contain {

        backoffRemaining()?.let { return@accountIO Result.failure(it) }
        // Replay by stable ID, never by phone clock or a timestamp-only cursor.
        // Fetch all families before opening the atomic local application transaction.
        val families = listOf(
            SyncEntityType.STEP_GOAL to "user_step_goals",
            SyncEntityType.HYDRATION_GOAL to "user_hydration_goals",
            SyncEntityType.HYDRATION_ENTRY to "user_hydration_entries",
            SyncEntityType.BODY_WEIGHT_ENTRY to "user_body_weight_entries",
            SyncEntityType.WORKOUT_SESSION to "user_workout_sessions",
            SyncEntityType.WORKOUT_ROUTINE to "user_workout_routines"
        )
        val allFamilies = listOf("deletion_receipt" to "sync_deleted_ids") + families
        val batches = mutableListOf<Pair<String, org.json.JSONArray>>()
        val skippedAppliedGraphs = mutableSetOf<Pair<String, String>>()
        var newTrainingReceipt = false
        for ((type, table) in allFamilies) {
            if (lease?.canAuthorizeRemote(accessToken) == false)
                return@accountIO Result.failure(UnauthorizedException())
            val response = request(userId, accessToken) { syncService.pullRecords(table, userId, null, accessToken) }
            if (response.isFailure) return@accountIO Result.failure(checkNotNull(response.exceptionOrNull()))
            val headers = response.getOrThrow()
            // Display/apply complete snapshots without mutating transport headers.
            val rows = if (TrainingGraph.isTraining(type)) JSONArray().apply {
                for (index in 0 until headers.length()) put(headers.getJSONObject(index))
            } else headers
            if (type == "deletion_receipt") {
                newTrainingReceipt = (0 until rows.length()).any { index ->
                    val receipt = rows.getJSONObject(index)
                    val table = receipt.getString("entity_table")
                    table in TRAINING_CHILD_TABLES &&
                        stateDao.getState("training_deleted:$table:${receipt.getString("entity_id")}") == null
                }
            }
            if (TrainingGraph.isTraining(type)) for(i in 0 until rows.length()) {
                val row=rows.getJSONObject(i)
                if (row.getString("user_id") != userId) throw MalformedServerRecordException("remote owner")
                if (row.optInt("graph_version",0) > 0 && row.isNull("deleted_at")) {
                    val id = row.getString("id")
                    val incomingRevision = graphRevision(row)
                    val locallyDeleted = stateDao.getState("remote_deleted:$type:$id") != null
                    if (locallyDeleted) continue
                    if (!newTrainingReceipt && hasAppliedGraph(type, id, userId, incomingRevision)) {
                        skippedAppliedGraphs += type to id
                        continue
                    }
                    if (lease?.canAuthorizeRemote(accessToken) == false)
                        return@accountIO Result.failure(UnauthorizedException())
                    val graph = request(userId, accessToken) { syncService.pullTrainingGraph(type, id, accessToken) }
                    authorize(userId)
                    if (graph.isFailure) return@accountIO Result.failure(checkNotNull(graph.exceptionOrNull()))
                    // Deleted physically between discovery and snapshot: retry the next replay.
                    val snapshot=graph.getOrNull() ?: return@accountIO Result.failure(IllegalStateException("Training graph disappeared; retry sync"))
                    if (snapshot.getString("id") != id) throw MalformedServerRecordException("training graph identity")
                    val snapshotRevision = graphRevision(snapshot)
                    if (incomingRevision != null && (snapshotRevision == null || snapshotRevision < incomingRevision))
                        throw SyncProtocolException("graph snapshot predates discovered revision")
                    TrainingGraph.validate(type, snapshot, userId)
                    rows.put(i, snapshot)
                }
            }
            batches += type to rows
        }
        var pulledCount = 0
        database.withTransaction {
            authorizeFitness(userId)
            // Descendant receipts invalidate the obsolete whole-graph mutation before
            // replay, including direct old-client child deletion and lost responses.
            for ((kind, receipts) in batches) if(kind == "deletion_receipt") for(i in 0 until receipts.length()) {
                val receipt=receipts.getJSONObject(i)
                if (receipt.getString("user_id") != userId) throw MalformedServerRecordException("deletion receipt owner")
                applyTrainingReceipt(receipt)
            }
            val pending = outboxDao.getPendingMutations(Int.MAX_VALUE).map { it.entityType to it.entityId }.toSet()
            for ((incomingType, rows) in batches) for (i in 0 until rows.length()) {
                authorize(userId)
                val row = rows.getJSONObject(i)
                if (row.getString("user_id") != userId) throw MalformedServerRecordException("remote owner")
                val receipt = incomingType == "deletion_receipt"
                val type = if (receipt) families.firstOrNull { it.second == row.getString("entity_table") }?.first ?: continue else incomingType
                val id = row.getString(if (receipt) "entity_id" else "id")
                val deleted = receipt || (row.has("deleted_at") && !row.isNull("deleted_at"))
                if (type == SyncEntityType.WORKOUT_SESSION && !deleted && row.getString("status") != "COMPLETED") continue
                val deletionKey = "remote_deleted:$type:$id"
                if (!deleted && stateDao.getState(deletionKey) != null) continue
                val version = row.optString("updated_at").takeIf { it.isNotBlank() }
                val key = "remote_version:$type:$id"
                val prior = stateDao.getState(key)?.value
                // A server version must parse; a stored prior that cannot is treated as absent, never as "now".
                val priorInstant = ServerTimestamps.parseOrNull(prior)
                // Training graphs are ordered by the server's committed revision, not by (client) clocks:
                // a higher revision always applies even if its updated_at is older (F-17 for graphs).
                val incomingRevision = if (!deleted && TrainingGraph.isTraining(type)) graphRevision(row) else null
                val knownRevision = stateDao.getState("remote_revision:$type:$id")?.value?.toIntOrNull()
                val stale = if (incomingRevision != null && knownRevision != null) incomingRevision < knownRevision
                    else version != null && priorInstant != null && ServerTimestamps.parse(version, "updated_at") < priorInstant
                if (!deleted && stale) continue
                if (!deleted && (type to id) in pending) {
                    // Do not overwrite the pending local edit, but remember the server's current revision so an
                    // explicit KEEP_LOCAL resolution can rebase onto it instead of conflicting forever.
                    if (incomingRevision != null) stateDao.setState(SyncStateEntity("remote_observed_revision:$type:$id", incomingRevision.toString(), System.currentTimeMillis()))
                    continue
                }
                if (!deleted && TrainingGraph.isTraining(type) && row.optInt("graph_version",0)>0) {
                    if ((type to id) in skippedAppliedGraphs) {
                        if (hasAppliedGraph(type, id, userId, graphRevision(row))) continue
                        // Storage or a receipt changed after discovery. Replay with a fresh snapshot.
                        throw java.io.IOException("Applied graph changed during discovery")
                    }
                    TrainingGraph.validate(type,row,userId)
                    val protected=JSONObject(row.toString())
                    val exerciseTable=if(type==SyncEntityType.WORKOUT_SESSION) "user_workout_exercises" else "user_routine_exercises"
                    val setTable=if(type==SyncEntityType.WORKOUT_SESSION) "user_workout_sets" else "user_routine_sets"
                    val exs=protected.getJSONArray("exercises"); val sets=protected.getJSONArray("sets")
                    val retained=org.json.JSONArray(); val parents=mutableSetOf<String>()
                    for(j in 0 until exs.length()) {
                        val ex=exs.getJSONObject(j)
                        if(stateDao.getState("training_deleted:$exerciseTable:${ex.getString("id")}")==null) { retained.put(ex); parents+=ex.getString("id") }
                    }
                    val retainedSets=org.json.JSONArray()
                    for(j in 0 until sets.length()) {
                        val set=sets.getJSONObject(j)
                        if(stateDao.getState("training_deleted:$setTable:${set.getString("id")}")==null && set.getString(if(type==SyncEntityType.WORKOUT_SESSION) "exercise_id" else "routine_exercise_id") in parents) retainedSets.put(set)
                    }
                    protected.put("exercises",retained).put("sets",retainedSets)
                    // A terminally emptied historical graph is retained as honest metadata.
                    if(type==SyncEntityType.WORKOUT_SESSION && retainedSets.length()==0) {
                        val current=database.workoutSessionDao().getSessionById(id)
                        if(current==null) database.workoutSessionDao().insertSession(SyncMappers.jsonToWorkoutSession(row))
                        stateDao.deleteState(appliedGraphKey(type, id))
                        stateDao.setState(SyncStateEntity("training_metadata:$type:$id", "true", System.currentTimeMillis()))
                    } else {
                        TrainingGraph.apply(database,type,protected,userId)
                        stateDao.deleteState("training_metadata:$type:$id")
                        val revision = graphRevision(row)
                        val fingerprint = localGraphFingerprint(type, id, userId)
                        if (revision != null && fingerprint != null) {
                            stateDao.setState(SyncStateEntity(appliedGraphKey(type, id), "$revision:$fingerprint", System.currentTimeMillis()))
                        } else {
                            stateDao.deleteState(appliedGraphKey(type, id))
                        }
                        stateDao.setState(SyncStateEntity("training_graph:$type:$id", "complete", System.currentTimeMillis()))
                    }
                } else when (type) {
                    SyncEntityType.STEP_GOAL -> if (deleted) database.stepGoalDao().deleteById(id) else database.stepGoalDao().insertGoal(SyncMappers.jsonToStepGoal(row))
                    SyncEntityType.HYDRATION_GOAL -> if (deleted) database.hydrationGoalDao().deleteById(id) else database.hydrationGoalDao().insertGoal(SyncMappers.jsonToHydrationGoal(row))
                    SyncEntityType.HYDRATION_ENTRY -> if (deleted) database.hydrationEntryDao().deleteEntryById(id) else database.hydrationEntryDao().insertEntry(SyncMappers.jsonToHydrationEntry(row))
                    SyncEntityType.BODY_WEIGHT_ENTRY -> if (deleted) database.bodyWeightEntryDao().deleteEntryById(id) else database.bodyWeightEntryDao().insertEntry(SyncMappers.jsonToBodyWeightEntry(row))
                    SyncEntityType.WORKOUT_SESSION -> if (deleted) database.workoutSessionDao().deleteSessionById(id) else {
                        // Keep in-progress local workouts and existing child rows intact.
                        val existing = database.workoutSessionDao().getSessionById(id)
                        if (existing == null) database.workoutSessionDao().insertSession(SyncMappers.jsonToWorkoutSession(row))
                        else if (existing.status == "COMPLETED") database.workoutSessionDao().updateSession(SyncMappers.jsonToWorkoutSession(row))
                    }
                    SyncEntityType.WORKOUT_ROUTINE -> if (deleted) database.workoutRoutineDao().deleteRoutineById(id) else {
                        val entity = SyncMappers.jsonToWorkoutRoutine(row)
                        if (database.workoutRoutineDao().getRoutineById(id) == null) database.workoutRoutineDao().insertRoutine(entity)
                        else database.workoutRoutineDao().updateRoutine(entity)
                    }
                }
                if (!deleted && TrainingGraph.isTraining(type) && row.optInt("graph_version",0)==0) {
                    stateDao.deleteState(appliedGraphKey(type, id))
                    stateDao.setState(SyncStateEntity("training_metadata:$type:$id","true",System.currentTimeMillis()))
                    // An older local backfill may have lost to newer remote metadata.
                    // Rebase on that metadata next cycle without discarding local detail.
                    if(stateDao.getState("training_graph:$type:$id")==null && (type to id) !in pending)
                        stateDao.deleteState("training_backfill_v1:$type:$id")
                }
                if (deleted) {
                    outboxDao.deleteByEntity(type,id)
                    stateDao.setState(SyncStateEntity(deletionKey,"true",System.currentTimeMillis()))
                    stateDao.deleteState("remote_revision:$type:$id")
                    stateDao.deleteState("remote_observed_revision:$type:$id")
                    if (TrainingGraph.isTraining(type)) stateDao.deleteState(appliedGraphKey(type, id))
                } else if (incomingRevision != null) {
                    stateDao.setState(SyncStateEntity("remote_revision:$type:$id", incomingRevision.toString(), System.currentTimeMillis()))
                }
                if (version != null) stateDao.setState(SyncStateEntity(key,version,System.currentTimeMillis()))
                pulledCount++
            }
            authorizeFitness(userId)
            // Diagnostic only. A full sync records its own clean completion after checking the queue.
            if (recordCompletion) setLastSyncTimestampEpochMsDirect()
        }
        Result.success(pulledCount)
        }
    }

    private suspend fun setLastSyncTimestampEpochMsDirect() {
        val now = System.currentTimeMillis()
        stateDao.setState(SyncStateEntity(KEY_LAST_SYNC_EPOCH_MS, now.toString(), now))
    }

    private fun appliedGraphKey(type: String, id: String) = "applied_training_graph:$type:$id"

    private fun graphRevision(row: JSONObject): Int? {
        val revision = row.opt("revision")
        if (revision == null || revision === JSONObject.NULL) return null
        return (revision as? Number)?.toString()?.toIntOrNull()?.takeIf { it > 0 }
            ?: throw MalformedServerRecordException("graph revision")
    }

    private suspend fun hasAppliedGraph(type: String, id: String, owner: String, revision: Int?): Boolean {
        if (revision == null) return false
        val stored = stateDao.getState(appliedGraphKey(type, id))?.value ?: return false
        if (!stored.startsWith("$revision:")) return false
        val fingerprint = localGraphFingerprint(type, id, owner) ?: return false
        return stored == "$revision:$fingerprint"
    }

    private suspend fun localGraphFingerprint(type: String, id: String, owner: String): String? {
        val graph = when (type) {
            SyncEntityType.WORKOUT_SESSION -> database.workoutSessionDao().getSessionWithExercises(id)
                ?.takeIf { it.session.status == "COMPLETED" }?.let { TrainingGraph.workout(it, owner) }
            SyncEntityType.WORKOUT_ROUTINE -> database.workoutRoutineDao().getRoutineWithExercises(id)
                ?.takeIf { it.routine.isCustom }?.let { TrainingGraph.routine(it, owner) }
            else -> null
        } ?: return null
        if (graph.getInt("graph_version") != TrainingGraph.VERSION) return null
        return java.security.MessageDigest.getInstance("SHA-256")
            .digest(graph.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    private suspend fun applyTrainingReceipt(row: JSONObject) {
        val id=row.getString("entity_id")
        var root: String?=null
        var type=SyncEntityType.WORKOUT_SESSION
        when(row.getString("entity_table")) {
            "user_workout_exercises" -> {
                root=database.workoutExerciseDao().getExerciseById(id)?.sessionId
                database.workoutExerciseDao().deleteExerciseById(id)
            }
            "user_workout_sets" -> {
                root=database.workoutSetDao().getSetById(id)?.let { database.workoutExerciseDao().getExerciseById(it.exerciseId)?.sessionId }
                database.workoutSetDao().deleteSetById(id)
            }
            "user_routine_exercises" -> {
                type=SyncEntityType.WORKOUT_ROUTINE
                root=database.workoutRoutineDao().getRoutineExerciseById(id)?.routineId
                database.workoutRoutineDao().deleteRoutineExerciseById(id)
            }
            "user_routine_sets" -> {
                type=SyncEntityType.WORKOUT_ROUTINE
                root=database.workoutRoutineDao().getRoutineSetById(id)?.let { database.workoutRoutineDao().getRoutineExerciseById(it.routineExerciseId)?.routineId }
                database.workoutRoutineDao().deleteRoutineSetById(id)
            }
        }
        if (row.getString("entity_table") !in TRAINING_CHILD_TABLES) return
        root?.let {
            outboxDao.deleteByEntity(type, it)
            stateDao.deleteState(appliedGraphKey(type, it))
        }
        // Persistent child barriers additionally protect delayed complete snapshots.
        stateDao.setState(SyncStateEntity("training_deleted:${row.getString("entity_table")}:$id","true",System.currentTimeMillis()))
    }

    /** Upgrade old metadata-only outbox payloads without changing mutation identity. */
    private suspend fun upgradeTrainingOutbox(userId: String) = database.withTransaction {
        for (item in outboxDao.getPendingMutations(Int.MAX_VALUE)) {
            if (!TrainingGraph.isTraining(item.entityType) || item.mutationType == SyncMutationType.DELETE) continue
            if (item.dispatchedGraphJson != null || item.mutationType != SyncMutationType.UPSERT) continue
            val old = try {
                TrainingGraph.owned(JSONObject(item.payloadJson), userId)
            } catch (_: org.json.JSONException) {
                continue // The send path isolates the malformed entry.
            } catch (_: IllegalArgumentException) {
                continue
            }
            if (old.opt("id") != item.entityId || !old.isNull("deleted_at") || old.optInt("graph_version", 0) > 0) continue
            val payload=if(item.entityType == SyncEntityType.WORKOUT_SESSION) {
                val graph=database.workoutSessionDao().getSessionWithExercises(item.entityId) ?: continue
                if(graph.session.status != "COMPLETED" || graph.exercises.flatMap { it.sets }.isEmpty()) continue
                TrainingGraph.workout(graph,userId)
            } else {
                val graph=database.workoutRoutineDao().getRoutineWithExercises(item.entityId) ?: continue
                if(!graph.routine.isCustom) continue
                TrainingGraph.routine(graph,userId)
            }
            outboxDao.upgradePayload(item.id, payload.toString())
        }
    }

    /** Durable one-time per-account backfill; queue and marker commit together. */
    suspend fun backfillTrainingGraphs(userId: String) = accountIO {
        authorize(userId)
        database.withTransaction {
            for(type in listOf(SyncEntityType.WORKOUT_SESSION,SyncEntityType.WORKOUT_ROUTINE)) {
                val ids=if(type == SyncEntityType.WORKOUT_SESSION) database.workoutSessionDao().getCompletedSessionsWithExercises()
                    .filter { it.exercises.flatMap { ex -> ex.sets }.any { set -> set.isCompleted } }.map { it.session.id }
                else database.workoutRoutineDao().getCustomRoutines().map { it.id }
                for(id in ids) {
                    if(type==SyncEntityType.WORKOUT_ROUTINE && stateDao.getState("training_metadata:$type:$id")!=null && database.workoutRoutineDao().getRoutineExercises(id).isEmpty()) continue
                    val key="training_backfill_v1:$type:$id"
                    if(stateDao.getState(key)!=null || stateDao.getState("training_graph:$type:$id")!=null || stateDao.getState("remote_deleted:$type:$id")!=null) continue
                    val pending=outboxDao.getPendingMutations(Int.MAX_VALUE).filter { it.entityType==type && it.entityId==id }
                    if(pending.none { it.mutationType==SyncMutationType.DELETE } && pending.none { JSONObject(it.payloadJson).optInt("graph_version",0)==1 })
                        TrainingGraph.enqueue(database,type,id,userId)
                    stateDao.setState(SyncStateEntity(key,"queued",System.currentTimeMillis()))
                }
            }
            authorize(userId)
        }
    }

    suspend fun syncAll(userId: String, accessToken: String): SyncResult =
        syncAll(userId, automatic = false) { accessToken }

    internal suspend fun syncAutomatically(userId: String, currentAccessToken: () -> String?): SyncResult =
        syncAll(userId, automatic = true, currentAccessToken = currentAccessToken)

    private suspend fun syncAll(userId: String, automatic: Boolean, currentAccessToken: () -> String?): SyncResult = syncMutex.withLock { accountIO {
        var currentToken = currentAccessToken() ?: return@accountIO SyncResult.Failure("Account unavailable")
        authorize(userId)
        lease?.requireToken(currentToken)
        if (!isAccountAvailable()) return@accountIO SyncResult.Failure("Account unavailable")
        if (!isSyncAllowed()) return@accountIO SyncResult.Failure("Cloud Sync consent required")
        backoffRemaining()?.let { return@accountIO SyncFailures.toResult(it) }
        if (automatic && !hasAutomaticWork()) return@accountIO SyncResult.Success(0, 0, pendingCount = outboxDao.countPendingDirect())
        if (automatic) {
            val now = System.currentTimeMillis()
            stateDao.setState(SyncStateEntity(KEY_AUTOMATIC_PULL_NEEDED, "true", now))
        }
        // Local backfill is transactional; a failure changes nothing and is reported, not thrown.
        val backfill = SyncFailures.contain { backfillTrainingGraphs(userId); Result.success(Unit) }
        if (backfill.isFailure) {
            val failure = SyncFailures.toResult(backfill.exceptionOrNull())
            if (!failure.isRetryable) stateDao.deleteState(KEY_AUTOMATIC_PULL_NEEDED)
            return@accountIO failure
        }

        var pushed = 0
        var pushFailure: Throwable? = null
        val started = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime())
        for (page in 0 until if (automatic) MAX_PUSH_PAGES else 1) {
            val result = executeWithAuthRetry(userId, currentToken, onTokenRefreshed = { currentToken = it }) { token ->
                pushPendingMutations(userId, token, automatic)
            }
            pushed += result.getOrDefault(0)
            val error = result.exceptionOrNull()
            if (error != null) {
                pushFailure = pushFailure ?: error
                noteBackoff(error)
                val kind = SyncFailures.classify(error)
                if (kind.transient || lease?.canAuthorizeRemote(currentToken) == false) {
                    val failure = SyncFailures.toResult(error)
                    if (!failure.isRetryable) stateDao.deleteState(KEY_AUTOMATIC_PULL_NEEDED)
                    return@accountIO failure
                }
            }
            if (!automatic || !isSyncAllowed() || !isAccountAvailable() || !hasAutomaticMutations() ||
                java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) - started >= PUSH_TIME_BUDGET_MS) break
        }

        val pullRes = executeWithAuthRetry(userId, currentToken, onTokenRefreshed = { currentToken = it }) { token ->
            pullRemoteChanges(userId, token, recordCompletion = false)
        }

        if (pullRes.isFailure) {
            val error = pullRes.exceptionOrNull()
            noteBackoff(error)
            val failure = SyncFailures.toResult(error)
            if (!failure.isRetryable) stateDao.deleteState(KEY_AUTOMATIC_PULL_NEEDED)
            return@accountIO failure
        }
        stateDao.deleteState(KEY_AUTOMATIC_PULL_NEEDED)

        if (pushFailure != null) return@accountIO SyncFailures.toResult(pushFailure)

        val (quarantined, pending) = database.withTransaction {
            authorizeFitness(userId)
            val outstanding = outboxDao.countPendingDirect()
            if (outstanding == 0) setLastSyncTimestampEpochMsDirect()
            outboxDao.countQuarantinedDirect(MAX_OUTBOX_ATTEMPTS) to outstanding
        }
        SyncResult.Success(
            pushedCount = pushed,
            pulledCount = pullRes.getOrDefault(0),
            quarantinedCount = quarantined,
            pendingCount = pending
        )
    }
    }

    companion object {
        private val TRAINING_CHILD_TABLES = setOf("user_workout_exercises", "user_workout_sets", "user_routine_exercises", "user_routine_sets")
        private const val KEY_AUTOMATIC_PULL_NEEDED = "background_pull_needed"
        const val KEY_LAST_SYNC_EPOCH_MS = "last_sync_timestamp_epoch_ms"
        const val MAX_OUTBOX_ATTEMPTS = 5
        const val OUTBOX_PAGE_SIZE = 100
        const val MAX_PUSH_PAGES = 10
        const val PUSH_TIME_BUDGET_MS = 30_000L
        const val KEY_BACKOFF_UNTIL_EPOCH_MS = "sync_backoff_until_epoch_ms"
        const val DEFAULT_RATE_LIMIT_SECONDS = 30L
        /** Canonical persisted values per table, compared to prove a live write (B1). */
        internal val MATERIAL_FIELDS = mapOf(
            "user_step_goals" to listOf("target_steps", "effective_date", "time_zone_id"),
            "user_hydration_goals" to listOf("target_ml", "effective_date", "time_zone_id"),
            "user_hydration_entries" to listOf("volume_ml", "local_date", "timestamp_epoch_ms", "time_zone_id"),
            "user_body_weight_entries" to listOf("weight_grams", "local_date", "timestamp_epoch_ms", "note", "time_zone_id"),
            "user_workout_sessions" to listOf("title", "status", "start_time_epoch_ms", "end_time_epoch_ms", "elapsed_seconds", "local_date", "time_zone_id", "notes", "routine_id"),
            "user_workout_routines" to listOf("name", "description", "target_muscles", "equipment", "difficulty", "estimated_minutes", "is_custom")
        )
        private val NUMERIC_FIELDS = setOf("target_steps", "target_ml", "volume_ml", "timestamp_epoch_ms",
            "weight_grams", "start_time_epoch_ms", "end_time_epoch_ms", "elapsed_seconds", "estimated_minutes")
        internal val OPTIONAL_FIELDS = mapOf(
            "user_body_weight_entries" to setOf("note"),
            "user_workout_sessions" to setOf("end_time_epoch_ms", "notes", "routine_id")
        )
    }
}
