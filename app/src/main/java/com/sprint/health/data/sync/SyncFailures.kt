package com.sprint.health.data.sync

import kotlinx.coroutines.CancellationException
import com.sprint.health.data.auth.AuthError

/** Structured failure classes (F-08). Never derived from free-text message matching. */
enum class SyncFailureKind(
    /** Affects every record (connectivity/auth/server): keep all work pending, stop this run, no attempt cost. */
    val transient: Boolean
) {
    NETWORK(true), RATE_LIMITED(true), SERVER(true), AUTHENTICATION(true),
    /** 40001/40P01: the server rolled the transaction back; safe to retry later. */
    RETRYABLE_TRANSACTION(true),
    /** 2xx with an unusable body: outcome unknown, so keep pending at no attempt cost and never settle. */
    PROTOCOL(false),
    /** The backend lacks a required RPC (structured PGRST202): keep pending at no cost until the server is updated. */
    COMPATIBILITY(false),
    /** RLS/ownership rejection of one record. */
    AUTHORIZATION(false),
    /** Revision or uniqueness conflict: keep, mark for user resolution, no attempt cost. */
    CONFLICT(false),
    /** Server rejected this record's content permanently (constraint, tombstoned identity). */
    VALIDATION(false),
    MALFORMED_REMOTE(false),
    /** Not classifiable: bounded retries, never immediate permanent rejection. */
    UNKNOWN(false)
}

/**
 * Operation-level failure handling for account data operations.
 *
 * Expected operational failures (network, storage, malformed server data, server rejections)
 * become values. Cancellation (including account-lease revocation) always propagates, and
 * JVM [Error]s are never caught.
 */
object SyncFailures {
    private val validationCodes = setOf("22023", "22P02", "22003", "22007", "22008", "23502", "23503", "23514", "PGRST204")
    private val conflictCodes = setOf("23505")
    private val retryableTransactionCodes = setOf("40001", "40P01")
    private val safeCode = Regex("^[A-Z0-9]{2,8}$")

    fun classify(error: Throwable?): SyncFailureKind {
        val e = error ?: return SyncFailureKind.UNKNOWN
        if (e is UnauthorizedException) return SyncFailureKind.AUTHENTICATION
        if (e is AuthError.RateLimited) return SyncFailureKind.RATE_LIMITED
        if (isNetwork(e)) return SyncFailureKind.NETWORK
        if (e is MalformedServerRecordException) return SyncFailureKind.MALFORMED_REMOTE
        if (e is SyncProtocolException) return SyncFailureKind.PROTOCOL
        if (e is SyncCapabilityException) return SyncFailureKind.COMPATIBILITY
        if (e is SyncRemoteDiffersException) return SyncFailureKind.CONFLICT
        if (e is org.json.JSONException) return SyncFailureKind.VALIDATION // unreadable local payload
        if (e is SyncHttpException) return when {
            e.status == 401 -> SyncFailureKind.AUTHENTICATION
            e.status == 429 -> SyncFailureKind.RATE_LIMITED
            e.code == "SG001" -> SyncFailureKind.PROTOCOL
            e.code in retryableTransactionCodes -> SyncFailureKind.RETRYABLE_TRANSACTION
            e.status >= 500 && e.code !in conflictCodes -> SyncFailureKind.SERVER
            e.status == 403 || e.code == "42501" -> SyncFailureKind.AUTHORIZATION
            e.status == 409 || e.code in conflictCodes -> SyncFailureKind.CONFLICT
            e.code in validationCodes -> SyncFailureKind.VALIDATION
            else -> SyncFailureKind.UNKNOWN
        }
        return SyncFailureKind.UNKNOWN
    }

