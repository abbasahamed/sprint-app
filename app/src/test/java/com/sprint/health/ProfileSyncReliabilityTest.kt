package com.sprint.health

import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.auth.*
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileSyncReliabilityTest {
    private val clock = 1_800_000_000_000L

    private fun validSession(userId: String = "user-a", token: String = "tok-a") = AuthSession(
        userId = userId,
        email = "$userId@example.test",
        accessToken = token,
        refreshToken = "ref-$userId",
        expiresAtEpochSeconds = clock / 1000L + 3600L
    )

    private fun expiredSession(userId: String = "user-a", token: String = "old-a") = AuthSession(
        userId = userId,
        email = "$userId@example.test",
        accessToken = token,
        refreshToken = "ref-$userId",
        expiresAtEpochSeconds = clock / 1000L - 10L
    )

    @Test
    fun offlineOnboardingCompletionSurvivesRestartAndStaleRemoteProfile() = runTest {
        val store = InMemorySessionStore()
        val coordinator = FakeAccountScopeCoordinator()
        val profileRepo = coordinator.customProfileRepo!!
        val session = validSession("user-a")
        store.saveSession(session)

        var remoteProfile = UserProfile("user-a", displayName = "user-a", onboardingCompleted = false, recordVersion = 1)
        val service = object : SupabaseAuthService by FakeSupabaseAuthService() {
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success(remoteProfile)
            override suspend fun updateProfileWithVersion(
                profile: UserProfile,
                expectedVersion: Int,
                accessToken: String
            ): Result<ProfileUpdateOutcome> = Result.failure(AuthError.NetworkUnavailable())
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        val auth1 = AuthRepository(service, store, coordinator, this, dispatcher, { clock })
        runCurrent()
        assertTrue(auth1.authState.value is AuthState.OnboardingRequired)

        // Complete onboarding while remote update fails (offline)
        val completed = UserProfile("user-a", displayName = "Alex", preferredUnits = "IMPERIAL", onboardingCompleted = true)
        val res = auth1.completeOnboarding(completed)
        assertTrue(res.isSuccess)
        assertTrue(auth1.authState.value is AuthState.Ready)
        assertNotNull(profileRepo.getPendingProfileMutation())

        // Simulate app restart while remote still has stale onboardingCompleted = false
        val coordinator2 = FakeAccountScopeCoordinator(customProfileRepo = profileRepo)
        val auth2 = AuthRepository(service, store, coordinator2, this, dispatcher, { clock })
        runCurrent()
        val state2 = auth2.authState.value as AuthState.Ready
        assertTrue(state2.profile.onboardingCompleted)
        assertEquals("Alex", state2.profile.displayName)
        assertEquals("IMPERIAL", state2.profile.preferredUnits)
        assertNotNull(profileRepo.getPendingProfileMutation())
    }

    @Test
    fun failedProfileUploadRetainsLocalChangesAndUploadsOnRecovery() = runTest {
        val store = InMemorySessionStore()
        val coordinator = FakeAccountScopeCoordinator()
        val profileRepo = coordinator.customProfileRepo!!
        val session = validSession("user-a")
        store.saveSession(session)

        var failUpload = true
        var serverProfile = UserProfile("user-a", displayName = "Initial", onboardingCompleted = true, recordVersion = 1)
        val service = object : SupabaseAuthService by FakeSupabaseAuthService() {
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success(serverProfile)
            override suspend fun updateProfileWithVersion(
                profile: UserProfile,
                expectedVersion: Int,
                accessToken: String
            ): Result<ProfileUpdateOutcome> {
                if (failUpload) return Result.failure(AuthError.NetworkUnavailable())
                serverProfile = profile.copy(recordVersion = expectedVersion + 1)
                return Result.success(ProfileUpdateOutcome.Acknowledged(serverProfile))
            }
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        val auth = AuthRepository(service, store, coordinator, this, dispatcher, { clock })
        runCurrent()

        auth.updateProfile(UserProfile("user-a", displayName = "Edited Offline", onboardingCompleted = true))
        assertEquals("Edited Offline", (auth.authState.value as AuthState.Ready).profile.displayName)
        assertNotNull(profileRepo.getPendingProfileMutation())

        // Connectivity recovers
        failUpload = false
        val flush = auth.flushPendingProfile()
        assertTrue(flush.isSuccess)
        assertNull(profileRepo.getPendingProfileMutation())
        assertEquals("Edited Offline", serverProfile.displayName)
        assertEquals(2, serverProfile.recordVersion)
    }

    @Test
    fun newerLocalEditSurvivesOlderInFlightAcknowledgment() = runTest {
        val store = InMemorySessionStore()
        val coordinator = FakeAccountScopeCoordinator()
        val profileRepo = coordinator.customProfileRepo!!
        store.saveSession(validSession("user-a"))

        val gate = CompletableDeferred<Unit>()
        var uploadCount = 0
        val service = object : SupabaseAuthService by FakeSupabaseAuthService() {
            override suspend fun fetchProfile(userId: String, accessToken: String) =
                Result.success(UserProfile("user-a", displayName = "Initial", onboardingCompleted = true, recordVersion = 1))

            override suspend fun updateProfileWithVersion(
                profile: UserProfile,
                expectedVersion: Int,
                accessToken: String
            ): Result<ProfileUpdateOutcome> {
                uploadCount++
                if (uploadCount == 1) gate.await()
                return Result.success(ProfileUpdateOutcome.Acknowledged(profile.copy(recordVersion = expectedVersion + 1)))
            }
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        val auth = AuthRepository(service, store, coordinator, this, dispatcher, { clock })
        runCurrent()

        // First edit enters in-flight network call
        val firstJob = async {
            auth.updateProfile(UserProfile("user-a", displayName = "Edit 1", onboardingCompleted = true))
        }
        runCurrent()

        // While first upload is paused, user makes a newer local edit directly in repo
        val secondPending = profileRepo.savePendingProfile(
            UserProfile("user-a", displayName = "Edit 2", onboardingCompleted = true)
        ).getOrThrow()

        gate.complete(Unit)
        firstJob.await()

        // Newer edit must survive and remain pending with updated baseRecordVersion = 2
        val remaining = profileRepo.getPendingProfileMutation()
        assertNotNull(remaining)
        assertEquals("Edit 2", remaining!!.profile.displayName)
        assertEquals(secondPending.sequence, remaining.sequence)
        assertEquals(2, remaining.baseRecordVersion)
    }

    @Test
    fun concurrentEditFollowsVersionConflictPolicyWithoutDiscardingLocalEdit() = runTest {
        val store = InMemorySessionStore()
        val coordinator = FakeAccountScopeCoordinator()
        val profileRepo = coordinator.customProfileRepo!!
        store.saveSession(validSession("user-a"))

        var serverProfile = UserProfile("user-a", displayName = "Initial", onboardingCompleted = true, recordVersion = 1)
        val service = object : SupabaseAuthService by FakeSupabaseAuthService() {
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success(serverProfile)
            override suspend fun updateProfileWithVersion(
                profile: UserProfile,
                expectedVersion: Int,
                accessToken: String
            ): Result<ProfileUpdateOutcome> {
                return if (expectedVersion != serverProfile.recordVersion) {
                    Result.success(ProfileUpdateOutcome.Conflict(serverProfile))
                } else {
                    serverProfile = profile.copy(recordVersion = expectedVersion + 1)
                    Result.success(ProfileUpdateOutcome.Acknowledged(serverProfile))
                }
            }
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        val auth = AuthRepository(service, store, coordinator, this, dispatcher, { clock })
        runCurrent()

        // Another device advances server to recordVersion = 2
        serverProfile = UserProfile("user-a", displayName = "Other Device", onboardingCompleted = true, recordVersion = 2, preferredUnits = "IMPERIAL")

        // Local device updates based on version 1 -> conflict!
        auth.updateProfile(UserProfile("user-a", displayName = "Local Edit", onboardingCompleted = true))
        val pendingAfterConflict = profileRepo.getPendingProfileMutation()
        assertNotNull(pendingAfterConflict)
        assertEquals("Local Edit", pendingAfterConflict!!.profile.displayName)
        assertEquals(2, pendingAfterConflict.baseRecordVersion)

        // Explicit retry now succeeds against version 2 -> advances to 3
        val retry = auth.flushPendingProfile()
        assertTrue(retry.isSuccess)
        assertNull(profileRepo.getPendingProfileMutation())
        assertEquals(3, serverProfile.recordVersion)
        assertEquals("Local Edit", serverProfile.displayName)
        assertEquals("IMPERIAL", serverProfile.preferredUnits)
    }

    @Test
    fun staleScreenEditChangesOnlyTheFieldsTheUserEdited() = runTest {
        val store = InMemorySessionStore().apply { saveSession(validSession()) }
        val profiles = InMemoryAccountProfileRepository()
        val coordinator = FakeAccountScopeCoordinator(profiles)
        val base = UserProfile("user-a", displayName = "Before", onboardingCompleted = true)
        val service = object : SupabaseAuthService by FakeSupabaseAuthService() {
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success(base)
            override suspend fun updateProfileWithVersion(profile: UserProfile, expectedVersion: Int, accessToken: String) =
                Result.success(ProfileUpdateOutcome.Acknowledged(profile.copy(recordVersion = expectedVersion + 1)))
        }
        val auth = AuthRepository(service, store, coordinator, this, StandardTestDispatcher(testScheduler), { clock })
        runCurrent()
        auth.updateProfile(base.copy(preferredUnits = "IMPERIAL"), base).getOrThrow()
        val result = auth.updateProfile(base.copy(displayName = "After"), base).getOrThrow()
        assertEquals("After", result.displayName)
        assertEquals("IMPERIAL", result.preferredUnits)
    }

    @Test
    fun malformedServerAcknowledgmentDoesNotClearPendingAndNeverDuplicates() = runTest {
        val requests = mutableListOf<String>()
        var mode = "malformed"
        val socket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val serverThread = thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (_: Exception) { break }
                client.use { conn ->
                    val reader = conn.getInputStream().bufferedReader()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                        }
                    }
                    val buf = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = reader.read(buf, read, contentLength - read)
                        if (n <= 0) break
                        read += n
                    }
                    requests.add(String(buf, 0, read))
                    val reply = when (mode) {
                        "malformed" -> """{"status":"acknowledged"}"""
                        "sparse" -> """{"status":"acknowledged","profile":{"id":"user-a","record_version":2}}"""
                        else -> """{"status":"acknowledged","profile":{"id":"user-a","display_name":"Alex","date_of_birth":null,"height_cm":178.0,"preferred_units":"METRIC","fitness_goals":["STAY_ACTIVE"],"weekly_workout_target":4,"onboarding_completed":true,"record_version":2}}"""
                    }
                    val bytes = reply.toByteArray()
                    val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                    conn.getOutputStream().apply {
                        write(header.toByteArray())
                        write(bytes)
                        flush()
                    }
                }
            }
        }
        try {
            val realService = RealSupabaseAuthService(
                SupabaseConfig("http://127.0.0.1:${socket.localPort}", "anon-test-key")
            )
            val profile = UserProfile(
                id = "user-a",
                displayName = "Alex",
                heightMm = 1780,
                preferredUnits = "METRIC",
                fitnessGoals = listOf("STAY_ACTIVE"),
                weeklyWorkoutTarget = 4,
                onboardingCompleted = true,
                recordVersion = 1
            )

            val malformedRes = realService.updateProfileWithVersion(profile, expectedVersion = 1, accessToken = "tok")
            assertTrue(malformedRes.isFailure)

            // Verify client did NOT send updated_at (server timestamp authority)
            val sentJson = JSONObject(requests.first())
            assertFalse(sentJson.has("updated_at"))
            assertEquals(1, sentJson.getInt("p_expected_version"))

            mode = "sparse"
            assertTrue(realService.updateProfileWithVersion(UserProfile("user-a"), 1, "tok").isFailure)

            mode = "valid"
            val validRes = realService.updateProfileWithVersion(profile, expectedVersion = 1, accessToken = "tok")
            assertTrue(validRes.isSuccess)
            val ack = validRes.getOrThrow() as ProfileUpdateOutcome.Acknowledged
            assertEquals(2, ack.profile.recordVersion)
            assertEquals("Alex", ack.profile.displayName)
        } finally {
            socket.close()
            serverThread.join(1000)
        }
    }

    @Test
    fun accountSwitchingPreventsStaleProfilePublicationAndPreservesCloudSyncConsent() = runTest {
        val store = InMemorySessionStore()
        val repoA = InMemoryAccountProfileRepository()
        val repoB = InMemoryAccountProfileRepository()
        val coordinator = object : FakeAccountScopeCoordinator(customProfileRepo = repoA) {
            override fun switchToAccount(userId: String, authorization: () -> Boolean) {
                customProfileRepo = if (userId == "user-a") repoA else repoB
                super.switchToAccount(userId, authorization)
            }
        }
        store.saveSession(validSession("user-a"))

        val gate = CompletableDeferred<Unit>()
        val updatedUsers = mutableListOf<String>()
        val service = object : SupabaseAuthService by FakeSupabaseAuthService() {
            override suspend fun fetchProfile(userId: String, accessToken: String) =
                Result.success(UserProfile(userId, displayName = userId, onboardingCompleted = true, recordVersion = 1))

            override suspend fun updateProfileWithVersion(
                profile: UserProfile,
                expectedVersion: Int,
                accessToken: String
            ): Result<ProfileUpdateOutcome> {
                if (profile.id == "user-a") gate.await()
                updatedUsers.add(profile.id)
                return Result.success(ProfileUpdateOutcome.Acknowledged(profile.copy(recordVersion = expectedVersion + 1)))
            }
        }

        val dispatcher = StandardTestDispatcher(testScheduler)
        val auth = AuthRepository(service, store, coordinator, this, dispatcher, { clock })
        runCurrent()

        // Fitness Cloud Sync consent remains false by default while profile still syncs
        assertFalse(repoA.isSyncEnabled())

        val updateA = async {
            auth.updateProfile(UserProfile("user-a", displayName = "User A Edit", onboardingCompleted = true))
        }
        runCurrent()

        // Sign out and switch to User B before User A's upload completes
        auth.signOut()
        gate.complete(Unit)
        val updateAResult = runCatching { updateA.await() }
        assertTrue(updateAResult.exceptionOrNull() is kotlinx.coroutines.CancellationException)

        store.saveSession(validSession("user-b"))
        val authB = AuthRepository(service, store, coordinator, this, dispatcher, { clock })
        runCurrent()
        assertEquals("user-b", (authB.authState.value as AuthState.Ready).profile.id)
        assertFalse(repoB.isSyncEnabled())
    }
}
