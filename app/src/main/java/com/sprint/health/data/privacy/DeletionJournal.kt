package com.sprint.health.data.privacy

import android.content.Context
import com.sprint.health.data.account.SharedPreferencesAccountProfileRepository
import com.sprint.health.data.auth.SessionStore
import com.sprint.health.data.health.LocalHistoryWork
import com.sprint.health.data.health.ownership.DeviceHealthOwnership
import com.sprint.health.data.local.SprintDatabase
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex

internal enum class DeletionStage {
    REMOTE_PENDING, REMOTE_UNKNOWN, REMOTE_CONFIRMED, LOCAL_PENDING, COMPLETE
}

internal class DeletionJournal(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("sprint_account_erasure_v1", Context.MODE_PRIVATE)

    fun stage(userId: String): DeletionStage? = stageForHash(hash(userId))
    fun set(userId: String, stage: DeletionStage) = write(hash(userId), stage)

    private fun stageForHash(owner: String): DeletionStage? =
        prefs.getString(owner, null)?.let(DeletionStage::valueOf)

    @android.annotation.SuppressLint("UseKtx")
    private fun write(owner: String, stage: DeletionStage) {
        synchronized(prefs) {
            val previous = prefs.getString(owner, null)
            if (!prefs.edit().putString(owner, stage.name).commit()) {
                prefs.edit().putString(owner, previous).commit()
                error("Could not save deletion status")
            }
        }
    }

    suspend fun resumeConfirmed(store: SessionStore) = lifecycleMutex.withLock {
        for (owner in prefs.all.keys) {
            if (!owner.matches(Regex("[a-f0-9]{64}"))) continue
            val stage = stageForHash(owner)
            if (stage == DeletionStage.REMOTE_CONFIRMED || stage == DeletionStage.LOCAL_PENDING) {
                try {
                    finish(owner, store)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The durable stage remains retryable on another startup.
                }
            }
        }
    }

    suspend fun finishUser(userId: String, store: SessionStore) = finish(hash(userId), store)

    @android.annotation.SuppressLint("UseKtx")
    private suspend fun finish(owner: String, store: SessionStore) = LocalHistoryWork.storageMutex.withLock {
        when (stageForHash(owner)) {
            DeletionStage.COMPLETE -> return@withLock
            DeletionStage.REMOTE_CONFIRMED, DeletionStage.LOCAL_PENDING -> Unit
            else -> error("Remote account deletion is unconfirmed")
        }
        write(owner, DeletionStage.LOCAL_PENDING)
        val shortHash = owner.take(16)
        val dbName = "sprint_health_user_$shortHash.db"
        DeviceHealthOwnership.get(context).deleteOwner("account:$shortHash")
        SprintDatabase.closeAccountHash(shortHash)
        val db = context.getDatabasePath(dbName)
        val files = listOf(db, java.io.File("${db.path}-wal"), java.io.File("${db.path}-shm"), java.io.File("${db.path}-journal"))
        if (files.any { it.exists() }) context.deleteDatabase(dbName)
        check(files.none { it.exists() }) { "Could not erase account database" }
        for (name in listOf("sprint_profile_$owner", "sprint_draft_$owner", "sprint_user_preferences_$shortHash", "step_source_$shortHash")) {
            check(context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()) { "Could not erase account preferences" }
        }
        ExportArtifacts.clearAccount(context, shortHash)
        // Credentials and pending flows are shared storage. Touch only this exact identity.
        store.authFlows.clearMatching { it.ownerId?.let(::hash) == owner }
        store.clearSessionMatching { hash(it.userId) == owner }
        write(owner, DeletionStage.COMPLETE)
    }

    private fun hash(userId: String) = SharedPreferencesAccountProfileRepository.hashAccountId(userId)
    companion object {
        val lifecycleMutex = Mutex()
    }

}