    /** Sanitized text persisted in the outbox: class plus status/code only. "Conflict" prefix drives resolution UI. */
    fun outboxError(kind: SyncFailureKind, error: Throwable?): String {
        // Codes are validated at the persistence boundary, even for exceptions built outside the HTTP parser.
        val detail = (error as? SyncHttpException)?.takeIf { it.status in 100..599 }?.let {
            " (HTTP ${it.status}${it.code?.takeIf { c -> safeCode.matches(c) }?.let { c -> ", $c" } ?: ""})"
        } ?: ""
        val prefix = when (kind) {
            SyncFailureKind.CONFLICT -> "Conflict"
            SyncFailureKind.VALIDATION, SyncFailureKind.AUTHORIZATION -> "Quarantined"
            SyncFailureKind.PROTOCOL, SyncFailureKind.COMPATIBILITY -> "Pending"
            else -> if (kind.transient) "Pending" else "Retrying"
        }
        return "$prefix: ${kind.name}$detail"
    }

    private val storedFormat = Regex("^(Conflict|Quarantined|Pending|Retrying): [A-Z_]{3,32}( \\(HTTP [1-5][0-9]{2}(, [A-Z0-9]{2,8})?\\))?$")
    const val REMOTE_DIFFERS = "Conflict: CONFLICT (remote record differs)"

    /**
     * Stored outbox text from before R4 may contain raw response bodies. Before it is shown or
     * exported, anything that is not in the sanitized format is reduced to its class.
     */
    fun sanitizeStored(text: String?): String? = when {
        text == null -> null
        text == REMOTE_DIFFERS || storedFormat.matches(text) -> text
        text.startsWith("Conflict", ignoreCase = true) -> "Conflict: CONFLICT"
        text.startsWith("Quarantined", ignoreCase = true) -> "Quarantined: UNKNOWN"
        else -> "Retrying: UNKNOWN"
    }

    private val httpStatus = Regex("""\((\d{3})\)""")

    /**
     * Runs [block]; rethrows cancellation; maps any other [Exception] to a failed [Result].
     * Inline so suspending calls and labeled returns of the caller work unchanged.
     */
    inline fun <T> contain(block: () -> Result<T>): Result<T> = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }

    fun isNetwork(error: Throwable?): Boolean =
        generateSequence(error) { it.cause }.take(8).any { it is java.io.IOException || it is AuthError.NetworkUnavailable }

    /**
     * A fixed, user-safe description. Never includes server response bodies, record values,
     * identifiers or tokens.
     */
    fun describe(error: Throwable?): String {
        val root = error ?: return "Sync failed"
        return when {
            root is MalformedServerRecordException -> "Server returned a record Sprint cannot apply"
            root is AuthError.RateLimited -> "Server is busy (HTTP 429)"
            root is AuthError.NetworkUnavailable -> "Network unavailable"
            root is AuthError -> "Authentication unavailable"
            root is UnauthorizedException -> "Authentication required"
            root is SyncCapabilityException -> "Cloud Sync needs a server update; changes are kept"
            root is SyncProtocolException -> "Server response could not be verified; changes are kept"
            root is SyncHttpException -> when (classify(root)) {
                SyncFailureKind.RATE_LIMITED -> "Server is busy (HTTP 429)"
                SyncFailureKind.CONFLICT -> "Sync conflict requires review"
                else -> "Server rejected the request (HTTP ${root.status})"
            }
            isNetwork(root) -> "Network unavailable"
            root.message?.contains("consent required", ignoreCase = true) == true -> "Cloud Sync consent required"
            root.message?.contains("not configured", ignoreCase = true) == true -> "Cloud Sync is not configured"
            root.message?.contains("conflict", ignoreCase = true) == true -> "Sync conflict requires review"
            else -> httpStatus.find(root.message.orEmpty())?.groupValues?.get(1)
                ?.let { "Server rejected the request (HTTP $it)" }
                ?: "Sync failed (${root.javaClass.simpleName})"
        }
    }

    /** Failure value for a sync run; never carries raw exception text. */
    fun toResult(error: Throwable?): SyncResult.Failure {
        val kind = classify(error)
        val retryable = kind == SyncFailureKind.NETWORK ||
            kind == SyncFailureKind.RATE_LIMITED ||
            kind == SyncFailureKind.SERVER ||
            kind == SyncFailureKind.RETRYABLE_TRANSACTION
        return SyncResult.Failure(describe(error), isNetwork(error), retryable)
    }
}
