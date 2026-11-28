package com.sprint.health

import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)
    private lateinit var fakeService: FakeSupabaseAuthService
    private lateinit var fakeSessionStore: InMemorySessionStore
    private lateinit var fakeCoordinator: FakeAccountScopeCoordinator

    @Before
    fun setUp() {
        fakeService = FakeSupabaseAuthService()
        fakeSessionStore = InMemorySessionStore()
        fakeCoordinator = FakeAccountScopeCoordinator()
    }

    private fun createRepository(): AuthRepository {
        return AuthRepository(
            service = fakeService,
            sessionStore = fakeSessionStore,
            accountScopeCoordinator = fakeCoordinator,
            scope = testScope,
            accountDispatcher = testDispatcher
        )
    }

    @Test
    fun unconfiguredBackend_initializesToConfigurationRequired() = runTest(testDispatcher) {
        fakeService.isConfigured = false
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        assertTrue(repo.authState.value is AuthState.ConfigurationRequired)
    }

    @Test
    fun configuredBackend_noSession_initializesToSignedOut() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        assertTrue(repo.authState.value is AuthState.SignedOut)
    }

    @Test
    fun validSession_initializesToReady_whenOnboardingCompleted() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref1", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete One", onboardingCompleted = true)

        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val state = repo.authState.value
        assertTrue(state is AuthState.Ready)
        assertEquals("u1", (state as AuthState.Ready).session.userId)
        assertEquals("u1", fakeCoordinator.activeUserId.value)
    }

    @Test
    fun validSession_initializesToOnboardingRequired_whenNotCompleted() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val session = AuthSession("u2", "newbie@sprint.org", "tok2", "ref2", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u2"] = UserProfile("u2", "New Athlete", onboardingCompleted = false)

        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val state = repo.authState.value
        assertTrue(state is AuthState.OnboardingRequired)
        assertEquals("u2", (state as AuthState.OnboardingRequired).session.userId)
    }

    @Test
    fun expiredSession_refreshedSuccessfully_savesAndInitializes() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        // Expired timestamp
        val expiredSession = AuthSession("u1", "athlete@sprint.org", "old_tok", "ref1", (System.currentTimeMillis() / 1000) - 100)
        fakeSessionStore.saveSession(expiredSession)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete One", onboardingCompleted = true)

        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val state = repo.authState.value
        assertTrue(state is AuthState.Ready)
        assertEquals("refreshed_tok_ref1", (state as AuthState.Ready).session.accessToken)
        assertEquals("refreshed_tok_ref1", fakeSessionStore.getSession()?.accessToken)
    }

    @Test
    fun expiredSession_refreshFails_signsOut() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        fakeService.failRefreshToken = true
        val expiredSession = AuthSession("u1", "athlete@sprint.org", "old_tok", "bad_ref", (System.currentTimeMillis() / 1000) - 100)
        fakeSessionStore.saveSession(expiredSession)

        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        assertTrue(repo.authState.value is AuthState.SignedOut)
        assertNull(fakeSessionStore.getSession())
        assertNull(fakeCoordinator.activeUserId.value)
    }

    @Test
    fun register_invalidEmail_failsWithInvalidCredentials() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.register("not-an-email", "ValidPassword123!")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthError.InvalidCredentials)
    }

    @Test
    fun register_weakPassword_failsWithWeakPassword() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.register("athlete@sprint.org", "short")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthError.WeakPassword)
    }

    @Test
    fun register_verificationRequired_emitsVerificationRequired() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        fakeService.registrationRequireEmailVerification = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.register("newuser@sprint.org", "ValidPassword123!")
        assertTrue(result.isSuccess)
        val state = repo.authState.value
        assertTrue(state is AuthState.VerificationRequired)
        assertEquals("newuser@sprint.org", (state as AuthState.VerificationRequired).email)
    }

    @Test
    fun register_immediateSession_scopesAccountAndEmitsOnboardingRequired() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        fakeService.registrationRequireEmailVerification = false
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.register("fastuser@sprint.org", "ValidPassword123!")
        assertTrue(result.isSuccess)
        val state = repo.authState.value
        assertTrue(state is AuthState.OnboardingRequired)
        assertNotNull(fakeSessionStore.getSession())
        assertNotNull(fakeCoordinator.activeUserId.value)
    }

    @Test
    fun login_success_savesSessionAndEmitsReady() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        fakeService.profiles["u_login"] = UserProfile("u_login", "Signed In User", onboardingCompleted = true)
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.login("u_login@sprint.org", "ValidPassword123!")
        assertTrue(result.isSuccess)
        val state = repo.authState.value
        assertTrue(state is AuthState.Ready)
        assertEquals("u_login", fakeCoordinator.activeUserId.value)
        assertEquals("u_login", fakeSessionStore.getSession()?.userId)
    }

    @Test
    fun login_serviceFailure_emitsRecoverableError() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        fakeService.loginError = AuthError.InvalidCredentials("Invalid email or password.")
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.login("wrong@sprint.org", "WrongPassword123!")
        assertTrue(result.isFailure)
        val state = repo.authState.value
        assertTrue(state is AuthState.RecoverableError)
        assertEquals("Invalid email or password.", (state as AuthState.RecoverableError).error.message)

        // Clear error returns to fallback state
        repo.clearError()
        assertTrue(repo.authState.value is AuthState.SignedOut)
    }

    @Test
    fun googleSignIn_success_savesSessionAndEmitsReady() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.loginWithGoogle("valid_google_token_123")
        assertTrue(result.isSuccess)
        assertNotNull(fakeSessionStore.getSession())
        assertNotNull(fakeCoordinator.activeUserId.value)
    }

    @Test
    fun passwordReset_callsService() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.sendPasswordReset("athlete@sprint.org")
        assertTrue(result.isSuccess)
        assertEquals("athlete@sprint.org", fakeService.lastPasswordResetEmail)
    }

    @Test
    fun passwordRecoveryCallback_emitsPasswordRecovery() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        repo.sendPasswordReset("athlete@sprint.org")
        val flow = fakeSessionStore.authFlows.read()!!
        repo.handleAuthCallback("${flow.redirectUrl}&code=valid_code")
        val state = repo.authState.value
        assertTrue(state is AuthState.PasswordRecovery)
        assertEquals("recovery_token_abc", (state as AuthState.PasswordRecovery).accessToken)
    }

    @Test
    fun resetPassword_shortPassword_failsWithWeakPassword() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.resetPassword("short", "token_123")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthError.WeakPassword)
    }

    @Test
    fun resetPassword_success_transitionsToSignedOut() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        repo.sendPasswordReset("athlete@sprint.org")
        val flow = fakeSessionStore.authFlows.read()!!
        repo.handleAuthCallback("${flow.redirectUrl}&code=valid_code")
        val result = repo.resetPassword("NewSecurePassword123!", "recovery_token_abc")
        assertTrue(result.isSuccess)
        assertTrue(repo.authState.value is AuthState.SignedOut)
    }

    @Test
    fun signOut_clearsSessionAndScope_transitionsToSignedOut() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref1", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeCoordinator.switchToAccount("u1")

        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        repo.signOut()
        assertTrue(repo.authState.value is AuthState.SignedOut)
        assertNull(fakeSessionStore.getSession())
        assertNull(fakeCoordinator.activeUserId.value)
    }

    @Test
    fun completeOnboarding_updatesProfileAndTransitionsToReady() = runTest(testDispatcher) {
        fakeService.isConfigured = true
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref1", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete", onboardingCompleted = false)

        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        assertTrue(repo.authState.value is AuthState.OnboardingRequired)

        val initialProfile = (repo.authState.value as AuthState.OnboardingRequired).profile
        val result = repo.completeOnboarding(initialProfile)
        assertTrue(result.isSuccess)
        val state = repo.authState.value
        assertTrue(state is AuthState.Ready)
        assertTrue((state as AuthState.Ready).profile.onboardingCompleted)
    }
    @Test fun delayedProfileCallbackCannotRestoreSignedOutState() = runTest(testDispatcher) {
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
        val delayedService = object : SupabaseAuthService by fakeService {
            override suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> {
                entered.complete(Unit); release.await()
                return Result.success(UserProfile(userId, onboardingCompleted = true))
            }
        }
        fakeSessionStore.saveSession(AuthSession("u1", "a@example.test", "token", "refresh", System.currentTimeMillis()/1000+3600))
        val repo = AuthRepository(delayedService, fakeSessionStore, fakeCoordinator, this, testDispatcher)
        testScheduler.runCurrent(); entered.await()
        val out = launch { repo.signOut() }
        testScheduler.runCurrent()
        assertTrue(repo.authState.value is AuthState.SignedOut)
        assertNull(fakeCoordinator.activeUserId.value)
        release.complete(Unit); testScheduler.advanceUntilIdle(); out.join()
        assertTrue(repo.authState.value is AuthState.SignedOut)
        assertNull(fakeSessionStore.getSession())
    }

    @Test
    fun refreshActiveSession_concurrentCallers_executesSingleFlight() = runTest(testDispatcher) {
        var refreshCallCount = 0
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref1", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete", onboardingCompleted = true)

        val countingService = object : SupabaseAuthService by fakeService {
            override suspend fun refreshToken(refreshToken: String): Result<AuthSession> {
                refreshCallCount++
                kotlinx.coroutines.delay(50)
                return Result.success(AuthSession("u1", "athlete@sprint.org", "tok_refreshed_$refreshCallCount", "ref_new", System.currentTimeMillis() / 1000 + 7200))
            }
        }

        val repo = AuthRepository(countingService, fakeSessionStore, fakeCoordinator, this, testDispatcher)
        testScheduler.advanceUntilIdle()
        assertTrue(repo.authState.value is AuthState.Ready)

        val caller1 = async { repo.refreshActiveSession(force = true) }
        val caller2 = async { repo.refreshActiveSession(force = true) }
        val caller3 = async { repo.refreshActiveSession(force = true) }

        testScheduler.advanceUntilIdle()

        val res1 = caller1.await().getOrThrow()
        val res2 = caller2.await().getOrThrow()
        val res3 = caller3.await().getOrThrow()

        // Single-flight ensures only 1 remote network call was made
        assertEquals(1, refreshCallCount)
        assertEquals(res1.accessToken, res2.accessToken)
        assertEquals(res2.accessToken, res3.accessToken)
        assertEquals("tok_refreshed_1", res1.accessToken)

        // Session store and authState are updated
        assertEquals("tok_refreshed_1", fakeSessionStore.getSession()?.accessToken)
        assertEquals("tok_refreshed_1", (repo.authState.value as AuthState.Ready).session.accessToken)
    }

    @Test
    fun refreshActiveSession_revokedToken_triggersSignOut() = runTest(testDispatcher) {
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref_revoked", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete", onboardingCompleted = true)
        fakeService.failRefreshToken = true

        val repo = createRepository()
        testScheduler.advanceUntilIdle()
        assertTrue(repo.authState.value is AuthState.Ready)

        val res = repo.refreshActiveSession(force = true)
        testScheduler.advanceUntilIdle()

        assertTrue(res.isFailure)
        assertTrue(repo.authState.value is AuthState.SignedOut)
        assertNull(fakeSessionStore.getSession())
    }

    @Test
    fun refreshActiveSession_notExpired_returnsCachedSessionUnlessForced() = runTest(testDispatcher) {
        var refreshCallCount = 0
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref1", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete", onboardingCompleted = true)

        val countingService = object : SupabaseAuthService by fakeService {
            override suspend fun refreshToken(refreshToken: String): Result<AuthSession> {
                refreshCallCount++
                return Result.success(AuthSession("u1", "athlete@sprint.org", "tok_refreshed", "ref_new", System.currentTimeMillis() / 1000 + 7200))
            }
        }

        val repo = AuthRepository(countingService, fakeSessionStore, fakeCoordinator, this, testDispatcher)
        testScheduler.advanceUntilIdle()

        // Not forced and not expired: no network call
        val unforced = repo.refreshActiveSession(force = false).getOrThrow()
        assertEquals("tok1", unforced.accessToken)
        assertEquals(0, refreshCallCount)

        // Forced: makes network call
        val forced = repo.refreshActiveSession(force = true).getOrThrow()
        assertEquals("tok_refreshed", forced.accessToken)
        assertEquals(1, refreshCallCount)
    }

    @Test
    fun refreshActiveSession_signOutDuringRefresh_rejectsStaleSessionUpdate() = runTest(testDispatcher) {
        val session = AuthSession("u1", "athlete@sprint.org", "tok1", "ref1", System.currentTimeMillis() / 1000 + 3600)
        fakeSessionStore.saveSession(session)
        fakeService.profiles["u1"] = UserProfile("u1", "Athlete", onboardingCompleted = true)

        val delayedService = object : SupabaseAuthService by fakeService {
            override suspend fun refreshToken(refreshToken: String): Result<AuthSession> {
                fakeSessionStore.clearSession()
                fakeCoordinator.signOut()
                return Result.success(AuthSession("u1", "athlete@sprint.org", "tok_stale", "ref_stale", System.currentTimeMillis() / 1000 + 7200))
            }
        }

        val repo = AuthRepository(delayedService, fakeSessionStore, fakeCoordinator, this, testDispatcher)
        testScheduler.advanceUntilIdle()

        val refreshJob = async { repo.refreshActiveSession(force = true) }
        testScheduler.advanceUntilIdle()

        val result = refreshJob.await()
        assertTrue(result.isFailure)
        assertNull(fakeSessionStore.getSession())
    }

    @Test
    fun resendConfirmationEmail_validEmail_succeeds() = runTest(testDispatcher) {
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        fakeService.registrationRequireEmailVerification = true
        repo.register("athlete@sprint.org", "ValidPassword123!")
        val result = repo.resendConfirmationEmail("athlete@sprint.org")
        assertTrue(result.isSuccess)
        assertEquals("athlete@sprint.org", fakeService.lastResentEmail)
    }

    @Test
    fun resendConfirmationEmail_invalidEmail_fails() = runTest(testDispatcher) {
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.resendConfirmationEmail("not-an-email")
        assertTrue(result.isFailure)
        assertNull(fakeService.lastResentEmail)
    }

    @Test
    fun pkceConfirmation_restoresSessionAndInitializesScope() = runTest(testDispatcher) {
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        fakeService.registrationRequireEmailVerification = true
        repo.register("confirmed_athlete@sprint.org", "ValidPassword123!")
        val flow = fakeSessionStore.authFlows.read()!!
        val result = repo.handleAuthCallback("${flow.redirectUrl}&code=valid_code")
        assertTrue(result.isSuccess)
        val session = result.getOrThrow()
        assertEquals("confirmed_user_1", session.userId)
        assertEquals("confirmed_athlete@sprint.org", session.email)
        assertEquals("confirmed_user_1", fakeCoordinator.activeUserId.value)
        assertEquals(session, fakeSessionStore.getSession())
    }

    @Test
    fun handleEmailConfirmationCallback_invalidToken_failsSafely() = runTest(testDispatcher) {
        fakeService.failGetUser = true
        val repo = createRepository()
        testScheduler.advanceUntilIdle()

        val result = repo.handleAuthCallback("sprint://auth/callback#access_token=bad_token&refresh_token=bad_refresh&type=signup")
        assertTrue(result.isFailure)
        assertNull(fakeSessionStore.getSession())
        assertNull(fakeCoordinator.activeUserId.value)
    }
}

