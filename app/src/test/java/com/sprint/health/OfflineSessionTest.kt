package com.sprint.health

import com.sprint.health.data.auth.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineSessionTest {
    private val clock = 1_800_000_000_000L
    private val expired = AuthSession("a", "a@example.test", "old", "refresh", clock / 1000 - 1)
    private val renewed = expired.copy(accessToken = "renewed", expiresAtEpochSeconds = clock / 1000 + 100)
    private val memory = InMemorySessionStore()
    private var failSave = false
    private var failRead = false
    private val store = object : SessionStore by memory {
        override fun saveSession(session: AuthSession) {
            if (failSave) throw SessionStorageException(SessionStorageOperation.SAVE)
            memory.saveSession(session)
        }
        override fun getSession(): AuthSession? {
            if (failRead) throw SessionStorageException(SessionStorageOperation.READ)
            return memory.getSession()
        }
    }
    private val coordinator = FakeAccountScopeCoordinator()
    private var refresh: suspend () -> Result<AuthSession> = { Result.failure(AuthError.NetworkUnavailable()) }
    private var profileRequests = 0
    private val transport = object : SupabaseAuthService by FakeSupabaseAuthService() {
        override suspend fun refreshToken(refreshToken: String) = refresh()
        override suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> {
            profileRequests++
            return Result.success(null)
        }
    }

    private suspend fun TestScope.open(): AuthRepository {
        val auth = AuthRepository(transport, store, coordinator, this, StandardTestDispatcher(testScheduler), { clock })
        runCurrent()
        return auth
    }

    @Test fun temporaryFailuresRestoreCachedProfileWithoutSendingExpiredToken() = runTest {
        val cached = UserProfile("a", "Local athlete", onboardingCompleted = true)
        val profile = coordinator.customProfileRepo!!
        profile.saveProfile(cached)
        for (failure in listOf(AuthError.NetworkUnavailable(), SocketTimeoutException(), AuthError.RateLimited(), AuthError.Unknown("HTTP 503"), AuthError.Unknown("HTTP 403"))) {
            memory.saveSession(expired)
            refresh = { Result.failure(failure) }
            val auth = open()
            val state = auth.authState.value as AuthState.Ready
            assertEquals(cached, state.profile)
            assertFalse(state.remoteAvailable)
            assertEquals("a", coordinator.activeUserId.value)
            assertEquals(expired, memory.getSession())
            assertTrue(auth.refreshActiveSession().isFailure)
            assertEquals(0, profileRequests)
        }
    }

    @Test fun connectivityRecoveryAndOfflineLogoutPreserveOrdering() = runTest {
        memory.saveSession(expired)
        val auth = open()
        refresh = { Result.success(renewed) }
        assertEquals(renewed, auth.refreshActiveSession().getOrThrow())
        assertTrue((auth.authState.value as AuthState.OnboardingRequired).remoteAvailable)
        assertEquals(renewed, memory.getSession())
        refresh = { Result.failure(AuthError.NetworkUnavailable()) }
        assertTrue(auth.refreshActiveSession(force = true).isFailure)
        auth.signOut()
        assertEquals(AuthState.SignedOut, open().authState.value)
        assertNull(memory.getSession())
        assertNull(coordinator.activeUserId.value)
    }

    @Test fun failedReplacementSaveCannotRestorePreviousAccount() = runTest {
        memory.saveSession(renewed)
        val auth = open()
        failSave = true
        assertTrue(auth.login("b@example.test", "SyntheticPassword123!").exceptionOrNull() is AuthError.StorageUnavailable)
        assertTrue(auth.authState.value is AuthState.RecoverableError)
        assertNull(coordinator.activeUserId.value)
        assertNull(memory.getSession())
        assertEquals(AuthState.SignedOut, open().authState.value)
    }

    @Test fun failedRefreshSaveKeepsLastDurableAccountLocalOnly() = runTest {
        memory.saveSession(expired)
        refresh = { Result.success(renewed) }
        failSave = true
        val auth = open()
        assertFalse((auth.authState.value as AuthState.OnboardingRequired).remoteAvailable)
        assertTrue(auth.refreshActiveSession().exceptionOrNull() is AuthError.StorageUnavailable)
        assertEquals(expired, memory.getSession())
        assertEquals("a", coordinator.activeUserId.value)
    }

    @Test fun unreadableStoreDoesNotActivateAccountOrConsumePendingFlow() = runTest {
        memory.saveSession(renewed)
        val pending = PendingAuthFlow.create(AuthFlowKind.RECOVERY, expired.email, expired.userId, clock)
        memory.authFlows.save(pending)
        failRead = true
        val auth = open()
        assertTrue((auth.authState.value as AuthState.RecoverableError).error is AuthError.StorageUnavailable)
        assertNull(coordinator.activeUserId.value)
        assertSame(pending, memory.authFlows.read())
        assertEquals(renewed, memory.getSession())
    }

    @Test fun lateAuthoritativeRejectionCannotClearReplacementIdentity() = runTest {
        memory.saveSession(renewed)
        val auth = open()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        refresh = {
            entered.complete(Unit)
            release.await()
            Result.failure(AuthError.RefreshRejected())
        }
        val old = async { auth.refreshActiveSession(force = true) }
        entered.await()
        val replacement = auth.login("b@example.test", "SyntheticPassword123!").getOrThrow()
        release.complete(Unit)
        assertTrue(old.await().isFailure)
        assertEquals(replacement, memory.getSession())
        assertEquals(replacement.userId, coordinator.activeUserId.value)
    }
    @Test fun lateSuccessfulRefreshCannotResurrectExplicitSignOut() = runTest {
        memory.saveSession(renewed)
        val auth = open()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        refresh = {
            entered.complete(Unit)
            release.await()
            Result.success(renewed.copy(accessToken = "late"))
        }
        val old = async { auth.refreshActiveSession(force = true) }
        entered.await()
        auth.signOut()
        release.complete(Unit)
        assertTrue(old.await().isFailure)
        assertNull(memory.getSession())
        assertEquals(AuthState.SignedOut, open().authState.value)
    }

}
