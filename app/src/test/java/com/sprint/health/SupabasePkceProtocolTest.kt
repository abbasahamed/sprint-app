package com.sprint.health

import com.sprint.health.data.auth.*
import java.net.ServerSocket
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder

/** Real production HTTP transport against an ephemeral loopback-only synthetic Auth endpoint. */
class SupabasePkceProtocolTest {
    @Test fun signupAndResendKeepChallengeAndRedirectBoundToSameFlow() = runBlocking {
        val flow = PendingAuthFlow.create(AuthFlowKind.SIGNUP, "synthetic@example.test", null, System.currentTimeMillis())
        val requests = mutableListOf<Pair<String, JSONObject>>()
        server({ path, json, query ->
            assertEquals(flow.redirectUrl, URLDecoder.decode(query.substringAfter("redirect_to="), "UTF-8"))
            requests.add(path to json)
            if (path.endsWith("signup")) {
                assertEquals(flow.challenge, json.getString("code_challenge")); assertEquals("s256", json.getString("code_challenge_method"))
                "{\"user\":{\"id\":\"synthetic\"}}"
            } else { assertEquals("signup", json.getString("type")); "{}" }
        }) { service ->
            assertTrue(service.registerPkce(flow.email, "SyntheticPassword123!", flow).getOrThrow().isVerificationRequired)
            service.resendPkce(flow.email, flow).getOrThrow()
        }
        assertEquals(listOf("/auth/v1/signup", "/auth/v1/resend"), requests.map { it.first })
    }
    @Test fun recoveryAndExchangeUseSupportedPkceWireContract() = runBlocking {
        val flow = PendingAuthFlow.create(AuthFlowKind.RECOVERY, "synthetic@example.test", null, System.currentTimeMillis())
        var requests = 0
        server({ path, json, query ->
            requests++
            if (path.endsWith("recover")) {
                assertEquals(flow.redirectUrl, URLDecoder.decode(query.substringAfter("redirect_to="), "UTF-8"))
                assertEquals(flow.challenge, json.getString("code_challenge")); assertEquals("s256", json.getString("code_challenge_method")); "{}"
            } else {
                assertEquals("grant_type=pkce", query)
                assertEquals("synthetic_code", json.getString("auth_code")); assertEquals(flow.verifier, json.getString("code_verifier"))
                "{\"user\":{\"id\":\"synthetic\",\"email\":\"synthetic@example.test\"},\"access_token\":\"synthetic-access\",\"refresh_token\":\"synthetic-refresh\",\"expires_in\":3600}"
            }
        }) { service ->
            service.recoverPkce(flow.email, flow).getOrThrow()
            assertEquals("synthetic", service.exchangeCode("synthetic_code", flow.verifier).getOrThrow().userId)
        }
        assertEquals(2, requests)
    }
    @Test fun unconfiguredProductionTransportFailsClosed() = runBlocking {
        val service = RealSupabaseAuthService(SupabaseConfig.Unconfigured)
        assertTrue(service.exchangeCode("synthetic", "synthetic").isFailure)
    }
    @Test fun refreshRejectionRequiresAuthoritativeErrorCode() = runBlocking {
        val cases = listOf(
            Triple(400, """{"error_code":"refresh_token_not_found"}""", AuthError.RefreshRejected::class.java),
            Triple(403, """{"error_code":"unexpected_failure"}""", AuthError.Unknown::class.java),
            Triple(429, """{"error":"invalid_grant"}""", AuthError.RateLimited::class.java),
            Triple(503, """{"error":"invalid_grant"}""", AuthError.NetworkUnavailable::class.java)
        )
        for ((status, body, type) in cases) {
            server({ _, _, _ -> body }, status) { service ->
                assertEquals(type, service.refreshToken("synthetic-refresh").exceptionOrNull()?.javaClass)
            }
        }
    }

    private suspend fun server(reply: (String, JSONObject, String) -> String, status: Int = 200, block: suspend (RealSupabaseAuthService) -> Unit) {
        val failures = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val thread = Thread {
            while (!server.isClosed) {
                try {
                    server.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader()
                        val request = reader.readLine().split(" ")
                        assertEquals("POST", request[0])
                        var length = 0
                        while (true) {
                            val header = reader.readLine() ?: error("Missing headers")
                            if (header.isEmpty()) break
                            if (header.startsWith("Content-Length:", true)) length = header.substringAfter(":").trim().toInt()
                        }
                        val chars = CharArray(length)
                        var read = 0
                        while (read < length) { val n = reader.read(chars, read, length-read); check(n > 0); read += n }
                        val target = java.net.URI(request[1])
                        val response = reply(target.path, JSONObject(String(chars)), target.rawQuery ?: "").toByteArray()
                        val output = socket.getOutputStream()
                        output.write("HTTP/1.1 $status Synthetic\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        output.write(response); output.flush()
                    }
                } catch (failure: Throwable) { if (!server.isClosed) failures.set(failure) }
            }
        }
        thread.start()
        try { block(RealSupabaseAuthService(SupabaseConfig("http://127.0.0.1:${server.localPort}", "synthetic-client-key"))) }
        finally { server.close(); thread.join(2000); failures.get()?.let { throw it } }
    }
}
