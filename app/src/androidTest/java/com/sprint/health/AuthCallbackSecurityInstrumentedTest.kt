package com.sprint.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.*
import com.sprint.health.data.local.SprintDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.UUID

/** Synthetic transport, real Android KeyStore, persisted preferences, Activity and account Room scopes. */
@RunWith(AndroidJUnit4::class)
class AuthCallbackSecurityInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val suffix = UUID.randomUUID().toString()
    private val pref = "r2_auth_test_$suffix"
    private val owner = "r2_test_$suffix"
    private val job = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val coordinator = AccountScopeCoordinator(context)
    private fun store() = EncryptedSessionStore(context, "SprintR2SyntheticAuthKey", pref)
    private var pending: PendingAuthFlow? = null
    private var exchanges = 0
    private var exchangeBarrier: (suspend () -> Unit)? = null
    private val service = object : SupabaseAuthService by RealSupabaseAuthService(SupabaseConfig.Unconfigured) {
        override val isConfigured = true
        override suspend fun login(email: String, password: String) = Result.success(session())
        override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success<UserProfile?>(UserProfile(userId, "Synthetic", onboardingCompleted = false))
        override suspend fun signOut(accessToken: String) = Result.success(Unit)
        override suspend fun registerPkce(email: String, password: String, flow: PendingAuthFlow): Result<AuthRegistrationResult> {
            pending = flow
            return Result.success(AuthRegistrationResult(null, true, email))
        }
        override suspend fun recoverPkce(email: String, flow: PendingAuthFlow): Result<Unit> { pending = flow; return Result.success(Unit) }
        override suspend fun exchangeCode(code: String, verifier: String): Result<AuthSession> {
            exchanges++
            exchangeBarrier?.invoke()
            return if (code == "synthetic_code" && verifier == pending?.verifier) Result.success(session()) else Result.failure(IllegalStateException("Synthetic rejection"))
        }
        override suspend fun resetPassword(newPassword: String, accessToken: String) = Result.success(Unit)
    }
    private fun session() = AuthSession(owner, "synthetic@example.test", "synthetic-access", "synthetic-refresh", System.currentTimeMillis()/1000 + 3600)
    private suspend fun repo(): AuthRepository = AuthRepository(service, store(), coordinator, job).also {
        withTimeout(10_000) { it.authState.first { state -> state != AuthState.Initializing } }
    }
    private fun callback(flow: PendingAuthFlow) = "${flow.redirectUrl}&code=synthetic_code"
    @After fun cleanup() = runBlocking {
        MainActivity.authRepositoryForTest = null; MainActivity.defaultGuestModeForTest = null
        job.cancel()
        val old = coordinator.currentScope(); coordinator.signOut(); old?.lease?.closed?.await()
        SprintDatabase.closeAccount(owner)
        context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(owner)}.db")
        context.getSharedPreferences(pref, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("${pref}_flows", Context.MODE_PRIVATE).edit().clear().commit()
        Unit
    }
    @Test fun pendingVerifierIsEncryptedAndRestoresAcrossStoreInstances() {
        val flow = PendingAuthFlow.create(AuthFlowKind.SIGNUP, "synthetic@example.test", null, System.currentTimeMillis())
        store().authFlows.save(flow)
        val raw = context.getSharedPreferences("${pref}_flows", Context.MODE_PRIVATE).getString("pending", "")!!
        assertFalse(raw.contains(flow.verifier)); assertFalse(raw.contains(flow.email))
        assertEquals(flow.verifier, store().authFlows.read()!!.verifier)
        assertNotNull(store().authFlows.claim(flow.id, System.currentTimeMillis()))
        assertNull(store().authFlows.read()); assertNull(store().authFlows.claim(flow.id, System.currentTimeMillis()))
    }
    @Test fun separateStoreInstancesCannotClaimFlowTwice() = runBlocking {
        val flow = PendingAuthFlow.create(AuthFlowKind.SIGNUP, "synthetic@example.test", null, System.currentTimeMillis())
        store().authFlows.save(flow)
        val gate = CompletableDeferred<Unit>()
        val stores = listOf(store(), store())
        val claims = stores.map { s -> async(Dispatchers.IO) { gate.await(); s.authFlows.claim(flow.id, System.currentTimeMillis()) } }
        gate.complete(Unit)
        assertEquals(1, claims.awaitAll().count { it != null })
    }
    @Test fun expiredPersistedFlowFailsClosed() {
        val flow = PendingAuthFlow.create(AuthFlowKind.RECOVERY, "synthetic@example.test", null, System.currentTimeMillis()-900_000)
        store().authFlows.save(flow)
        assertNull(store().authFlows.claim(flow.id, System.currentTimeMillis())); assertNull(store().authFlows.read())
    }
    @Test fun legitimateVerificationPublishesOnlyBoundAccountRoomScope() = runBlocking {
        val repo = repo(); repo.register("synthetic@example.test", "SyntheticPassword123!").getOrThrow()
        val flow = pending!!
        repo.handleAuthCallback(callback(flow)).getOrThrow()
        val bound = coordinator.requireScope(owner)
        assertEquals(owner, bound.userId)
        assertEquals("sprint_health_user_${SprintDatabase.hashAccountId(owner)}.db", bound.database.openHelper.databaseName)
        assertTrue(repo.handleAuthCallback(callback(flow)).isFailure); assertEquals(1, exchanges)
        assertEquals(owner, store().getSession()!!.userId)
    }
    @Test fun recoveryRevokesRealLeaseAndClearsDurableNormalSessionBeforeReset() = runBlocking {
        val repo = repo(); repo.login("synthetic@example.test", "SyntheticPassword123!").getOrThrow()
        val old = coordinator.requireScope(owner)
        old.bodyWeight.addRecord(72000).getOrThrow()
        repo.sendPasswordReset("synthetic@example.test").getOrThrow()
        repo.handleAuthCallback(callback(pending!!)).getOrThrow()
        assertNull(store().getSession()); assertNull(coordinator.currentScope())
        assertTrue(runCatching { old.lease.requireActive(owner) }.isFailure)
        assertTrue(runCatching { old.bodyWeight.addRecord(83000) }.isFailure)
        repo.resetPassword("NewSyntheticPassword123!", "synthetic-access").getOrThrow()
        val restarted = repo()
        assertEquals(AuthState.SignedOut, restarted.authState.value); assertNull(store().getSession())
    }
    @Test fun recoveryProcessRecreationWithoutResetCannotRestoreOldAccount() = runBlocking {
        val repo = repo(); repo.login("synthetic@example.test", "SyntheticPassword123!").getOrThrow()
        repo.sendPasswordReset("synthetic@example.test").getOrThrow(); val flow = pending!!
        repo.handleAuthCallback(callback(flow)).getOrThrow()
        assertEquals(AuthState.SignedOut, repo().authState.value)
        assertTrue(repo().handleAuthCallback(callback(flow)).isFailure)
    }
    @Test fun recoveryRevokesLeaseBeforeSuspendedExchangeAndSignOutRejectsLateResult() = runBlocking {
        val repo = repo(); repo.login("synthetic@example.test", "SyntheticPassword123!").getOrThrow()
        val captured = coordinator.requireScope(owner)
        repo.sendPasswordReset("synthetic@example.test").getOrThrow()
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        exchangeBarrier = { entered.complete(Unit); release.await() }
        val operation = async { repo.handleAuthCallback(callback(pending!!)) }
        withTimeout(10_000) { entered.await() }
        assertNull(store().getSession()); assertNull(coordinator.currentScope())
        assertTrue(runCatching { captured.lease.requireActive(owner) }.isFailure)
        repo.signOut(); release.complete(Unit)
        try { operation.await(); fail("Stale recovery published") } catch (_: CancellationException) { }
        assertEquals(AuthState.SignedOut, repo.authState.value); assertNull(store().getSession())
    }
    @Test fun activityClearsIntentAndSignOutSurvivesRecreation() = runBlocking {
        val repo = repo(); repo.register("synthetic@example.test", "SyntheticPassword123!").getOrThrow()
        val uri = callback(pending!!)
        MainActivity.authRepositoryForTest = repo; MainActivity.defaultGuestModeForTest = false
        val intent = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // ActivityScenario matches the launch Intent against Activity.getIntent(). A callback
        // intentionally clears that Intent before CREATED, so deliver through the real onNewIntent
        // entry point after the ordinary launch, then exercise framework recreation.
        android.util.Log.i("R2Lifecycle", "Launching synthetic Activity")
        ActivityScenario.launch<MainActivity>(Intent.makeMainActivity(android.content.ComponentName(context, MainActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)).use { activity ->
            android.util.Log.i("R2Lifecycle", "Delivering synthetic callback")
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
            withTimeout(10_000) { repo.authState.first { it is AuthState.OnboardingRequired } }
            android.util.Log.i("R2Lifecycle", "Verified callback completed")
            activity.onActivity { assertNull(it.intent.data) }
            repo.signOut()
            android.util.Log.i("R2Lifecycle", "Recreating signed-out Activity")
            activity.recreate()
            activity.onActivity { assertNull(it.intent.data) }
            assertEquals(AuthState.SignedOut, repo.authState.value); assertNull(store().getSession()); assertNull(coordinator.currentScope())
            assertTrue(repo.handleAuthCallback(uri).isFailure)
        }
    }
}
