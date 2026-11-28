package com.sprint.health.data.account

import android.content.Context
import android.content.SharedPreferences
import com.sprint.health.data.auth.OnboardingDraft
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.data.auth.matchesProfileFields
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class PendingProfileMutation(
    val profile: UserProfile,
    val sequence: Long,
    val baseRecordVersion: Int,
    val requiresVerifiedBaseline: Boolean = false
)

interface AccountProfileRepository {
    val profile: StateFlow<UserProfile?>
    suspend fun getProfile(): UserProfile?
    suspend fun saveProfile(profile: UserProfile): Result<Unit>
    suspend fun savePendingProfile(profile: UserProfile): Result<PendingProfileMutation> =
        saveProfile(profile).map { PendingProfileMutation(profile, 1L, profile.recordVersion.coerceAtLeast(1)) }
    suspend fun getPendingProfileMutation(): PendingProfileMutation? = null
    suspend fun acknowledgePendingProfile(sequence: Long, serverProfile: UserProfile): Result<UserProfile> =
        saveProfile(serverProfile).map { serverProfile }
    suspend fun rebasePendingProfile(remoteProfile: UserProfile): Result<UserProfile?> =
        reconcileRemoteProfile(remoteProfile).map { it }
    suspend fun reconcileRemoteProfile(remoteProfile: UserProfile): Result<UserProfile> =
        saveProfile(remoteProfile).map { remoteProfile }
    suspend fun clearProfile()

    fun getDraft(): OnboardingDraft?
    fun saveDraft(draft: OnboardingDraft)
    fun clearDraft()

    fun isSyncEnabled(): Boolean
    fun setSyncEnabled(enabled: Boolean)

    fun isLegacyDataAdopted(): Boolean
    fun setLegacyDataAdopted(adopted: Boolean)
}

/** Three-way merge: preserve independent remote fields. The local change wins a same-field conflict. */
internal fun mergeProfile(base: UserProfile, local: UserProfile, remote: UserProfile): UserProfile {
    require(base.id == local.id && local.id == remote.id)
    fun <T> choose(previous: T, edited: T, incoming: T): T = if (edited != previous) edited else incoming
    return remote.copy(
        displayName = choose(base.displayName, local.displayName, remote.displayName),
        dateOfBirth = choose(base.dateOfBirth, local.dateOfBirth, remote.dateOfBirth),
        heightMm = choose(base.heightMm, local.heightMm, remote.heightMm),
        preferredUnits = choose(base.preferredUnits, local.preferredUnits, remote.preferredUnits),
        fitnessGoals = choose(base.fitnessGoals, local.fitnessGoals, remote.fitnessGoals),
        weeklyWorkoutTarget = choose(base.weeklyWorkoutTarget, local.weeklyWorkoutTarget, remote.weeklyWorkoutTarget),
        onboardingCompleted = local.onboardingCompleted || remote.onboardingCompleted
    )
}

