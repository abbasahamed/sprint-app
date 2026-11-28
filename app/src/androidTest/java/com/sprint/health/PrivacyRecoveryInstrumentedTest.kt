package com.sprint.health

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.account.SharedPreferencesAccountProfileRepository
import com.sprint.health.data.adoption.GuestAdoptionLedger
import com.sprint.health.data.adoption.LegacyDataAdoptionManager
import com.sprint.health.data.auth.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.StepGoalEntity
import com.sprint.health.data.privacy.DeletionStage
import com.sprint.health.data.privacy.ExportArtifacts
import com.sprint.health.data.sync.RealSupabaseSyncService
import com.sprint.health.data.sync.SupabaseSyncService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.net.SocketTimeoutException
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PrivacyRecoveryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val a = "r7_${UUID.randomUUID()}"
    private val b = "r7_${UUID.randomUUID()}"
    private val job = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store = EncryptedSessionStore(context, "synthetic_$a", "synthetic_$a")
    private val session = AuthSession(a, "a@example.test", "synthetic", "synthetic-refresh", System.currentTimeMillis()/1000 + 3600)
    private var retry: suspend () -> Result<Unit> = { Result.failure(SocketTimeoutException()) }
    private var refresh: suspend () -> Result<AuthSession> = { Result.success(session) }
    private val sync = object : SupabaseSyncService by RealSupabaseSyncService(SupabaseConfig.Unconfigured) {
        override suspend fun deleteUserAccount(accessToken: String) = retry()
    }
    private val service = object : SupabaseAuthService by RealSupabaseAuthService(SupabaseConfig.Unconfigured) {
        override val isConfigured = true
        override suspend fun refreshToken(refreshToken: String) = refresh()
        override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success<UserProfile?>(UserProfile(userId, onboardingCompleted = true))
    }
    private val coordinator = AccountScopeCoordinator(context, sync)
    private val journal get() = coordinator.deletionJournal!!
    private fun dbName(owner: String) = "sprint_health_user_${SprintDatabase.hashAccountId(owner)}.db"
    private suspend fun open(sessionStore: SessionStore = store) = AuthRepository(service, sessionStore, coordinator, job).also {
        withTimeout(10_000) { it.authState.first { state -> state != AuthState.Initializing } }
    }

    @After fun cleanup() {
        runBlocking {
            job.cancel()
            val lease = coordinator.currentScope()?.lease
            coordinator.signOut()
            lease?.closed?.await()
            for (owner in listOf(a, b)) {
                SprintDatabase.closeAccount(owner)
                context.deleteDatabase(dbName(owner))
                val fullHash = SharedPreferencesAccountProfileRepository.hashAccountId(owner)
                context.deleteSharedPreferences("sprint_profile_$fullHash")
                context.deleteSharedPreferences("sprint_draft_$fullHash")
                context.getSharedPreferences("sprint_account_erasure_v1", Context.MODE_PRIVATE)
                    .edit().remove(fullHash).commit()
                ExportArtifacts.clearAccount(context, SprintDatabase.hashAccountId(owner))
            }
            context.deleteSharedPreferences("synthetic_$a")
            context.deleteSharedPreferences("synthetic_${a}_flows")
            java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry("synthetic_$a") }
        }
    }

    @Test fun cancellationBeforeRemoteNeverCallsDeletion() = runBlocking {
        store.saveSession(session)
        val auth = open()
        coordinator.requireScope(a).lease.bindSession(a, session.accessToken, remoteAvailable = false)
        // Put the repository into local-only mode so deletion must refresh first.
        refresh = { Result.failure(SocketTimeoutException()) }
        assertTrue(auth.refreshActiveSession(force = true).isFailure)
        val entered = CompletableDeferred<Unit>()
        refresh = { entered.complete(Unit); awaitCancellation() }
        val request = launch { auth.deleteAccountData(a, session.accessToken, { fail("Unexpected remote deletion") }, {}) }
        withTimeout(5_000) { entered.await() }
        request.cancelAndJoin()
        assertNull(journal.stage(a))
        assertEquals(a, store.getSession()?.userId)
    }

    @Test fun ambiguousTimeoutCannotEraseOrReopenAccountOnRestart() = runBlocking {
        store.saveSession(session)
        val auth = open()
        assertTrue(auth.deleteAccountData(a, session.accessToken, { throw SocketTimeoutException() }, { fail("Unexpected local erase") }).isFailure)
        assertEquals(DeletionStage.REMOTE_UNKNOWN, journal.stage(a))
        coordinator.signOut()
        val restarted = open()
        assertTrue(restarted.authState.value is AuthState.RecoverableError)
        assertTrue(context.getDatabasePath(dbName(a)).exists())
        assertNull(coordinator.currentScope())
        assertTrue(runCatching { SprintDatabase.openOwnedAccount(context, a) }.isFailure)
        retry = { Result.success(Unit) }
        assertEquals(AuthState.SignedOut, open().authState.value)
        assertEquals(DeletionStage.COMPLETE, journal.stage(a))
    }

    @Test fun confirmedDeletionRecordsSurviveFailedCleanupAndOnlyEraseTheOwner() = runBlocking {
        store.saveSession(session)
        val other = SprintDatabase.forAccount(context, b)
        other.openHelper.writableDatabase
        other.stepGoalDao().insertGoal(goal("other"))
        val auth = open()
        val scope = coordinator.requireScope(a)
        val path = context.getDatabasePath(dbName(a))
        val blocker = File(path, "blocked")
        val failure = auth.deleteAccountData(a, session.accessToken, {}, {
            assertTrue(context.deleteDatabase(dbName(a)))
            assertTrue(path.mkdir())
            blocker.writeText("synthetic")
        })
        assertTrue(failure.isFailure)
        assertEquals(DeletionStage.LOCAL_PENDING, journal.stage(a))
        assertTrue(runCatching { scope.lease.requireActive() }.isFailure)
        assertTrue(runCatching { SprintDatabase.openOwnedAccount(context, a) }.isFailure)
        assertTrue(blocker.delete())
        assertTrue(path.delete())
        store.saveSession(session.copy(userId = b))
        assertTrue(open().authState.value is AuthState.Ready)
        assertEquals(DeletionStage.COMPLETE, journal.stage(a))
        assertEquals("other", other.stepGoalDao().getAllGoals().single().id)
        assertEquals(b, store.getSession()?.userId)
        assertTrue(auth.deleteAccountData(a, session.accessToken, { fail("Repeated remote delete") }, { fail("Repeated local delete") }).isSuccess)
    }

    @Test fun cancellationAfterRemoteDispatchFinishesConfirmedCleanup() = runBlocking {
        store.saveSession(session)
        val auth = open()
        val entered = CompletableDeferred<Unit>()
        val reply = CompletableDeferred<Unit>()
        val request = launch { auth.deleteAccountData(a, session.accessToken, { entered.complete(Unit); reply.await() }, {}) }
        withTimeout(5_000) { entered.await() }
        assertEquals(DeletionStage.REMOTE_UNKNOWN, journal.stage(a))
        request.cancel()
        reply.complete(Unit)
        withTimeout(5_000) { request.join() }
        assertEquals(DeletionStage.COMPLETE, journal.stage(a))
        assertNull(store.getSession())
        assertFalse(context.getDatabasePath(dbName(a)).exists())
    }

    private inline fun <T> SprintDatabase.useDatabase(block: (SprintDatabase) -> T): T =
        try { block(this) } finally { close() }

    private fun goal(id: String) = StepGoalEntity(id, 10000, "2026-11-28", 1L, "UTC")

    @Test fun interruptedAdoptionIsExclusiveAndResumesWithoutDuplicateOutbox() = runBlocking {
        val guest = SprintDatabase.createInMemory(context)
        val first = SprintDatabase.createInMemory(context)
        val second = SprintDatabase.createInMemory(context)
        try {
            guest.stepGoalDao().insertGoal(goal("guest-original"))
            val profile = SharedPreferencesAccountProfileRepository(context, a)
            val interrupted = LegacyDataAdoptionManager(guest, first, profile, afterTargetCommit = { throw CancellationException("synthetic") })
            try { interrupted.adoptLegacyData(a); fail("Expected cancellation") } catch (_: CancellationException) { }
            assertEquals("guest-original", guest.stepGoalDao().getAllGoals().single().id)
            assertEquals(1, first.syncOutboxDao().countPendingDirect())
            val other = LegacyDataAdoptionManager(guest, second, SharedPreferencesAccountProfileRepository(context, b))
            assertEquals(0, other.adoptLegacyData(b).getOrThrow().totalAdopted)
            assertEquals(0, LegacyDataAdoptionManager(guest, first, profile).adoptLegacyData(a).getOrThrow().totalAdopted)
            assertEquals(1, first.syncOutboxDao().countPendingDirect())
            assertTrue(guest.stepGoalDao().getAllGoals().isEmpty())
            first.clearAllTables() // Only the isolated synthetic target is affected.
            assertEquals(0, other.adoptLegacyData(b).getOrThrow().totalAdopted)
            guest.stepGoalDao().insertGoal(goal("new-guest"))
            assertEquals(1, other.adoptLegacyData(b).getOrThrow().totalAdopted)
        } finally { guest.close(); first.close(); second.close() }
    }

    @Test fun failedTargetTransactionKeepsGuestSourceAndDurableClaim() = runBlocking {
        val name = "claimed-guest-$a.db"
        fun guest() = Room.databaseBuilder(context, SprintDatabase::class.java, name).build()
        val first = SprintDatabase.createInMemory(context)
        val second = SprintDatabase.createInMemory(context)
        try {
            first.stepGoalDao().insertGoal(goal("collision").copy(targetSteps = 2000))
            val profile = SharedPreferencesAccountProfileRepository(context, a)
            guest().useDatabase {
                it.stepGoalDao().insertGoal(goal("collision"))
                assertTrue(LegacyDataAdoptionManager(it, first, profile).adoptLegacyData(a).isFailure)
                assertEquals(0, first.syncOutboxDao().countPendingDirect())
            }
            guest().useDatabase {
                assertEquals(10000L, it.stepGoalDao().getAllGoals().single().targetSteps)
                val other = LegacyDataAdoptionManager(it, second, SharedPreferencesAccountProfileRepository(context, b))
                assertEquals(0, other.checkAvailableLegacyData().totalCount)
                assertEquals(0, other.adoptLegacyData(b).getOrThrow().totalAdopted)
                first.stepGoalDao().deleteById("collision")
                assertEquals(1, LegacyDataAdoptionManager(it, first, profile).adoptLegacyData(a).getOrThrow().totalAdopted)
                assertTrue(it.stepGoalDao().getAllGoals().isEmpty())
            }
        } finally { first.close(); second.close(); context.deleteDatabase(name) }
    }

    @Test fun credentialClearFailureCannotPublishDeletionCompletion() = runBlocking {
        store.saveSession(session)
        val failingStore = object : SessionStore by store {
            override fun clearSessionMatching(matches: (AuthSession) -> Boolean) {
                throw SessionStorageException(SessionStorageOperation.CLEAR)
            }
        }
        val auth = open(failingStore)
        assertTrue(auth.deleteAccountData(a, session.accessToken, {}, {}).isFailure)
        assertEquals(DeletionStage.LOCAL_PENDING, journal.stage(a))
        assertEquals(a, store.getSession()?.userId)
        assertNull(coordinator.currentScope())
        assertEquals(AuthState.SignedOut, open().authState.value)
        assertNull(store.getSession())
        assertEquals(DeletionStage.COMPLETE, journal.stage(a))
    }

    @Test fun simultaneousAdoptionsCannotClaimSameRecord() = runBlocking {
        val guest = SprintDatabase.createInMemory(context)
        val first = SprintDatabase.createInMemory(context)
        val second = SprintDatabase.createInMemory(context)
        try {
            guest.stepGoalDao().insertGoal(goal("contested"))
            val release = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val one = LegacyDataAdoptionManager(guest, first, SharedPreferencesAccountProfileRepository(context, a), afterTargetCommit = { entered.complete(Unit); release.await() })
            val two = LegacyDataAdoptionManager(guest, second, SharedPreferencesAccountProfileRepository(context, b))
            val left = async { one.adoptLegacyData(a).getOrThrow() }
            withTimeout(5_000) { entered.await() }
            val right = async { two.adoptLegacyData(b).getOrThrow() }
            release.complete(Unit)
            assertEquals(1, left.await().totalAdopted)
            assertEquals(0, right.await().totalAdopted)
        } finally { guest.close(); first.close(); second.close() }
    }

    @Test fun historicalGuestRowsRemainLocalAndNewRowsCanBeAdoptedAfterReopen() = runBlocking {
        val name = "guest-test-$a.db"
        val target = SprintDatabase.createInMemory(context)
        try {
            Room.databaseBuilder(context, SprintDatabase::class.java, name).build().useDatabase {
                it.stepGoalDao().insertGoal(goal("historical"))
            }
            fun reopen() = Room.databaseBuilder(context, SprintDatabase::class.java, name).addCallback(GuestAdoptionLedger).build()
            reopen().useDatabase { it.stepGoalDao().insertGoal(goal("new")) }
            reopen().useDatabase { guest ->
                val manager = LegacyDataAdoptionManager(guest, target, SharedPreferencesAccountProfileRepository(context, a))
                assertEquals(1, manager.checkAvailableLegacyData().totalCount)
                assertEquals(1, manager.adoptLegacyData(a).getOrThrow().totalAdopted)
                assertEquals("historical", guest.stepGoalDao().getAllGoals().single().id)
                assertEquals("new", target.stepGoalDao().getAllGoals().single().id)
            }
        } finally { target.close(); context.deleteDatabase(name) }
    }

    @Test fun exportRetentionPreservesFreshAndUnrelatedFilesAndRemovesStalePartial() {
        val hash = SprintDatabase.hashAccountId(a)
        val dir = File(context.cacheDir, "exports/${hash}_1").apply { mkdirs() }
        val now = System.currentTimeMillis()
        val expired = File(dir, "sprint_export_1.json").apply { writeText("expired"); setLastModified(now - ExportArtifacts.RETENTION_MS - 1_000) }
        val partial = File(dir, "sprint_export_2.partial").apply { writeText("partial"); setLastModified(now - ExportArtifacts.RETENTION_MS - 1_000) }
        val active = File(dir, "sprint_export_3.json").apply { writeText("active"); setLastModified(now) }
        val unrelated = File(dir, "keep.txt").apply { writeText("unrelated") }
        try {
            ExportArtifacts.prune(context, now)
            assertFalse(expired.exists())
            assertFalse(partial.exists())
            assertTrue(active.exists())
            ExportArtifacts.clearAccount(context, hash)
            assertFalse(active.exists())
            assertTrue(unrelated.exists())
        } finally { unrelated.delete(); dir.delete() }
    }
}