open class FakeAccountScopeCoordinator(
    var customProfileRepo: AccountProfileRepository? = InMemoryAccountProfileRepository()
) : AccountScopeCoordinator() {
    override val activeProfileRepository get() = if (activeUserId.value != null) customProfileRepo else null
    override fun switchToAccount(userId: String, authorization: () -> Boolean) {
        check(authorization())
        _activeUserId.value = userId
    }

    override fun signOut() {
        _activeUserId.value = null
    }
}

class FakeSupabaseAuthService : SupabaseAuthService {
    override var isConfigured: Boolean = true
    var failRefreshToken: Boolean = false
    var registrationRequireEmailVerification: Boolean = false
    var loginError: AuthError? = null
    var lastPasswordResetEmail: String? = null
    val profiles = mutableMapOf<String, UserProfile>()

    var flow: PendingAuthFlow? = null
    var exchangeCount = 0
    var exchangeBarrier: (suspend () -> Unit)? = null
    override suspend fun registerPkce(email: String, password: String, flow: PendingAuthFlow): Result<AuthRegistrationResult> {
        this.flow = flow
        return register(email, password)
    }
    override suspend fun recoverPkce(email: String, flow: PendingAuthFlow): Result<Unit> {
        this.flow = flow
        return sendPasswordReset(email)
    }
    override suspend fun resendPkce(email: String, flow: PendingAuthFlow) = resendConfirmationEmail(email)
    override suspend fun exchangeCode(code: String, verifier: String): Result<AuthSession> {
        exchangeCount++
        exchangeBarrier?.invoke()
        val flow = this.flow ?: return Result.failure(IllegalStateException("Missing flow"))
        if (code != "valid_code" || verifier != flow.verifier) return Result.failure(IllegalStateException("Invalid code/verifier"))
        return Result.success(AuthSession(if (flow.kind == AuthFlowKind.SIGNUP) "confirmed_user_1" else flow.ownerId ?: "recovery_user",
            flow.email, if (flow.kind == AuthFlowKind.RECOVERY) "recovery_token_abc" else "confirm_access_token",
            "synthetic_refresh", System.currentTimeMillis() / 1000 + 3600))
    }

