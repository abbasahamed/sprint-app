package com.sprint.health.data.privacy

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

internal object ExportArtifacts {
    const val RETENTION_MS = 60 * 60_000L
    private val folderPattern = Regex("[0-9a-f]{16}_[0-9]+|unscoped")
    private val filePattern = Regex("sprint_export_[0-9a-f-]+\\.(json|partial)")

    fun prune(context: Context, now: Long = System.currentTimeMillis()) =
        clean(context, { true }) { isExpired(it.lastModified(), now) }

    fun isExpired(modified: Long, now: Long): Boolean =
        modified <= now - RETENTION_MS || modified > now

    fun publish(directory: File, write: (File) -> Unit, beforeReturn: () -> Unit): File {
        check(directory.mkdirs() || directory.isDirectory)
        val name = "sprint_export_${java.util.UUID.randomUUID()}"
        val partial = File(directory, "$name.partial")
        val file = File(directory, "$name.json")
        var published = false
        try {
            write(partial)
            check(partial.renameTo(file)) { "Could not publish export" }
            beforeReturn()
            published = true
            return file
        } finally {
            partial.delete()
            if (!published) file.delete()
        }
    }

    fun clearGeneration(context: Context, ownerHash: String, generation: Long) =
        clean(context, { it == "${ownerHash}_$generation" }) { true }

    fun clearAccount(context: Context, ownerHash: String) =
        clean(context, { it.startsWith("${ownerHash}_") }) { true }

    private fun clean(context: Context, folderMatches: (String) -> Boolean, expired: (File) -> Boolean) {
        val root = File(context.cacheDir, "exports")
        if (!root.exists()) return
        for (dir in checkNotNull(root.listFiles())) {
            if (!dir.isDirectory || !folderPattern.matches(dir.name) || !folderMatches(dir.name)) continue
            for (file in checkNotNull(dir.listFiles())) {
                if (!file.isFile || !filePattern.matches(file.name) || !expired(file)) continue
                if (file.extension == "json") {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    context.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                check(file.delete() || !file.exists()) { "Could not remove temporary export" }
            }
            dir.delete() // A concurrent export or unrelated file may keep the directory in use.
        }
    }

    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueue(
            OneTimeWorkRequestBuilder<ExportCleanupWorker>()
                .setInitialDelay(RETENTION_MS, TimeUnit.MILLISECONDS).build()
        )
    }
}

class ExportCleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            ExportArtifacts.prune(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
