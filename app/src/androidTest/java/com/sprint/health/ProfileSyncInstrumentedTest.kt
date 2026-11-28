package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.account.SharedPreferencesAccountProfileRepository
import com.sprint.health.data.auth.*
import com.sprint.health.data.privacy.DeletionJournal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ProfileSyncInstrumentedTest {

    @Test
    fun preCorrectionPendingProfileCannotBorrowARevisionWithoutProof() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "r6_legacy_${java.util.UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        try {
            check(prefs.edit().putString("key_profile_json",
                org.json.JSONObject().put("id", name).put("displayName", "Pending").put("recordVersion", 2).toString())
                .putLong("key_pending_seq", 3L).putInt("key_synced_version", 2).commit())
            val repo = SharedPreferencesAccountProfileRepository(prefs, prefs, name)
            val pending = checkNotNull(repo.getPendingProfileMutation())
            assertTrue(pending.requiresVerifiedBaseline)
            repo.reconcileRemoteProfile(UserProfile(name, "Remote", preferredUnits = "IMPERIAL", recordVersion = 2)).getOrThrow()
            assertEquals(pending, repo.getPendingProfileMutation())
            repo.reconcileRemoteProfile(pending.profile.copy(recordVersion = 3)).getOrThrow()
            assertNull(repo.getPendingProfileMutation())
        } finally { context.deleteSharedPreferences(name) }
    }

    @Test
    fun failedCommitCannotPublishPendingStateOrLoseAnExistingMutation() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "r6_commit_${java.util.UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        var fail = false
        val injected = object : android.content.SharedPreferences by prefs {
            override fun edit(): android.content.SharedPreferences.Editor {
                val edit = prefs.edit()
                return object : android.content.SharedPreferences.Editor by edit {
                    override fun commit(): Boolean {
                        val saved = edit.commit() // Android has already changed its process-local values.
                        if (fail) { fail = false; return false }
                        return saved
                    }
                }
            }
        }
        try {
            val repo = SharedPreferencesAccountProfileRepository(injected, prefs, name)
            val base = UserProfile(name, "Base")
            repo.reconcileRemoteProfile(base).getOrThrow()
            fail = true
            assertTrue(repo.savePendingProfile(base.copy(displayName = "Failed edit")).isFailure)
            assertEquals(base, repo.profile.value)
            assertNull(repo.getPendingProfileMutation())
            val saved = repo.savePendingProfile(base.copy(displayName = "Durable edit")).getOrThrow()
            fail = true
            assertTrue(repo.acknowledgePendingProfile(saved.sequence, saved.profile.copy(recordVersion = 2)).isFailure)
            val reopened = SharedPreferencesAccountProfileRepository(prefs, prefs, name)
            assertEquals(saved, reopened.getPendingProfileMutation())
        } finally { context.deleteSharedPreferences(name) }
    }

    @Test
    fun staleOrWrongOwnerAcknowledgmentCannotRegressProfileOrSequence() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "r6_ack_${java.util.UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        try {
            val repo = SharedPreferencesAccountProfileRepository(prefs, prefs, name)
            val base = UserProfile(name, "Base")
            repo.reconcileRemoteProfile(base).getOrThrow()
            val first = repo.savePendingProfile(base.copy(displayName = "First")).getOrThrow()
            val second = repo.savePendingProfile(base.copy(displayName = "Second")).getOrThrow()
            assertTrue(repo.acknowledgePendingProfile(second.sequence + 1, base.copy(recordVersion = 10)).isFailure)
            assertTrue(repo.acknowledgePendingProfile(second.sequence, base.copy(id = "wrong", recordVersion = 10)).isFailure)
            val committed = second.profile.copy(recordVersion = 3)
            repo.acknowledgePendingProfile(second.sequence, committed).getOrThrow()
            assertEquals(committed, repo.acknowledgePendingProfile(first.sequence, first.profile.copy(recordVersion = 2)).getOrThrow())
            assertEquals(committed, repo.reconcileRemoteProfile(base.copy(recordVersion = 2)).getOrThrow())
            assertNull(repo.getPendingProfileMutation())
        } finally { context.deleteSharedPreferences(name) }
    }

    @Test
    fun offlineOnboardingPersistsAcrossRealSharedPreferencesRestartAndRejectsStaleRemote() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val userId = "r6-inst-user-1"
        val hash = SharedPreferencesAccountProfileRepository.hashAccountId(userId)
        context.getSharedPreferences("sprint_profile_$hash", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("sprint_draft_$hash", Context.MODE_PRIVATE).edit().clear().commit()

        val repo1 = SharedPreferencesAccountProfileRepository(context, userId)
        val completed = UserProfile(
            id = userId,
            displayName = "Runner One",
            preferredUnits = "IMPERIAL",
            fitnessGoals = listOf("BUILD_STRENGTH"),
            weeklyWorkoutTarget = 4,
            onboardingCompleted = true,
            recordVersion = 2 // even if caller passed bumped version, baseRecordVersion stays 1
        )
        val pending = repo1.savePendingProfile(completed).getOrThrow()
        assertEquals(1, pending.baseRecordVersion)
        assertNotNull(repo1.getPendingProfileMutation())

        // Reconstruct repository from real Android SharedPreferences (simulating process restart)
        val repo2 = SharedPreferencesAccountProfileRepository(context, userId)
        val restoredPending = repo2.getPendingProfileMutation()
        assertNotNull(restoredPending)
        assertEquals("Runner One", restoredPending!!.profile.displayName)
        assertTrue(restoredPending.profile.onboardingCompleted)

        // Stale remote profile (onboardingCompleted = false, recordVersion = 1) must NOT overwrite
        val staleRemote = UserProfile(id = userId, displayName = "Old", onboardingCompleted = false, recordVersion = 1)
        val reconciled = repo2.reconcileRemoteProfile(staleRemote).getOrThrow()
        assertTrue(reconciled.onboardingCompleted)
        assertEquals("Runner One", reconciled.displayName)
        assertNotNull(repo2.getPendingProfileMutation())

        // Newer local edit survives older in-flight acknowledgment
        val seq1 = restoredPending.sequence
        val seq2 = repo2.savePendingProfile(completed.copy(displayName = "Runner Updated")).getOrThrow().sequence
        assertTrue(seq2 > seq1)
        val afterOldAck = repo2.acknowledgePendingProfile(seq1, completed.copy(recordVersion = 2)).getOrThrow()
        assertEquals("Runner Updated", afterOldAck.displayName)
        assertEquals(2, afterOldAck.recordVersion)
        assertNotNull(repo2.getPendingProfileMutation())

        // Clean up
        repo2.clearProfile()
    }

    @Test
    fun accountDeletionErasesPendingProfileAndBlocksReopening() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val userId = "r6-inst-del-user"
        val hash = SharedPreferencesAccountProfileRepository.hashAccountId(userId)
        context.getSharedPreferences("sprint_profile_$hash", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("sprint_account_erasure_v1", Context.MODE_PRIVATE).edit().remove(hash).commit()

        val sessionStore = EncryptedSessionStore(context, keyAlias = "R6TestAlias", prefName = "r6_test_session_prefs")
        sessionStore.clearSession()
        val session = AuthSession(
            userId = userId,
            email = "del@example.test",
            accessToken = "tok-del",
            refreshToken = "ref-del",
            expiresAtEpochSeconds = System.currentTimeMillis() / 1000L + 3600L
        )
        sessionStore.saveSession(session)

        val coordinator = AccountScopeCoordinator(context)
        val service = object : SupabaseAuthService {
            override val isConfigured = true
            override suspend fun register(email: String, password: String) = Result.failure<AuthRegistrationResult>(IllegalStateException())
            override suspend fun login(email: String, password: String) = Result.failure<AuthSession>(IllegalStateException())
            override suspend fun loginWithGoogleIdToken(idToken: String, nonce: String?) = Result.failure<AuthSession>(IllegalStateException())
            override suspend fun refreshToken(refreshToken: String) = Result.failure<AuthSession>(IllegalStateException())
            override suspend fun sendPasswordReset(email: String) = Result.success(Unit)
            override suspend fun resetPassword(newPassword: String, accessToken: String) = Result.success(Unit)
            override suspend fun resendConfirmationEmail(email: String) = Result.success(Unit)
            override suspend fun getUser(accessToken: String) = Result.failure<org.json.JSONObject>(IllegalStateException())
            override suspend fun signOut(accessToken: String) = Result.success(Unit)
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success<UserProfile?>(null)
            override suspend fun updateProfile(profile: UserProfile, accessToken: String) = Result.failure<UserProfile>(AuthError.NetworkUnavailable())
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        val auth = AuthRepository(service, sessionStore, coordinator, this, dispatcher)
        runCurrent()

        auth.completeOnboarding(UserProfile(userId, displayName = "ToDelete", onboardingCompleted = true))
        val profileRepo = SharedPreferencesAccountProfileRepository(context, userId)
        assertNotNull(profileRepo.getPendingProfileMutation())

        val delResult = auth.deleteAccountData(
            userId = userId,
            accessToken = "tok-del",
            remote = { /* remote deletion succeeds */ },
            local = {}
        )
        assertTrue(delResult.isSuccess)
        assertTrue(auth.authState.value is AuthState.SignedOut)

        // Pending profile is erased and DeletionJournal blocks reopening
        val afterDeleteRepo = SharedPreferencesAccountProfileRepository(context, userId)
        assertNull(afterDeleteRepo.getPendingProfileMutation())
        assertNull(afterDeleteRepo.getProfile())
        assertEquals(com.sprint.health.data.privacy.DeletionStage.COMPLETE, DeletionJournal(context).stage(userId))

        // Cleanup test erasure marker
        context.getSharedPreferences("sprint_account_erasure_v1", Context.MODE_PRIVATE).edit().remove(hash).commit()
        sessionStore.clearSession()
    }
}
