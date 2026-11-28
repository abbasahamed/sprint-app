package com.sprint.health

import com.sprint.health.data.account.AccountProfileRepository
import com.sprint.health.data.account.SharedPreferencesAccountProfileRepository
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.data.auth.OnboardingDraft
import com.sprint.health.data.auth.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class AccountProfileRepositoryTest {

    @Test
    fun hashAccountId_isDeterministicAndSha256() {
        val userId = "user_test_uuid_abc_123"
        val hash1 = SharedPreferencesAccountProfileRepository.hashAccountId(userId)
        val hash2 = SharedPreferencesAccountProfileRepository.hashAccountId(userId)

        assertEquals(hash1, hash2)
        assertEquals(64, hash1.length)
        assertTrue(hash1.matches(Regex("^[0-9a-f]{64}$")))
    }

    @Test
    fun hashAccountId_differsBetweenUsers() {
        val userA = "user_alpha_uuid"
        val userB = "user_beta_uuid"

        val hashA = SharedPreferencesAccountProfileRepository.hashAccountId(userA)
        val hashB = SharedPreferencesAccountProfileRepository.hashAccountId(userB)

        assertNotEquals(hashA, hashB)
    }

    @Test
    fun inMemoryAccountProfileRepository_profileLifecycle() = runTest {
        val repo = InMemoryAccountProfileRepository()
        assertNull(repo.getProfile())
        assertNull(repo.profile.value)

        val profile = UserProfile(
            id = "user_1",
            displayName = "Alex Athlete",
            dateOfBirth = "1995-06-15",
            heightMm = 1800,
            preferredUnits = "METRIC",
            fitnessGoals = listOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE),
            weeklyWorkoutTarget = 4,
            onboardingCompleted = true,
            recordVersion = 1
        )

        val saveResult = repo.saveProfile(profile)
        assertTrue(saveResult.isSuccess)
        assertEquals(profile, repo.getProfile())
        assertEquals(profile, repo.profile.value)

        repo.clearProfile()
        assertNull(repo.getProfile())
        assertNull(repo.profile.value)
    }

    @Test
    fun inMemoryAccountProfileRepository_draftLifecycle() {
        val repo = InMemoryAccountProfileRepository()
        assertNull(repo.getDraft())

        val draft = OnboardingDraft(
            step = 3,
            displayName = "Draft Athlete",
            dateOfBirth = "2000-01-01",
            heightMm = 1750,
            weightGrams = 72000,
            preferredUnits = "METRIC",
            fitnessGoals = listOf(FitnessGoalIds.STAY_ACTIVE),
            stepGoal = 12000L,
            hydrationGoalMl = 3000,
            weeklyWorkoutTarget = 5,
            activitySource = "HEALTH_CONNECT"
        )

        repo.saveDraft(draft)
        assertEquals(draft, repo.getDraft())

        repo.clearDraft()
        assertNull(repo.getDraft())
    }

    @Test
    fun accountIsolation_multipleRepositoriesNeverLeakData() = runTest {
        val repoUserA = InMemoryAccountProfileRepository()
        val repoUserB = InMemoryAccountProfileRepository()

        val profileA = UserProfile(
            id = "user_a",
            displayName = "User A",
            fitnessGoals = listOf(FitnessGoalIds.BUILD_STRENGTH),
            weeklyWorkoutTarget = 3
        )
        val draftA = OnboardingDraft(step = 2, displayName = "Draft A")

        repoUserA.saveProfile(profileA)
        repoUserA.saveDraft(draftA)

        // User B must still be empty
        assertNull(repoUserB.getProfile())
        assertNull(repoUserB.profile.value)
        assertNull(repoUserB.getDraft())

        val profileB = UserProfile(
            id = "user_b",
            displayName = "User B",
            fitnessGoals = listOf(FitnessGoalIds.BUILD_HABITS),
            weeklyWorkoutTarget = 5
        )
        repoUserB.saveProfile(profileB)

        assertEquals("User A", repoUserA.getProfile()?.displayName)
        assertEquals("User B", repoUserB.getProfile()?.displayName)
        assertEquals(3, repoUserA.getProfile()?.weeklyWorkoutTarget)
        assertEquals(5, repoUserB.getProfile()?.weeklyWorkoutTarget)
        assertNotNull(repoUserA.getDraft())
        assertNull(repoUserB.getDraft())
    }
}

