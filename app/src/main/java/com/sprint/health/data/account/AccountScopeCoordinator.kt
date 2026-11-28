package com.sprint.health.data.account

import android.content.Context
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.repository.*
import com.sprint.health.data.sync.*
import com.sprint.health.data.workout.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.Clock
import com.sprint.health.data.health.ownership.*

sealed interface AccountLifecycle {
    data object Unresolved : AccountLifecycle
    data object SignedOut : AccountLifecycle
    data class Initializing(val userId: String, val generation: Long) : AccountLifecycle
    data class Ready(val account: AccountScope) : AccountLifecycle
    data object Transitioning : AccountLifecycle
    data class Failed(val userId: String) : AccountLifecycle
}

/** A revocable capability. Keep this capability, never look up a replacement after suspension. */
class AccountLease(val userId: String, val generation: Long) {
    private val job = SupervisorJob()
    /**
     * Last-resort diagnostic only. Operations must contain their own expected failures;
     * this prevents a missed one from terminating the process. Logs the type only.
     */
    private val unhandled = CoroutineExceptionHandler { _, error ->
        if (error is Error) {
            // Fatal JVM errors are never swallowed.
            Thread.currentThread().let { it.uncaughtExceptionHandler?.uncaughtException(it, error) ?: throw error }
            return@CoroutineExceptionHandler
        }
        runCatching { android.util.Log.e("SprintAccount", "Unhandled account operation failure: ${error.javaClass.simpleName}") }
    }
    val scope = CoroutineScope(job + Dispatchers.Main.immediate + unhandled)
    @Volatile private var valid = true
    private data class RemoteCredential(val token: String, val expiresAt: Long, val available: Boolean)
    @Volatile private var credential: RemoteCredential? = null
    fun bindSession(owner: String, token: String, expectedGeneration: Long? = null,
                    expiresAt: Long = Long.MAX_VALUE, remoteAvailable: Boolean = true) {
        requireActive(owner)
        if (expectedGeneration != null) {
            check(generation == expectedGeneration) { "Account lease generation mismatch: expected $expectedGeneration, was $generation" }
        }
        credential = RemoteCredential(token, expiresAt, remoteAvailable)
    }
    fun updateAccessToken(owner: String, token: String, expectedGeneration: Long? = null) {
        bindSession(owner, token, expectedGeneration)
    }
    fun updateAccessToken(token: String, expectedGeneration: Long? = null) {
        bindSession(userId, token, expectedGeneration)
    }
    fun requireToken(token: String) { requireActive(); check(credential?.token == token) { "Authentication does not match account scope" } }
    fun canAuthorizeRemote(token: String): Boolean {
        requireActive()
        val current = credential ?: return false
        return current.token == token && current.available && current.expiresAt > System.currentTimeMillis() / 1000
    }
    fun requireRemoteToken(token: String) {
        requireToken(token)
        check(canAuthorizeRemote(token)) { "Remote authentication requires refresh" }
    }
    fun requireActive(expectedUserId: String = userId) {
        if (!valid) throw CancellationException("Account scope invalidated")
        check(expectedUserId == userId) { "Account owner mismatch" }
    }
    suspend fun <T> run(block: suspend () -> T): T {
        requireActive()
        val operation = scope.async(Dispatchers.Default) { requireActive(); block().also { requireActive() } }
        return try { operation.await().also { requireActive() } } finally { operation.cancel() }
    }
    fun <T> guardFlow(source: Flow<T>): Flow<T> = channelFlow {
        this@AccountLease.run { source.collect { requireActive(); send(it) } }
    }.buffer(0).onEach { requireActive() }
    suspend fun awaitIdle() { job.join() }
    val closed = CompletableDeferred<Unit>()
    fun invalidate() { valid = false; job.cancel() }
}

class AccountScope(
    val lease: AccountLease,
    val database: SprintDatabase,
    val workout: WorkoutRepository,
    val routine: RoutineRepository,
    val stepGoal: StepGoalRepository,
    val hydration: HydrationRepository,
    val bodyWeight: BodyWeightRepository,
    val profile: AccountProfileRepository,
    val sync: SyncRepository,
    val healthAccess: HealthOwnerAccess
) {
    val userId get() = lease.userId
    val generation get() = lease.generation
}

