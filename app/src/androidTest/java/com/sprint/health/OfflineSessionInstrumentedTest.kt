package com.sprint.health

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.*
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.sync.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OfflineSessionInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val owner = "offline_test_${UUID.randomUUID()}"
    private val alias = "key_$owner"
    private val prefs = context.getSharedPreferences(owner, Context.MODE_PRIVATE)
    private val flows = context.getSharedPreferences("${owner}_flows", Context.MODE_PRIVATE)
    private val job = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var networkCalls = 0
    private var offline = true
    private val expired = AuthSession(owner, "offline@example.test", "expired", "refresh", System.currentTimeMillis() / 1000 - 90)
    private val renewed = expired.copy(accessToken = "renewed", expiresAtEpochSeconds = System.currentTimeMillis() / 1000 + 3600)
    private val auth = object : SupabaseAuthService by RealSupabaseAuthService(SupabaseConfig.Unconfigured) {
        override val isConfigured = true
        override suspend fun refreshToken(refreshToken: String) =
            if (offline) Result.failure(AuthError.NetworkUnavailable()) else Result.success(renewed)
        override suspend fun signOut(accessToken: String) = Result.success(Unit)
    }
    private val sync = object : SupabaseSyncService {
        override val isConfigured = true
        override suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray> {
            assertEquals(renewed.accessToken, accessToken)
            networkCalls++
            return Result.success(JSONArray(records))
        }
        override suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String): Result<JSONArray> {
            assertEquals(owner, userId)
            assertEquals(renewed.accessToken, accessToken)
            networkCalls++
            return Result.success(JSONArray())
        }
        override suspend fun deleteUserAccount(accessToken: String) = error("Unexpected deletion")
    }
    private val coordinator = AccountScopeCoordinator(context, sync)
    private fun store() = EncryptedSessionStore(context, alias, owner)
    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private suspend fun open(store: SessionStore = store()): AuthRepository = AuthRepository(auth, store, coordinator, job).also {
        withTimeout(10_000) { it.authState.first { state -> state != AuthState.Initializing } }
    }

    @After fun cleanup() {
        runBlocking {
            job.cancel()
            val lease = coordinator.currentScope()?.lease
            coordinator.signOut()
            lease?.closed?.await()
            SprintDatabase.closeAccount(owner)
            context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(owner)}.db")
            context.deleteSharedPreferences(owner)
            context.deleteSharedPreferences("${owner}_flows")
            keys().deleteEntry(alias)
        }
    }

    @Test fun durableOfflineStartupOwnsRoomWritesAndSyncFirstRefreshes() = runBlocking {
        store().saveSession(expired)
        val repo = open()
        val account = coordinator.requireScope(owner)
        assertEquals("sprint_health_user_${SprintDatabase.hashAccountId(owner)}.db", account.database.openHelper.databaseName)
        account.profile.setSyncEnabled(true)
        account.bodyWeight.addRecord(72950).getOrThrow()
        assertEquals(72950, account.bodyWeight.getLatestRecord()?.weightGrams)
        assertTrue(account.sync.syncAll(owner, expired.accessToken) is SyncResult.Failure)
        assertEquals(0, networkCalls)
        assertEquals(expired, store().getSession())

        offline = false
        assertTrue(account.sync.syncAll(owner, expired.accessToken) is SyncResult.Success)
        assertTrue(networkCalls > 0)
        assertEquals(renewed, store().getSession())

        offline = true
        assertTrue(repo.refreshActiveSession(force = true).isFailure)
        repo.signOut()
        assertEquals(AuthState.SignedOut, open().authState.value)
        assertNull(store().getSession())
        assertTrue(runCatching { account.lease.requireActive() }.isFailure)
    }

    @Test fun corruptedSessionFailsClosedAndPreservesIndependentPendingFlow() = runBlocking {
        store().saveSession(expired)
        val flow = PendingAuthFlow.create(AuthFlowKind.RECOVERY, expired.email, owner, System.currentTimeMillis())
        store().authFlows.save(flow)
        assertTrue(prefs.edit().putString("auth_payload", "corrupt").commit())
        val repo = open()
        assertTrue((repo.authState.value as AuthState.RecoverableError).error is AuthError.StorageUnavailable)
        assertNull(coordinator.currentScope())
        assertEquals(flow.id, store().authFlows.read()?.id)
        assertTrue(prefs.contains("auth_payload"))
    }

    @Test fun missingKeystoreKeyNeverRegeneratesOverCiphertext() {
        store().saveSession(expired)
        keys().deleteEntry(alias)
        val error = runCatching { store().getSession() }.exceptionOrNull() as SessionStorageException
        assertEquals(SessionStorageOperation.READ, error.operation)
        assertTrue(runCatching { store().saveSession(renewed) }.exceptionOrNull() is SessionStorageException)
        assertFalse(keys().containsAlias(alias))
        assertTrue(prefs.contains("auth_payload"))
    }

    @Test fun failedCommitRestoresPreviousSessionInProcess() {
        store().saveSession(expired)
        val failing = object : SharedPreferences by prefs {
            override fun edit(): SharedPreferences.Editor {
                val delegate = prefs.edit()
                return object : SharedPreferences.Editor by delegate {
                    override fun putString(key: String, value: String?): SharedPreferences.Editor {
                        delegate.putString(key, value)
                        return this
                    }
                    override fun commit(): Boolean {
                        // Apply to process memory, as Android does before discovering disk failure.
                        delegate.apply()
                        return false
                    }
                }
            }
        }
        val result = runCatching { EncryptedSessionStore(failing, flows, alias).saveSession(renewed) }
        assertEquals(SessionStorageOperation.SAVE, (result.exceptionOrNull() as SessionStorageException).operation)
        assertEquals(expired, store().getSession())
    }
}
