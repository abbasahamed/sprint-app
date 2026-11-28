package com.sprint.health.data.auth

import java.net.URI
import java.net.URLDecoder

sealed interface AuthCallback {
    data class PkceCode(val code: String, val flowId: String) : AuthCallback
    data class Unhandled(val reason: String) : AuthCallback
    object NotAuthUri : AuthCallback
}

object AuthDeepLinkParser {
    /** Exact application callback only. No implicit tokens, parameter merging or untrusted hosts. */
    fun parse(rawUri: String?): AuthCallback {
        if (rawUri.isNullOrBlank()) return AuthCallback.NotAuthUri
        val uri = try { URI(rawUri) } catch (_: Exception) { return AuthCallback.NotAuthUri }
        if (uri.scheme != "sprint" || uri.host != "auth") return AuthCallback.NotAuthUri
        if (uri.rawUserInfo != null || uri.port != -1 || uri.path != "/callback" || uri.rawFragment != null || rawUri.length > 4096)
            return AuthCallback.Unhandled("Invalid callback shape")
        return try {
            val params = linkedMapOf<String, String>()
            for (pair in (uri.rawQuery ?: "").split("&")) {
                val parts = pair.split("=", limit = 2)
                require(parts.size == 2)
                val key = URLDecoder.decode(parts[0], "UTF-8")
                val value = URLDecoder.decode(parts[1], "UTF-8")
                require(params.put(key, value) == null)
            }
            require(params.keys == setOf("code", "flow_id"))
            val code = params.getValue("code")
            val id = params.getValue("flow_id")
            require(code.isNotBlank() && code.length <= 2048 && code.none { it.isWhitespace() || it.isISOControl() })
            require(id.matches(Regex("[A-Za-z0-9_-]{43}")))
            AuthCallback.PkceCode(code, id)
        } catch (_: Exception) { AuthCallback.Unhandled("Invalid callback parameters") }
    }
}
