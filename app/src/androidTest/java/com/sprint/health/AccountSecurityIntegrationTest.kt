package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.*
import com.sprint.health.data.adoption.LegacyDataAdoptionManager
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.privacy.DataExportManager
import com.sprint.health.data.sync.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.time.*
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccountSecurityIntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val a = "security_a_${UUID.randomUUID()}"
    private val b = "security_b_${UUID.randomUUID()}"
    private val service = object : SupabaseSyncService {
        override val isConfigured = true
        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> = Result.success(JSONArray().apply { records.forEach { put(it) } })
        override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String) = Result.success(JSONArray())
        override suspend fun deleteUserAccount(accessToken: String) = Result.success(Unit)
    }
    private val coordinator = AccountScopeCoordinator(context, service)
    @After fun cleanup() = runBlocking {
        val old = coordinator.currentScope()
        coordinator.signOut(); old?.lease?.closed?.await()
        for (id in listOf(a,b)) { SprintDatabase.closeAccount(id); context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(id)}.db") }
    }
    @Test fun completeScopePublishedTogetherAndRepeatedInitializationIsStable() {
        coordinator.switchToAccount(a)
        val first = coordinator.requireScope(a)
        assertTrue(first.database.isOpen)
        assertSame(first.database, coordinator.activeDatabase())
        assertSame(first.hydration, coordinator.activeHydrationRepository)
        assertSame(first.sync, coordinator.activeSyncRepository)
        coordinator.switchToAccount(a)
        assertSame(first, coordinator.requireScope(a))
    }
    @Test fun realRoomGoalsHydrationAndWeightStayWithTheirOwner() = runBlocking {
        coordinator.switchToAccount(a); val first = coordinator.requireScope(a)
        first.stepGoal.setGoal(12000, LocalDate.now()).getOrThrow()
        first.hydration.addEntry(321).getOrThrow()
        first.bodyWeight.addRecord(72000).getOrThrow()
        val pending = first.sync.getPendingCount()
        coordinator.switchToAccount(b); val second = coordinator.requireScope(b)
        second.stepGoal.setGoal(8000, LocalDate.now()).getOrThrow()
        second.hydration.addEntry(123).getOrThrow()
        second.bodyWeight.addRecord(84000).getOrThrow()
        assertEquals(8000, second.stepGoal.getGoalForDate(LocalDate.now()))
        assertEquals(123, second.hydration.getEntriesForDate(LocalDate.now()).sumOf { it.amountMl })
        assertEquals(84000, second.bodyWeight.getLatestRecord()!!.weightGrams)
        assertTrue(runCatching { first.bodyWeight.getLatestRecord() }.isFailure)
        coordinator.switchToAccount(a); val restored = coordinator.requireScope(a)
        assertEquals(12000, restored.stepGoal.getGoalForDate(LocalDate.now()))
        assertEquals(321, restored.hydration.getEntriesForDate(LocalDate.now()).sumOf { it.amountMl })
        assertEquals(72000, restored.bodyWeight.getLatestRecord()!!.weightGrams)
        assertEquals(pending, restored.sync.getPendingCount())
    }
    @Test fun failedNextAccountDoesNotExposePreviousOrLegacyDatabase() {
        val failing = object : AccountScopeCoordinator(context, service) {
            override fun openDatabase(context: Context, userId: String): SprintDatabase {
                if (userId == b) error("Injected open failure")
                return super.openDatabase(context,userId)
            }
        }
        failing.switchToAccount(a)
        assertTrue(runCatching { failing.switchToAccount(b) }.isFailure)
        assertNull(failing.activeDatabase()); assertNull(failing.activeProfileRepository)
        assertEquals(AccountLifecycle.Failed(b), failing.lifecycle.value)
        failing.signOut()
    }
    @Test fun signOutRejectsCapturedProfileAndSyncOperations() = runBlocking {
        coordinator.switchToAccount(a); val captured = coordinator.requireScope(a)
        coordinator.signOut()
        assertTrue(runCatching { captured.profile.setSyncEnabled(true) }.isFailure)
        assertTrue(runCatching { captured.sync.syncAll(a,"test-token") }.isFailure)
        assertNull(coordinator.activeDatabase())
    }
    @Test fun syncCannotRetargetCapturedDatabaseToNewOwner() = runBlocking {
        coordinator.switchToAccount(a); val captured = coordinator.requireScope(a)
        assertTrue(runCatching { captured.sync.enqueueAllAccountData(b) }.isFailure)
        assertTrue(runCatching { captured.sync.syncAll(b,"test-token") }.isFailure)
        assertEquals(0, captured.sync.getPendingCount())
    }
    @Test fun capturedExportRejectsSwitchAndNewExportContainsOnlyNewOwner() = runBlocking {
        coordinator.switchToAccount(a); val captured = coordinator.requireScope(a)
        captured.bodyWeight.addRecord(72000).getOrThrow()
        val export = DataExportManager(context,captured.database,captured.profile,captured.lease)
        coordinator.switchToAccount(b); val current = coordinator.requireScope(b)
        current.bodyWeight.addRecord(84000).getOrThrow()
        assertTrue(runCatching { export.exportToFile() }.isFailure)
        val json = DataExportManager(context,current.database,current.profile,current.lease).generateExportJson()
        assertFalse(json.contains("72000")); assertTrue(json.contains("84000"))
    }
    @Test fun adoptionCapabilityCannotFollowAccountSwitch() = runBlocking {
        coordinator.switchToAccount(a); val captured = coordinator.requireScope(a)
        val guest = SprintDatabase.createInMemory(context)
        try {
            val adoption = LegacyDataAdoptionManager(guest,captured.database,captured.profile,captured.lease)
            coordinator.switchToAccount(b)
            assertTrue(runCatching { adoption.adoptLegacyData(a).getOrThrow() }.isFailure)
            assertFalse(coordinator.requireScope(b).profile.isLegacyDataAdopted())
        } finally { guest.close() }
    }
    @Test fun completedAdoptionRetryDoesNotCreateMoreOutboxEntries() = runBlocking {
        coordinator.switchToAccount(a); val captured = coordinator.requireScope(a)
        captured.profile.setLegacyDataAdopted(true)
        val before = captured.sync.getPendingCount()
        val guest = SprintDatabase.createInMemory(context)
        try {
            val adoption = LegacyDataAdoptionManager(guest,captured.database,captured.profile,captured.lease)
            assertEquals(0, adoption.adoptLegacyData(a).getOrThrow().totalAdopted)
            assertEquals(before,captured.sync.getPendingCount())
        } finally { guest.close() }
    }
    @Test fun delayedInitializationCannotReplaceNewAccount() = runBlocking {
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val racing = object : AccountScopeCoordinator(context, service) {
            override fun openDatabase(context: Context, userId: String): SprintDatabase {
                if (userId == a) { entered.countDown(); check(release.await(10, java.util.concurrent.TimeUnit.SECONDS)) }
                return super.openDatabase(context, userId)
            }
        }
        val old = async(Dispatchers.IO) { runCatching { racing.switchToAccount(a) } }
        assertTrue(entered.await(10, java.util.concurrent.TimeUnit.SECONDS))
        racing.switchToAccount(b)
        release.countDown()
        assertTrue(old.await().isFailure)
        val current = racing.requireScope(b)
        assertEquals(b, current.userId)
        racing.signOut(); current.lease.closed.await()
    }
    @Test fun signOutDuringInitializationRemainsSignedOut() = runBlocking {
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val racing = object : AccountScopeCoordinator(context, service) {
            override fun openDatabase(context: Context, userId: String): SprintDatabase {
                entered.countDown(); check(release.await(10, java.util.concurrent.TimeUnit.SECONDS))
                return super.openDatabase(context,userId)
            }
        }
        val pending = async(Dispatchers.IO) { runCatching { racing.switchToAccount(a) } }
        assertTrue(entered.await(10, java.util.concurrent.TimeUnit.SECONDS))
        racing.signOut(); release.countDown()
        assertTrue(pending.await().isFailure)
        assertEquals(AccountLifecycle.SignedOut,racing.lifecycle.value)
        assertNull(racing.activeDatabase())
    }
    @Test fun nonCooperativeOldSyncResponseCannotWriteAfterSwitch() = runBlocking {
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val delayed = object : SupabaseSyncService by service {
            override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String): Result<JSONArray> = withContext(NonCancellable) {
                entered.complete(Unit); release.await()
                Result.success(JSONArray().put(JSONObject().put("user_id", userId).put("id", "forbidden-old-result")))
            }
        }
        val racing = AccountScopeCoordinator(context, delayed)
        racing.switchToAccount(a); val captured = racing.requireScope(a)
        captured.lease.bindSession(a,"token-a")
        captured.profile.setSyncEnabled(true)
        val pending = async { runCatching { captured.sync.syncAll(a,"token-a") } }
        entered.await(); racing.switchToAccount(b); release.complete(Unit)
        assertTrue(pending.await().isFailure)
        val current = racing.requireScope(b)
        assertTrue(current.database.stepGoalDao().getAllGoals().isEmpty())
        captured.lease.closed.await()
        racing.signOut(); current.lease.closed.await()
    }
    @Test fun syncRejectsWrongTokenEvenForMatchingOwner() = runBlocking {
        coordinator.switchToAccount(a); val captured = coordinator.requireScope(a)
        captured.lease.bindSession(a,"token-a")
        captured.profile.setSyncEnabled(true)
        assertTrue(runCatching { captured.sync.syncAll(a,"token-b") }.isFailure)
    }

    @Test fun actualWorkerRejectsMismatchedAccountBeforeOpeningDatabase() = runBlocking {
        val request = androidx.work.OneTimeWorkRequestBuilder<com.sprint.health.data.health.LocalHistoryWork>()
            .setInputData(androidx.work.workDataOf("account_id" to a)).build()
        val file = context.getDatabasePath("sprint_health_user_${SprintDatabase.hashAccountId(a)}.db")
        assertFalse(file.exists())
        val manager = androidx.work.WorkManager.getInstance(context)
        manager.enqueue(request)
        val info = withTimeout(15000) { manager.getWorkInfoByIdFlow(request.id).first { it?.state?.isFinished == true } }
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED,info!!.state)
        assertFalse("Mismatched worker must not open account storage",file.exists())
    }

    private suspend fun authenticated(owner: String): com.sprint.health.data.auth.AuthRepository {
        val store = com.sprint.health.data.auth.InMemorySessionStore().apply {
            saveSession(com.sprint.health.data.auth.AuthSession(owner,"test@example.test","test-token","refresh",System.currentTimeMillis()/1000+3600))
        }
        val authService = object : com.sprint.health.data.auth.SupabaseAuthService by com.sprint.health.data.auth.RealSupabaseAuthService(com.sprint.health.data.auth.SupabaseConfig.Unconfigured) {
            override val isConfigured = true
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success<com.sprint.health.data.auth.UserProfile?>(com.sprint.health.data.auth.UserProfile(userId,onboardingCompleted=true))
        }
        return com.sprint.health.data.auth.AuthRepository(authService,store,coordinator).also { it.initialize() }
    }
    @Test fun deletionRejectsWrongAccountBeforeRemoteOrLocalWork() = runBlocking {
        val auth = authenticated(a)
        var remote = false; var local = false
        assertTrue(auth.deleteAccountData(b,"test-token",{ remote = true },{ local = true }).isFailure)
        assertFalse(remote); assertFalse(local)
        assertEquals(a,coordinator.requireScope(a).userId)
    }
    @Test fun failedRemoteDeletionDoesNotPurgeLocalAccountOrReportSuccess() = runBlocking {
        val auth = authenticated(a)
        var local = false
        assertTrue(auth.deleteAccountData(a,"test-token",{ error("Injected remote failure") },{ local = true }).isFailure)
        assertFalse(local)
        assertTrue(coordinator.requireScope(a).database.isOpen)
    }
    @Test fun staleDeletionCallbackCannotPurgeNewAccount() = runBlocking {
        val auth = authenticated(a)
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        var local = false
        val pending = async { runCatching { auth.deleteAccountData(a,"test-token",{ entered.complete(Unit); release.await() },{ local = true }) } }
        entered.await(); coordinator.switchToAccount(b); release.complete(Unit)
        assertTrue(pending.await().isFailure)
        assertFalse(local)
        assertTrue(coordinator.requireScope(b).database.isOpen)
    }

    @Test fun oldCleanupCannotDeleteNewGenerationExportForSameAccount() = runBlocking {
        coordinator.switchToAccount(a); val old = coordinator.requireScope(a)
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val pending = async { runCatching { old.lease.run { withContext(NonCancellable) { entered.complete(Unit); release.await() } } } }
        entered.await()
        coordinator.switchToAccount(b); coordinator.switchToAccount(a)
        val current = coordinator.requireScope(a)
        val file = DataExportManager(context,current.database,current.profile,current.lease).exportToFile()
        release.complete(Unit); pending.await(); old.lease.closed.await()
        assertTrue("Old cleanup must not erase the new scope's export",file.exists())
    }

}