class InMemoryAccountProfileRepository : AccountProfileRepository {
    private val _profile = MutableStateFlow<UserProfile?>(null)
    override val profile: StateFlow<UserProfile?> = _profile.asStateFlow()
    private var draft: OnboardingDraft? = null
    private var pendingSeq = 0L
    private var ackSeq = 0L
    private var syncedVersion = 0
    private var verifiedBase: UserProfile? = null

    override suspend fun getProfile(): UserProfile? = _profile.value

    override suspend fun saveProfile(profile: UserProfile): Result<Unit> {
        _profile.value = profile
        return Result.success(Unit)
    }

    override suspend fun savePendingProfile(profile: UserProfile): Result<com.sprint.health.data.account.PendingProfileMutation> {
        val baseVersion = if (syncedVersion > 0) syncedVersion else 1
        val nextSeq = maxOf(pendingSeq, ackSeq) + 1L
        val normalized = profile.copy(recordVersion = baseVersion)
        _profile.value = normalized
        pendingSeq = nextSeq
        syncedVersion = baseVersion
        return Result.success(com.sprint.health.data.account.PendingProfileMutation(normalized, nextSeq, baseVersion))
    }

    override suspend fun getPendingProfileMutation(): com.sprint.health.data.account.PendingProfileMutation? {
        if (pendingSeq <= ackSeq) return null
        val current = _profile.value ?: return null
        return com.sprint.health.data.account.PendingProfileMutation(current, pendingSeq, syncedVersion.coerceAtLeast(1))
    }

    override suspend fun acknowledgePendingProfile(sequence: Long, serverProfile: UserProfile): Result<UserProfile> {
        val newSynced = maxOf(syncedVersion, serverProfile.recordVersion)
        verifiedBase = serverProfile
        ackSeq = maxOf(ackSeq, sequence)
        syncedVersion = newSynced
        return if (pendingSeq <= sequence) {
            _profile.value = serverProfile
            Result.success(serverProfile)
        } else {
            val current = _profile.value ?: serverProfile
            val preserved = current.copy(
                onboardingCompleted = current.onboardingCompleted || serverProfile.onboardingCompleted,
                recordVersion = newSynced
            )
            _profile.value = preserved
            Result.success(preserved)
        }
    }

    override suspend fun reconcileRemoteProfile(remoteProfile: UserProfile): Result<UserProfile> {
        val current = _profile.value
        if (current != null && remoteProfile.recordVersion < syncedVersion) return Result.success(current)
        val merged = if (pendingSeq > ackSeq && current != null) {
            val base = verifiedBase
            if (base == null && syncedVersion != remoteProfile.recordVersion) return Result.success(current)
            if (base == null) current else com.sprint.health.data.account.mergeProfile(base, current, remoteProfile)
        } else remoteProfile
        syncedVersion = remoteProfile.recordVersion
        verifiedBase = remoteProfile
        _profile.value = merged
        return Result.success(merged)
    }

    override suspend fun clearProfile() {
        _profile.value = null
        pendingSeq = 0L
        ackSeq = 0L
        syncedVersion = 0
    }

    override fun getDraft(): OnboardingDraft? = draft

    override fun saveDraft(draft: OnboardingDraft) {
        this.draft = draft
    }

    override fun clearDraft() {
        this.draft = null
    }

    private var syncEnabled = false
    private var legacyAdopted = false

    override fun isSyncEnabled(): Boolean = syncEnabled
    override fun setSyncEnabled(enabled: Boolean) { syncEnabled = enabled }

    override fun isLegacyDataAdopted(): Boolean = legacyAdopted
    override fun setLegacyDataAdopted(adopted: Boolean) { legacyAdopted = adopted }
}
