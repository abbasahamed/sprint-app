package com.sprint.health.data.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import org.json.JSONObject

enum class AuthFlowKind { SIGNUP, RECOVERY }

/** Credentials for one locally initiated email flow. Never include in logs. */
class PendingAuthFlow(
    val id: String, val verifier: String, val kind: AuthFlowKind,
    val email: String, val ownerId: String?, val createdAt: Long
) {
    val challenge: String get() = challenge(verifier)
    val redirectUrl: String get() = "sprint://auth/callback?flow_id=$id"
    fun isValid(now: Long) = now >= createdAt && now - createdAt < 15 * 60_000L
    override fun toString() = "PendingAuthFlow(redacted)"
    fun encode(): String = JSONObject().apply {
        put("id", id); put("verifier", verifier); put("kind", kind.name)
        put("email", email); put("owner", ownerId); put("created", createdAt)
    }.toString()
    companion object {
        private fun random() = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
        fun create(kind: AuthFlowKind, email: String, ownerId: String?, now: Long) =
            PendingAuthFlow(random(), random(), kind, email, ownerId, now)
        fun challenge(verifier: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        fun decode(raw: String): PendingAuthFlow = JSONObject(raw).let {
            PendingAuthFlow(it.getString("id"), it.getString("verifier"), AuthFlowKind.valueOf(it.getString("kind")),
                it.getString("email"), if (it.isNull("owner")) null else it.getString("owner"), it.getLong("created"))
        }
    }
}

/** All mutations are synchronous and durable in production. Claim happens before code exchange.
 * A crash after claim requires a fresh email; callback credentials are never replay records. */
interface PendingAuthStore {
    fun read(): PendingAuthFlow?
    fun save(flow: PendingAuthFlow?)
    fun claim(id: String, now: Long): PendingAuthFlow?
    fun clearMatching(matches: (PendingAuthFlow) -> Boolean) {
        if (read()?.let(matches) == true) save(null)
    }
}
class MemoryPendingAuthStore : PendingAuthStore {
    private var pending: PendingAuthFlow? = null
    @Synchronized override fun read() = pending
    @Synchronized override fun save(flow: PendingAuthFlow?) { pending = flow }
    @Synchronized override fun clearMatching(matches: (PendingAuthFlow) -> Boolean) = super.clearMatching(matches)
    @Synchronized override fun claim(id: String, now: Long): PendingAuthFlow? {
        val flow = pending ?: return null
        if (flow.id != id) return null
        pending = null
        return flow.takeIf { it.isValid(now) }
    }
}
