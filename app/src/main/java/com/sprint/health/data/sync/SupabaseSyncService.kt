package com.sprint.health.data.sync

import com.sprint.health.data.auth.SupabaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A 2xx response whose body does not satisfy the protocol. The outcome is unknown, so work stays pending. */
class SyncProtocolException(description: String, cause: Throwable? = null) : RuntimeException("Protocol violation: $description", cause)

/** The backend lacks a required capability (structured PGRST202). Recoverable once the server is updated. */
class SyncCapabilityException(val capability: String) : RuntimeException("Missing backend capability: $capability")

data class GraphCommit(val revision: Int, val replayed: Boolean)

/** A verified acknowledgment shows the server kept different values: a genuine conflict. */
class SyncRemoteDiffersException : RuntimeException("Remote record differs")

class UnauthorizedException(message: String = "HTTP 401 Unauthorized", cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * Structured, sanitized backend failure (F-08). Carries only the HTTP status, the PostgREST /
 * PostgreSQL error code and Retry-After; never the response body, record values or tokens.
 */
open class SyncHttpException(val status: Int, val code: String? = null, val retryAfterSeconds: Long? = null) :
    RuntimeException("HTTP $status" + (code?.let { " ($it)" } ?: "")) {
    companion object {
        private val safeCode = Regex("^[A-Z0-9]{2,8}$")
        /** Extracts `code` from a PostgREST error body; anything else in the body is discarded. */
        fun from(status: Int, body: String?, retryAfter: String? = null) = SyncHttpException(
            status,
            runCatching { org.json.JSONObject(body ?: "").optString("code") }.getOrNull()?.takeIf { safeCode.matches(it) },
            parseRetryAfter(retryAfter)
        )
    }
}

internal class LocalSyncCooldown(seconds: Long) : SyncHttpException(429, retryAfterSeconds = seconds)

internal fun parseRetryAfter(value: String?, now: java.time.Instant = java.time.Instant.now()): Long? {
    val clean = value?.trim() ?: return null
    if (clean.matches(Regex("[0-9]+"))) return clean.toLongOrNull() ?: Long.MAX_VALUE
    val date = runCatching {
        java.time.ZonedDateTime.parse(clean, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
    }.getOrNull() ?: return null
    val duration = java.time.Duration.between(now, date)
    return if (duration.isNegative) 0 else duration.seconds + if (duration.nano > 0) 1 else 0
}

internal fun retryAfterDeadline(nowMs: Long, seconds: Long): Long =
    nowMs + seconds.coerceIn(0, (Long.MAX_VALUE - nowMs) / 1000) * 1000

/** Carries the repository's authorization into transport-level paging and multi-request writes. */
internal class SyncRequestAuthorization(val check: () -> Unit) :
    kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    companion object Key : kotlin.coroutines.CoroutineContext.Key<SyncRequestAuthorization>
}

private suspend fun checkSyncRequestAuthorization() {
    val context = currentCoroutineContext()
    context.ensureActive()
    context[SyncRequestAuthorization]?.check?.invoke()
}

interface SupabaseSyncService {
    val isConfigured: Boolean
    suspend fun upsertRecords(tableName: String, records: List<JSONObject>, accessToken: String): Result<JSONArray>
    suspend fun pullRecords(tableName: String, userId: String, updatedAfterIso: String?, accessToken: String): Result<JSONArray>
    suspend fun pushTrainingGraph(type: String, graph: JSONObject, accessToken: String): Result<Unit> =
        upsertRecords(if (type == SyncEntityType.WORKOUT_SESSION) "user_workout_sessions" else "user_workout_routines", listOf(graph), accessToken).map { }
    /**
     * R4.1 authoritative graph commit (put_training_graph_v3). Success means the server committed
     * exactly this payload as [GraphCommit.revision], or that [mutationId] was already committed
     * with the same payload. There is no legacy fallback: an implementation that cannot prove a
     * commit fails closed with [SyncCapabilityException], and the edit stays queued.
     */
    suspend fun commitTrainingGraph(type: String, graph: JSONObject, accessToken: String, mutationId: String): Result<GraphCommit> =
        Result.failure(SyncCapabilityException("put_training_graph_v3"))
    suspend fun pullTrainingGraph(type: String, id: String, accessToken: String): Result<JSONObject?> = Result.success(null)
    suspend fun deleteUserAccount(accessToken: String): Result<Unit>
}

class RealSupabaseSyncService(
    private val config: SupabaseConfig = SupabaseConfig.Unconfigured
) : SupabaseSyncService {

    override val isConfigured: Boolean
        get() = config.isConfigured

    override suspend fun upsertRecords(
        tableName: String,
        records: List<JSONObject>,
        accessToken: String
    ): Result<JSONArray> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase is not configured"))
        if (records.isEmpty()) return@withContext Result.success(JSONArray())

        try {
            for (record in records) {
                currentCoroutineContext().ensureActive()
                if (record.has("deleted_at") && !record.isNull("deleted_at")) {
                    post(accessToken, "rpc/delete_sync_record", JSONObject().put("p_table",tableName).put("p_id",record.getString("id")).toString()).getOrThrow()
                }
            }
            val liveRecords = records.filter { !it.has("deleted_at") || it.isNull("deleted_at") }
            val optional = when (tableName) {
                "user_body_weight_entries" -> listOf("note")
                "user_workout_sessions" -> listOf("end_time_epoch_ms","notes","routine_id")
                else -> emptyList()
            }
            val fields = liveRecords.flatMap { it.keys().asSequence().toList() }.toSet() + optional
            val live = JSONArray()
            liveRecords.forEach { source ->
                val normalized = JSONObject(source.toString())
                fields.forEach { if (!normalized.has(it)) normalized.put(it,JSONObject.NULL) }
                live.put(normalized)
            }
            currentCoroutineContext().ensureActive()
            val resultJson = if (live.length() > 0) {
                val path = "$tableName?on_conflict=id"
                val responseText = post(accessToken, path, live.toString(), "resolution=merge-duplicates,return=representation").getOrThrow()
                try { JSONArray(responseText) } catch (malformed: org.json.JSONException) {
                    throw SyncProtocolException("upsert representation", malformed)
                }
            } else JSONArray()
            Result.success(resultJson)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
    }

    override suspend fun commitTrainingGraph(type: String, graph: JSONObject, accessToken: String, mutationId: String): Result<GraphCommit> = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val body = JSONObject().put("p_kind", type).put("p_graph", graph).put("p_mutation_id", mutationId).toString()
        post(accessToken, "rpc/put_training_graph_v3", body).fold(
            onSuccess = { text -> runCatching { parseGraphCommit(text) } },
            onFailure = { error ->
                // Only the structured missing-function response means "capability absent".
                if (error is SyncHttpException && error.status == 404 && error.code == "PGRST202")
                    Result.failure(SyncCapabilityException("put_training_graph_v3"))
                else Result.failure(error)
            }
        )
    }

    override suspend fun pushTrainingGraph(type: String, graph: JSONObject, accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        post(accessToken,"rpc/put_training_graph",JSONObject().put("p_kind",type).put("p_graph",graph).toString()).map { }
    }

    override suspend fun pullTrainingGraph(type: String, id: String, accessToken: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        val connection=(URL("${config.url.trimEnd('/')}/rest/v1/rpc/get_training_graph").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod="POST"; doOutput=true; connectTimeout=15000; readTimeout=15000
            setRequestProperty("Content-Type","application/json"); setRequestProperty("apikey",config.anonKey)
            setRequestProperty("Authorization","Bearer $accessToken")
        }
        try {
            checkSyncRequestAuthorization()
            connection.outputStream.bufferedWriter().use { it.write(JSONObject().put("p_kind",type).put("p_id",id).toString()) }
            if (connection.responseCode == 401) throw UnauthorizedException("Training graph pull failed (401)")
            if (connection.responseCode !in 200..299) throw SyncHttpException.from(connection.responseCode, connection.errorStream?.bufferedReader()?.use { it.readText() }, connection.getHeaderField("Retry-After"))
            val body=connection.inputStream.bufferedReader().use { it.readText() }
            Result.success(if(body.isBlank() || body == "null") null else try { JSONObject(body) } catch (malformed: org.json.JSONException) { throw SyncProtocolException("graph snapshot", malformed) })
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
        finally { connection.disconnect() }
    }

    private suspend fun post(token: String, path: String, body: String, prefer: String = "resolution=merge-duplicates"): Result<String> {
        val connection = (URL("${config.url.trimEnd('/')}/rest/v1/$path").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", config.anonKey)
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Prefer", prefer)
        }
        return try {
            checkSyncRequestAuthorization()
            connection.outputStream.bufferedWriter().use { it.write(body) }
            val responseCode = connection.responseCode
            if (responseCode == 401) throw UnauthorizedException("Account write failed (401)")
            val isSuccess = responseCode in 200..299
            val responseText = if (isSuccess) {
                connection.inputStream?.bufferedReader()?.use { it.readText() } ?: ""
            } else {
                connection.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            }
            if (!isSuccess) throw SyncHttpException.from(responseCode, responseText, connection.getHeaderField("Retry-After"))
            Result.success(responseText)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (error: Exception) { Result.failure(error) }
        finally { connection.disconnect() }
    }

    override suspend fun pullRecords(
        tableName: String,
        userId: String,
        updatedAfterIso: String?,
        accessToken: String
    ): Result<JSONArray> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase is not configured"))

        val result = JSONArray()
        var afterId: String? = null
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val query = StringBuilder("${config.url.trimEnd('/')}/rest/v1/$tableName?user_id=eq.${URLEncoder.encode(userId, "UTF-8")}&order=id.asc&limit=500")
                afterId?.let { query.append("&id=gt.${URLEncoder.encode(it, "UTF-8")}") }
                val connection = (URL(query.toString()).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15000
                    readTimeout = 15000
                    setRequestProperty("apikey", config.anonKey)
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
                val page = try {
                    checkSyncRequestAuthorization()
                    if (connection.responseCode == 401) throw UnauthorizedException("Account pull failed (401)")
                    if (connection.responseCode !in 200..299) throw SyncHttpException.from(connection.responseCode, connection.errorStream?.bufferedReader()?.use { it.readText() }, connection.getHeaderField("Retry-After"))
                    connection.inputStream.bufferedReader().use { it.readText() }.let { text ->
                        try { JSONArray(text) } catch (malformed: org.json.JSONException) { throw SyncProtocolException("pull page", malformed) }
                    }
                } finally { connection.disconnect() }
                if (page.length() == 0) break
                val last = page.getJSONObject(page.length() - 1).getString("id")
                check(last != afterId) { "Non-progressing account page" }
                for (i in 0 until page.length()) result.put(page.getJSONObject(i))
                afterId = last
            }
            Result.success(result)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) { Result.failure(error) }
    }

    override suspend fun deleteUserAccount(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.failure(IllegalStateException("Supabase is not configured"))

        val res = post(accessToken,"rpc/delete_user_account","{}")
        if (res.isSuccess) Result.success(Unit) else Result.failure(checkNotNull(res.exceptionOrNull()))
    }
}

/** Strict decoding of the v3 receipt: {"revision": positive int, "replayed": boolean}. */
internal fun parseGraphCommit(text: String): GraphCommit {
    val json = try { JSONObject(text) } catch (malformed: org.json.JSONException) { throw SyncProtocolException("graph receipt", malformed) }
    val revision = json.opt("revision")
    val replayed = json.opt("replayed")
    if (revision !is Int || revision < 1 || replayed !is Boolean) throw SyncProtocolException("graph receipt fields")
    return GraphCommit(revision, replayed)
}