open class AccountScopeCoordinator(
    private val context: Context? = null,
    private val syncService: SupabaseSyncService = RealSupabaseSyncService(),
    private val clock: Clock = Clock.systemDefaultZone(),
    private val providedHealthOwnership: HealthOwnershipRegistry? = null
) {
    internal val deletionJournal = context?.let { com.sprint.health.data.privacy.DeletionJournal(it) }

    internal suspend fun retryRemoteDeletion(token: String): Result<Unit> =
        syncService.deleteUserAccount(token)

    internal fun pruneExports() {
        context?.let { runCatching { com.sprint.health.data.privacy.ExportArtifacts.prune(it) } }
    }

    @Synchronized
    internal fun scheduleSyncRecovery(userId: String) {
        if (currentScope()?.userId != userId || deletionJournal?.stage(userId) != null) return
        context?.let { runCatching { SyncWork.ensureRecovery(it, userId) } }
    }

    @Synchronized
    internal fun scheduleProfileSync(userId: String) {
        if (currentScope()?.userId != userId || deletionJournal?.stage(userId) != null) return
        context?.let { runCatching { SyncWork.schedule(it, userId) } }
    }

    @Synchronized
    internal fun scheduleFitnessSync(userId: String) {
        val scope = currentScope() ?: return
        if (scope.userId != userId || deletionJournal?.stage(userId) != null) return
        if (runCatching { scope.profile.isSyncEnabled() }.getOrDefault(false)) {
            scheduleProfileSync(userId)
        }
    }

    val healthOwnership by lazy { providedHealthOwnership ?: DeviceHealthOwnership.get(checkNotNull(context)) }
    private val _lifecycle = MutableStateFlow<AccountLifecycle>(AccountLifecycle.Unresolved)
    val lifecycle = _lifecycle.asStateFlow()
    // Compatibility observation only; lifecycle is the publication authority.
    protected val _activeUserId = MutableStateFlow<String?>(null)
    val activeUserId = _activeUserId.asStateFlow()
    var tokenRefresher: (suspend (AccountLease) -> Result<String>)? = null
    private var generation = 0L
    private var initializingLease: AccountLease? = null
    fun currentScope(): AccountScope? = (_lifecycle.value as? AccountLifecycle.Ready)?.account
    fun requireScope(userId: String): AccountScope = checkNotNull(currentScope()).also { it.lease.requireActive(userId) }
    fun activeDatabase(): SprintDatabase? = currentScope()?.database
    open val activeWorkoutRepository get() = currentScope()?.workout
    open val activeRoutineRepository get() = currentScope()?.routine
    open val activeStepGoalRepository get() = currentScope()?.stepGoal
    open val activeHydrationRepository get() = currentScope()?.hydration
    open val activeBodyWeightRepository get() = currentScope()?.bodyWeight
    open val activeProfileRepository: AccountProfileRepository? get() = currentScope()?.profile
    open val activeSyncRepository get() = currentScope()?.sync

    protected open fun openDatabase(context: Context, userId: String): SprintDatabase = SprintDatabase.openOwnedAccount(context, userId)

    open fun switchToAccount(userId: String, authorization: () -> Boolean = { true }) {
        require(userId.isNotBlank())
        val lease = synchronized(this) {
            check(authorization()) { "Authentication changed before account initialization" }
            if (currentScope()?.userId == userId) return
            invalidate()
            AccountLease(userId, ++generation).also {
                initializingLease = it
                _lifecycle.value = AccountLifecycle.Initializing(userId, generation)
            }
        }
        var opened: SprintDatabase? = null
        try {
            val ctx = checkNotNull(context)
            val db = openDatabase(ctx, userId)
            opened = db
            // Force the lazy Room open/migrations before publishing any dependency.
            db.openHelper.writableDatabase
            val accountProfile=GuardedAccountProfileRepository(SharedPreferencesAccountProfileRepository(ctx, userId), lease)
            // F-10: record + outbox commit atomically, and only while this lease is still active.
            val transactions = com.sprint.health.data.local.RoomTransactionRunner(db) { lease.requireActive() }
            val onFitnessMutated = { scheduleFitnessSync(userId) }
            val account = AccountScope(lease, db,
                GuardedWorkoutRepository(RoomWorkoutRepository(db), lease, onFitnessMutated), GuardedRoutineRepository(RoomRoutineRepository(db), lease, onFitnessMutated),
                GuardedStepGoalRepository(RoomStepGoalRepository(db.stepGoalDao(), syncOutboxDao = db.syncOutboxDao(), clock = clock, transactions = transactions), lease, onFitnessMutated),
                GuardedHydrationRepository(RoomHydrationRepository(db.hydrationEntryDao(), db.hydrationGoalDao(), syncOutboxDao = db.syncOutboxDao(), clock = clock, transactions = transactions), lease, onFitnessMutated),
                GuardedBodyWeightRepository(RoomBodyWeightRepository(db.bodyWeightEntryDao(), syncOutboxDao = db.syncOutboxDao(), clock = clock, transactions = transactions), lease, onFitnessMutated),
                accountProfile,
                SyncRepository(
                    db, syncService, lease,
                    isSyncAllowed = { accountProfile.isSyncEnabled() },
                    isAccountAvailable = { deletionJournal?.stage(userId) == null },
                    tokenRefresher = { tokenRefresher?.invoke(lease) ?: Result.failure(IllegalStateException("No token refresher configured")) }
                ),
                HealthOwnerAccess(healthOwnership, DeviceHealthOwnership.owner(userId)) { lease.requireActive() })
            synchronized(this) {
                lease.requireActive()
                check(authorization()) { "Authentication changed during account initialization" }
                check(initializingLease === lease)
                initializingLease = null
                _lifecycle.value = AccountLifecycle.Ready(account)
                _activeUserId.value = userId
            }
        } catch (error: Exception) {
            lease.invalidate()
            opened?.close()
            lease.closed.complete(Unit)
            synchronized(this) {
                if (initializingLease === lease) {
                    initializingLease = null
                    _lifecycle.value = AccountLifecycle.Failed(userId)
                }
            }
            throw error
        }
    }

    private fun invalidate() {
        initializingLease?.invalidate()
        initializingLease = null
        val old = currentScope()
        old?.healthAccess?.invalidate()
        old?.lease?.invalidate()
        _lifecycle.value = AccountLifecycle.Transitioning
        _activeUserId.value = null
        context?.let {
            com.sprint.health.data.health.LocalHistoryWork.cancel(it)
            old?.let { old ->
                com.sprint.health.data.health.LocalHistoryWork.cancel(it, old.userId)
                runCatching { SyncWork.cancel(it, old.userId) }
            }
        }
        context?.let { ctx ->
            val guest=DeviceHealthOwnership.owner(null)
            runCatching { healthOwnership.suspendOwner(guest) }
            if(healthOwnership.binding(DeviceHealthProvider.PhoneRecording).let { it.owner==guest && it.phase==RecordingPhase.Closing }) {
                CoroutineScope(Dispatchers.IO).launch {
                    RecordingTransitionCleanup.finish(healthOwnership,guest,SprintDatabase.getInstance(ctx),
                        com.sprint.health.data.health.PlayServicesRecordingGateway(ctx))
                    com.sprint.health.data.health.RecordingPreferences(ctx).deactivate()
                }
            }
        }
        old?.let { runCatching { healthOwnership.suspendOwner(DeviceHealthOwnership.owner(it.userId)) } }
        if (old != null) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    old.lease.awaitIdle()
                    context?.let { ctx ->
                        RecordingTransitionCleanup.finish(healthOwnership,DeviceHealthOwnership.owner(old.userId),old.database,
                            com.sprint.health.data.health.PlayServicesRecordingGateway(ctx))
                        com.sprint.health.data.health.RecordingPreferences(ctx,old.userId).deactivate()
                    }
                } finally {
                    context?.let { runCatching { com.sprint.health.data.privacy.ExportArtifacts.clearGeneration(it, SprintDatabase.hashAccountId(old.userId), old.generation) } }
                    old.database.close()
                    old.lease.closed.complete(Unit)
                }
            }
        }
    }

    @Synchronized
    open fun signOut() { invalidate(); _lifecycle.value = AccountLifecycle.SignedOut }

    fun legacyDatabase(): SprintDatabase = SprintDatabase.getInstance(checkNotNull(context))
}
