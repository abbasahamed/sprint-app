package com.sprint.health

import com.sprint.health.data.auth.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthCallbackSecurityTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val store = InMemorySessionStore()
    private val service = FakeSupabaseAuthService().apply { registrationRequireEmailVerification = true }
    private val coordinator = FakeAccountScopeCoordinator()
    private var clock = System.currentTimeMillis()
    private fun repo() = AuthRepository(service, store, coordinator, scope, dispatcher, { clock })
    private suspend fun signup(repo: AuthRepository): PendingAuthFlow {
        repo.register("confirmed_athlete@sprint.org", "SyntheticPassword123!").getOrThrow()
        return store.authFlows.read()!!
    }
    private fun uri(flow: PendingAuthFlow, code: String = "valid_code") = "${flow.redirectUrl}&code=$code"

    @Test fun s256MatchesRfc7636Vector() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", PendingAuthFlow.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }
    @Test fun verifierAndFlowAreIndependentUnpredictableValues() {
        val a = PendingAuthFlow.create(AuthFlowKind.SIGNUP, "a@test.example", null, clock)
        val b = PendingAuthFlow.create(AuthFlowKind.SIGNUP, "a@test.example", null, clock)
        assertEquals(43, a.verifier.length); assertNotEquals(a.id, a.verifier); assertNotEquals(a.verifier, b.verifier)
    }
    @Test fun unsolicitedTokensNeverCallService() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle()
        assertTrue(repo.handleAuthCallback("sprint://auth/callback#access_token=synthetic&type=signup").isFailure)
        assertEquals(0, service.exchangeCount); assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
    }
    @Test fun missingAndMismatchedFlowDoNotConsumeValidPending() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        assertTrue(repo.handleAuthCallback("sprint://auth/callback?code=valid_code").isFailure)
        assertTrue(repo.handleAuthCallback(uri(flow).replace(flow.id, "a".repeat(43))).isFailure)
        assertSame(flow, store.authFlows.read()); assertEquals(0, service.exchangeCount)
        assertTrue(repo.handleAuthCallback(uri(flow)).isSuccess)
    }
    @Test fun expiredFlowConsumedWithoutExchange() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo); clock += 15 * 60_000L
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertNull(store.authFlows.read()); assertEquals(0, service.exchangeCount)
    }
    @Test fun clockRollbackRejected() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo); clock--
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertNull(store.getSession())
    }
    @Test fun invalidCodeCannotRetryConsumedFlow() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        assertTrue(repo.handleAuthCallback(uri(flow, "wrong_code")).isFailure)
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertEquals(1, service.exchangeCount); assertNull(store.getSession())
    }
    @Test fun wrongVerifierRejectedByExchange() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        store.authFlows.save(PendingAuthFlow(flow.id, "x".repeat(43), flow.kind, flow.email, null, clock))
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertNull(store.getSession())
    }
    @Test fun repeatedAndConcurrentDeliveryEstablishOneSession() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        val results = awaitAll(async { repo.handleAuthCallback(uri(flow)) }, async { repo.handleAuthCallback(uri(flow)) })
        assertEquals(1, results.count { it.isSuccess }); assertEquals(1, service.exchangeCount)
        assertEquals("confirmed_user_1", coordinator.activeUserId.value)
    }
    @Test fun loginSupersedesPendingCallbackWithoutReplacingNewOwner() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        repo.login("b@test.example", "SyntheticPassword123!").getOrThrow()
        val b = store.getSession()!!
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertEquals(b, store.getSession()); assertEquals(b.userId, coordinator.activeUserId.value)
    }
    @Test fun initiatedFlowCannotSilentlyChangeAnExistingAccount() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        val b = AuthSession("b", "b@test.example", "synthetic", "synthetic-refresh", clock / 1000 + 3600)
        store.saveSession(b); coordinator.switchToAccount("b") { true }
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertEquals(b, store.getSession()); assertEquals("b", coordinator.activeUserId.value)
    }
    @Test fun pendingVerificationSurvivesRepositoryRecreationButNotReplay() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        val recreated = repo(); testScheduler.advanceUntilIdle()
        assertTrue(recreated.handleAuthCallback(uri(flow)).isSuccess)
        recreated.signOut()
        val restart = repo(); testScheduler.advanceUntilIdle()
        assertTrue(restart.handleAuthCallback(uri(flow)).isFailure); assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
    }
    @Test fun signOutWhileExchangeSuspendedCannotRepublishSession() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        service.exchangeBarrier = { entered.complete(Unit); release.await() }
        val operation = async { repo.handleAuthCallback(uri(flow)) }
        entered.await(); repo.signOut(); release.complete(Unit)
        try { operation.await(); fail("Obsolete operation accepted") } catch (_: CancellationException) { }
        assertNull(store.getSession()); assertNull(coordinator.activeUserId.value); assertEquals(AuthState.SignedOut, repo.authState.value)
    }
    @Test fun interruptedExchangeFailsClosedAcrossRestart() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        service.exchangeBarrier = { throw CancellationException("Synthetic interruption") }
        try { repo.handleAuthCallback(uri(flow)); fail() } catch (_: CancellationException) { }
        service.exchangeBarrier = null
        val restart = repo(); testScheduler.advanceUntilIdle()
        assertTrue(restart.handleAuthCallback(uri(flow)).isFailure); assertNull(store.getSession())
    }
    @Test fun recoveryRevokesPreviousScopeAndDoesNotPersistRecoveryCredentials() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle()
        repo.login("a@test.example", "SyntheticPassword123!").getOrThrow()
        repo.sendPasswordReset("a@test.example").getOrThrow(); val flow = store.authFlows.read()!!
        assertTrue(repo.handleAuthCallback(uri(flow)).isSuccess)
        assertTrue(repo.authState.value is AuthState.PasswordRecovery); assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
        val restart = repo(); testScheduler.advanceUntilIdle()
        assertEquals(AuthState.SignedOut, restart.authState.value); assertTrue(restart.handleAuthCallback(uri(flow)).isFailure)
    }
    @Test fun completedResetCannotRestorePreviousSession() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); repo.login("a@test.example", "SyntheticPassword123!").getOrThrow()
        repo.sendPasswordReset("a@test.example").getOrThrow(); val flow = store.authFlows.read()!!
        repo.handleAuthCallback(uri(flow)).getOrThrow()
        assertTrue(repo.resetPassword("DifferentSyntheticPassword123!", "wrong").isFailure)
        repo.resetPassword("DifferentSyntheticPassword123!", "recovery_token_abc").getOrThrow()
        val restart = repo(); testScheduler.advanceUntilIdle()
        assertEquals(AuthState.SignedOut, restart.authState.value); assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
    }
    @Test fun differentAccountRecoveryRequestRejected() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); repo.login("a@test.example", "SyntheticPassword123!").getOrThrow()
        assertTrue(repo.sendPasswordReset("b@test.example").isFailure); assertNull(store.authFlows.read())
    }
    @Test fun responseForWrongEmailRejected() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        service.flow = PendingAuthFlow(flow.id, flow.verifier, flow.kind, "b@test.example", null, clock)
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure); assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
    }
    @Test fun destroyedViewModelInvalidatesDelayedCallbackPublication() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); val flow = signup(repo)
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        service.exchangeBarrier = { entered.complete(Unit); release.await() }
        val operation = async { repo.handleAuthCallback(uri(flow)) }
        entered.await(); repo.invalidateInFlightAuthentication(); release.complete(Unit)
        try { operation.await(); fail("Destroyed owner published credentials") } catch (_: CancellationException) { }
        assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
    }
    @Test fun expiredRecoveryCannotSubmitPasswordChange() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle()
        repo.sendPasswordReset("a@test.example").getOrThrow(); val flow = store.authFlows.read()!!
        repo.handleAuthCallback(uri(flow)).getOrThrow(); clock += 15 * 60_000L
        assertTrue(repo.resetPassword("NewSyntheticPassword123!", "recovery_token_abc").isFailure)
        assertNull(store.getSession()); assertNull(coordinator.activeUserId.value)
    }

    @Test fun recoveryPendingCannotRevokeMismatchedLiveScope() = runTest(dispatcher) {
        val repo = repo(); testScheduler.advanceUntilIdle(); repo.login("a@test.example", "SyntheticPassword123!").getOrThrow()
        repo.sendPasswordReset("a@test.example").getOrThrow(); val flow = store.authFlows.read()!!
        coordinator.switchToAccount("different_owner") { true }
        assertTrue(repo.handleAuthCallback(uri(flow)).isFailure)
        assertEquals("different_owner", coordinator.activeUserId.value); assertNotNull(store.getSession()); assertEquals(0, service.exchangeCount)
    }

}