    override suspend fun register(email: String, password: String): Result<AuthRegistrationResult> {
        return if (registrationRequireEmailVerification) {
            Result.success(AuthRegistrationResult(session = null, isVerificationRequired = true, email = email))
        } else {
            val session = AuthSession("user_${email.hashCode()}", email, "access_token_mock", "refresh_token_mock", (System.currentTimeMillis() / 1000) + 3600)
            Result.success(AuthRegistrationResult(session = session, isVerificationRequired = false, email = email))
        }
    }

    override suspend fun login(email: String, password: String): Result<AuthSession> {
        val err = loginError
        if (err != null) return Result.failure(err)
        val userId = if (email.startsWith("u_login")) "u_login" else "user_${email.hashCode()}"
        return Result.success(AuthSession(userId, email, "access_token_mock", "refresh_token_mock", (System.currentTimeMillis() / 1000) + 3600))
    }

    override suspend fun loginWithGoogleIdToken(idToken: String, nonce: String?): Result<AuthSession> {
        return Result.success(AuthSession("google_user_1", "google_athlete@sprint.org", "access_tok_google", "refresh_tok_google", (System.currentTimeMillis() / 1000) + 3600))
    }

    override suspend fun refreshToken(refreshToken: String): Result<AuthSession> {
        if (failRefreshToken) return Result.failure(AuthError.RefreshRejected())
        return Result.success(AuthSession("u1", "athlete@sprint.org", "refreshed_tok_$refreshToken", "new_refresh", (System.currentTimeMillis() / 1000) + 3600))
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        lastPasswordResetEmail = email
        return Result.success(Unit)
    }

    var lastResentEmail: String? = null
    override suspend fun resendConfirmationEmail(email: String): Result<Unit> {
        lastResentEmail = email
        return Result.success(Unit)
    }

    var mockUserJson = org.json.JSONObject().apply {
        put("id", "confirmed_user_1")
        put("email", "confirmed_athlete@sprint.org")
    }
    var failGetUser: Boolean = false
    override suspend fun getUser(accessToken: String): Result<org.json.JSONObject> {
        if (failGetUser) return Result.failure(AuthError.InvalidCredentials("Invalid token"))
        return Result.success(mockUserJson)
    }

    override suspend fun resetPassword(newPassword: String, accessToken: String): Result<Unit> {
        return Result.success(Unit)
    }

    override suspend fun signOut(accessToken: String): Result<Unit> {
        return Result.success(Unit)
    }

    override suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> {
        return Result.success(profiles[userId])
    }

    override suspend fun updateProfile(profile: UserProfile, accessToken: String): Result<UserProfile> {
        profiles[profile.id] = profile
        return Result.success(profile)
    }
}