class SharedPreferencesAccountProfileRepository internal constructor(
    private val profilePrefs: SharedPreferences,
    private val draftPrefs: SharedPreferences,
    private val userId: String
) : AccountProfileRepository {
    constructor(context: Context, userId: String) : this(
        context.applicationContext.getSharedPreferences("sprint_profile_${hashAccountId(userId)}", Context.MODE_PRIVATE),
        context.applicationContext.getSharedPreferences("sprint_draft_${hashAccountId(userId)}", Context.MODE_PRIVATE),
        userId
    )

    private val lock = profilePrefs
    private val _profile = MutableStateFlow<UserProfile?>(loadProfileFromPrefs())
    override val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private fun decodeProfileJson(jsonStr: String): UserProfile? = try {
        val obj = JSONObject(jsonStr)
        val goalsArray = obj.optJSONArray("fitnessGoals")
        val goals = if (goalsArray != null) {
            (0 until goalsArray.length()).map { goalsArray.getString(it) }
        } else emptyList()

        UserProfile(
            id = obj.getString("id"),
            displayName = if (!obj.isNull("displayName")) obj.optString("displayName").takeIf { it.isNotBlank() } else null,
            dateOfBirth = if (!obj.isNull("dateOfBirth")) obj.optString("dateOfBirth").takeIf { it.isNotBlank() } else null,
            heightMm = if (obj.has("heightMm") && !obj.isNull("heightMm")) obj.getInt("heightMm") else null,
            preferredUnits = obj.optString("preferredUnits", "METRIC"),
            fitnessGoals = goals,
            weeklyWorkoutTarget = if (obj.has("weeklyWorkoutTarget") && !obj.isNull("weeklyWorkoutTarget")) obj.getInt("weeklyWorkoutTarget") else null,
            onboardingCompleted = obj.optBoolean("onboardingCompleted", false),
            recordVersion = obj.optInt("recordVersion", 1)
        )
    } catch (e: Exception) {
        null
    }

    private fun encodeProfileJson(profile: UserProfile): JSONObject = JSONObject().apply {
        put("id", profile.id)
        if (profile.displayName != null) put("displayName", profile.displayName)
        if (profile.dateOfBirth != null) put("dateOfBirth", profile.dateOfBirth)
        if (profile.heightMm != null) put("heightMm", profile.heightMm)
        put("preferredUnits", profile.preferredUnits)
        val goalsArr = JSONArray()
        profile.fitnessGoals.forEach { goalsArr.put(it) }
        put("fitnessGoals", goalsArr)
        if (profile.weeklyWorkoutTarget != null) put("weeklyWorkoutTarget", profile.weeklyWorkoutTarget)
        put("onboardingCompleted", profile.onboardingCompleted)
        put("recordVersion", profile.recordVersion)
    }

    private fun loadProfileFromPrefs(): UserProfile? {
        val jsonStr = profilePrefs.getString(KEY_PROFILE_JSON, null) ?: return null
        return decodeProfileJson(jsonStr)?.takeIf { it.id == userId }
    }

    override suspend fun getProfile(): UserProfile? = synchronized(lock) { loadProfileFromPrefs() }

    // A false commit still changes Android's in-memory preference map. Restore that map before
    // releasing the same lock used by readers and other repository instances.
    @android.annotation.SuppressLint("ApplySharedPref")
    private fun persist(profile: UserProfile?, pending: Long, ack: Long, baseVersion: Int, base: UserProfile?,
                        baselineTrusted: Boolean = true) {
        require(profile == null || profile.id == userId)
        require(base == null || base.id == userId)
        val before = profilePrefs.all
        val editor = profilePrefs.edit()
        editor.putString(KEY_PROFILE_JSON, profile?.let { encodeProfileJson(it).toString() })
        editor.putLong(KEY_PENDING_SEQ, pending)
        editor.putLong(KEY_ACK_SEQ, ack)
        editor.putInt(KEY_SYNCED_VERSION, baseVersion)
        editor.putBoolean(KEY_BASELINE_TRUSTED, baselineTrusted)
        editor.putString(KEY_BASE_JSON, base?.let { encodeProfileJson(it).toString() })
        if (!editor.commit()) {
            val rollback = profilePrefs.edit()
            for (key in listOf(KEY_PROFILE_JSON, KEY_PENDING_SEQ, KEY_ACK_SEQ, KEY_SYNCED_VERSION, KEY_BASE_JSON, KEY_BASELINE_TRUSTED)) {
                when (val value = before[key]) {
                    is String -> rollback.putString(key, value)
                    is Long -> rollback.putLong(key, value)
                    is Int -> rollback.putInt(key, value)
                    is Boolean -> rollback.putBoolean(key, value)
                    else -> rollback.remove(key)
                }
            }
            rollback.commit()
            error("Could not persist profile state")
        }
        _profile.value = profile
    }

    private fun pending() = profilePrefs.getLong(KEY_PENDING_SEQ, 0L)
    private fun acknowledged() = profilePrefs.getLong(KEY_ACK_SEQ, 0L)
    private fun unverifiedLegacyPending() = pending() > acknowledged() &&
        !profilePrefs.getBoolean(KEY_BASELINE_TRUSTED, false)
    private fun baseVersion() = profilePrefs.getInt(KEY_SYNCED_VERSION, 0)
    private fun base() = profilePrefs.getString(KEY_BASE_JSON, null)?.let(::decodeProfileJson)
        ?.takeIf { it.id == userId && it.recordVersion == baseVersion() }

    override suspend fun saveProfile(profile: UserProfile): Result<Unit> = reconcileRemoteProfile(profile).map { Unit }

    override suspend fun savePendingProfile(profile: UserProfile): Result<PendingProfileMutation> = synchronized(lock) {
        runCatching {
            require(profile.id == userId)
            val version = baseVersion().coerceAtLeast(1)
            val sequence = Math.addExact(maxOf(pending(), acknowledged()), 1L)
            val normalized = profile.copy(recordVersion = version)
            val unverified = unverifiedLegacyPending()
            persist(normalized, sequence, acknowledged(), version, base(), baselineTrusted = !unverified)
            PendingProfileMutation(normalized, sequence, version, unverified)
        }
    }

    override suspend fun getPendingProfileMutation(): PendingProfileMutation? = synchronized(lock) {
        if (pending() <= acknowledged()) return@synchronized null
        loadProfileFromPrefs()?.let { PendingProfileMutation(it, pending(), baseVersion().coerceAtLeast(1), unverifiedLegacyPending()) }
    }

    override suspend fun acknowledgePendingProfile(sequence: Long, serverProfile: UserProfile): Result<UserProfile> = synchronized(lock) {
        runCatching {
            require(serverProfile.id == userId && serverProfile.recordVersion > 0)
            val current = checkNotNull(loadProfileFromPrefs())
            require(sequence > 0 && sequence <= pending())
            if (sequence <= acknowledged() || serverProfile.recordVersion < baseVersion()) return@runCatching current
            val merged = if (sequence == pending()) serverProfile else current.copy(
                onboardingCompleted = current.onboardingCompleted || serverProfile.onboardingCompleted,
                recordVersion = serverProfile.recordVersion
            )
            persist(merged, pending(), sequence, serverProfile.recordVersion, serverProfile)
            merged
        }
    }

    override suspend fun reconcileRemoteProfile(remoteProfile: UserProfile): Result<UserProfile> = synchronized(lock) {
        runCatching {
            require(remoteProfile.id == userId && remoteProfile.recordVersion > 0)
            val current = loadProfileFromPrefs()
            if (current != null && remoteProfile.recordVersion < baseVersion()) return@runCatching current
            val merged = if (pending() > acknowledged()) {
                checkNotNull(current)
                if (unverifiedLegacyPending()) {
                    if (!matchesProfileFields(current, remoteProfile)) return@runCatching current
                    persist(remoteProfile, pending(), pending(), remoteProfile.recordVersion, remoteProfile)
                    return@runCatching remoteProfile
                }
                val verifiedBase = base()
                if (verifiedBase == null && remoteProfile.recordVersion != baseVersion()) {
                    // Upgraded or offline-first pending profile with no trustworthy baseline.
                    // Keep the pending payload and revision rather than guessing which fields changed.
                    return@runCatching current
                }
                if (verifiedBase == null) current else mergeProfile(verifiedBase, current, remoteProfile)
            } else remoteProfile
            persist(merged.copy(recordVersion = remoteProfile.recordVersion), pending(), acknowledged(),
                remoteProfile.recordVersion, remoteProfile)
            checkNotNull(_profile.value)
        }
    }

    override suspend fun clearProfile() = synchronized(lock) {
        // Retain the sequence watermark so a delayed acknowledgment cannot match a reused sequence.
        val watermark = maxOf(pending(), acknowledged())
        persist(null, watermark, watermark, 0, null)
    }

    override fun getDraft(): OnboardingDraft? {
        val jsonStr = draftPrefs.getString(KEY_DRAFT_JSON, null) ?: return null
        return try {
            val obj = JSONObject(jsonStr)
            val goalsArray = obj.optJSONArray("fitnessGoals")
            val goals = if (goalsArray != null) {
                (0 until goalsArray.length()).map { goalsArray.getString(it) }
            } else emptyList()

            OnboardingDraft(
                step = obj.optInt("step", 1),
                displayName = obj.optString("displayName", ""),
                dateOfBirth = obj.optString("dateOfBirth").takeIf { it.isNotBlank() },
                heightMm = if (obj.has("heightMm") && !obj.isNull("heightMm")) obj.getInt("heightMm") else null,
                weightGrams = if (obj.has("weightGrams") && !obj.isNull("weightGrams")) obj.getInt("weightGrams") else null,
                preferredUnits = obj.optString("preferredUnits", "METRIC"),
                fitnessGoals = goals,
                stepGoal = obj.optLong("stepGoal", 10_000L),
                hydrationGoalMl = obj.optInt("hydrationGoalMl", 2_500),
                weeklyWorkoutTarget = obj.optInt("weeklyWorkoutTarget", 3),
                activitySource = obj.optString("activitySource").takeIf { it.isNotBlank() }
            )
        } catch (e: Exception) {
            null
        }
    }

    override fun saveDraft(draft: OnboardingDraft) {
        val obj = JSONObject().apply {
            put("step", draft.step)
            put("displayName", draft.displayName)
            if (draft.dateOfBirth != null) put("dateOfBirth", draft.dateOfBirth)
            if (draft.heightMm != null) put("heightMm", draft.heightMm)
            if (draft.weightGrams != null) put("weightGrams", draft.weightGrams)
            put("preferredUnits", draft.preferredUnits)
            val goalsArr = JSONArray()
            draft.fitnessGoals.forEach { goalsArr.put(it) }
            put("fitnessGoals", goalsArr)
            put("stepGoal", draft.stepGoal)
            put("hydrationGoalMl", draft.hydrationGoalMl)
            put("weeklyWorkoutTarget", draft.weeklyWorkoutTarget)
            if (draft.activitySource != null) put("activitySource", draft.activitySource)
        }
        draftPrefs.edit().putString(KEY_DRAFT_JSON, obj.toString()).apply()
    }

    override fun clearDraft() {
        draftPrefs.edit().clear().apply()
    }

    override fun isSyncEnabled(): Boolean {
        return profilePrefs.getBoolean(KEY_SYNC_ENABLED, false)
    }

    override fun setSyncEnabled(enabled: Boolean) {
        profilePrefs.edit().putBoolean(KEY_SYNC_ENABLED, enabled).apply()
    }

    override fun isLegacyDataAdopted(): Boolean {
        return profilePrefs.getBoolean(KEY_LEGACY_DATA_ADOPTED, false)
    }

    override fun setLegacyDataAdopted(adopted: Boolean) {
        profilePrefs.edit().putBoolean(KEY_LEGACY_DATA_ADOPTED, adopted).apply()
    }

    companion object {
        private const val KEY_PROFILE_JSON = "key_profile_json"
        private const val KEY_PENDING_SEQ = "key_pending_seq"
        private const val KEY_ACK_SEQ = "key_ack_seq"
        private const val KEY_BASELINE_TRUSTED = "key_profile_baseline_trusted"
        private const val KEY_BASE_JSON = "key_verified_profile_base"
        private const val KEY_SYNCED_VERSION = "key_synced_version"
        private const val KEY_DRAFT_JSON = "key_draft_json"
        private const val KEY_SYNC_ENABLED = "key_sync_enabled"
        private const val KEY_LEGACY_DATA_ADOPTED = "key_legacy_data_adopted"

        fun hashAccountId(accountId: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest(accountId.toByteArray(Charsets.UTF_8))
            return hashBytes.joinToString("") { "%02x".format(it) }
        }
    }
}
