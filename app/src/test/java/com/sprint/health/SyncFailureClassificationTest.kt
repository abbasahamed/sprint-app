package com.sprint.health

import com.sprint.health.data.sync.*
import org.json.JSONException
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/** R4 / F-08: classification uses structured status and codes, never free-text matching. */
class SyncFailureClassificationTest {
    private fun http(status: Int, code: String? = null) = SyncHttpException(status, code)

    @Test fun structuredHttpAndDatabaseCodesClassifyDeterministically() {
        assertEquals(SyncFailureKind.AUTHENTICATION, SyncFailures.classify(http(401)))
        assertEquals(SyncFailureKind.AUTHENTICATION, SyncFailures.classify(UnauthorizedException()))
        assertEquals(SyncFailureKind.RATE_LIMITED, SyncFailures.classify(http(429)))
        assertEquals(SyncFailureKind.SERVER, SyncFailures.classify(http(503)))
        assertEquals(SyncFailureKind.SERVER, SyncFailures.classify(http(500, "XX000")))
        assertEquals(SyncFailureKind.AUTHORIZATION, SyncFailures.classify(http(403, "42501")))
        assertEquals(SyncFailureKind.AUTHORIZATION, SyncFailures.classify(http(400, "42501")))
        assertEquals(SyncFailureKind.CONFLICT, SyncFailures.classify(http(409, "23505")))
        assertEquals(SyncFailureKind.CONFLICT, SyncFailures.classify(http(400, "23505")))
        assertEquals(SyncFailureKind.VALIDATION, SyncFailures.classify(http(400, "23514")))
        assertEquals(SyncFailureKind.VALIDATION, SyncFailures.classify(http(400, "22023")))
        assertEquals(SyncFailureKind.VALIDATION, SyncFailures.classify(JSONException("bad local payload")))
        assertEquals(SyncFailureKind.MALFORMED_REMOTE, SyncFailures.classify(MalformedServerRecordException("x")))
        assertEquals(SyncFailureKind.NETWORK, SyncFailures.classify(IOException("reset")))
        assertEquals(SyncFailureKind.NETWORK, SyncFailures.classify(RuntimeException(java.net.SocketTimeoutException())))
    }

    @Test fun unknownErrorsAreNeverPermanentAndMessagesAreNotParsed() {
        assertEquals(SyncFailureKind.UNKNOWN, SyncFailures.classify(http(400)))
        assertEquals(SyncFailureKind.UNKNOWN, SyncFailures.classify(http(418, "PGRST999")))
        // Old substring heuristics: "400"/"409"/"conflict" in free text no longer decide anything.
        assertEquals(SyncFailureKind.UNKNOWN, SyncFailures.classify(IllegalStateException("id 400-409 conflict 23514")))
        assertFalse(SyncFailureKind.UNKNOWN.transient)
        assertTrue(SyncFailureKind.RATE_LIMITED.transient)
        assertTrue(SyncFailureKind.SERVER.transient)
        assertTrue(SyncFailureKind.NETWORK.transient)
    }

    @Test fun backendErrorKeepsOnlyStatusCodeAndRetryAfter() {
        val body = """{"code":"23514","message":"weight_grams 73500 violates","details":"token eyJabc","hint":null}"""
        val error = SyncHttpException.from(400, body, " 30 ")
        assertEquals(400, error.status); assertEquals("23514", error.code); assertEquals(30L, error.retryAfterSeconds)
        assertEquals("HTTP 400 (23514)", error.message)
        for (leak in listOf("73500", "eyJ", "weight", "violates")) assertFalse(error.message!!.contains(leak))
        assertNull(SyncHttpException.from(500, "<html>proxy error 73500</html>").code)
        assertNull(SyncHttpException.from(400, """{"code":"23514; drop table"}""").code)
    }

    @Test fun storedOutboxErrorsAreSanitizedAndKeepResolutionPrefix() {
        val conflict = SyncFailures.outboxError(SyncFailureKind.CONFLICT, http(409, "23505"))
        assertTrue(conflict.startsWith("Conflict"))
        assertEquals("Conflict: CONFLICT (HTTP 409, 23505)", conflict)
        assertEquals("Quarantined: VALIDATION (HTTP 400, 23514)", SyncFailures.outboxError(SyncFailureKind.VALIDATION, http(400, "23514")))
        assertEquals("Pending: NETWORK", SyncFailures.outboxError(SyncFailureKind.NETWORK, IOException("host secret.example 73500")))
        assertEquals("Pending: RATE_LIMITED (HTTP 429)", SyncFailures.outboxError(SyncFailureKind.RATE_LIMITED, http(429)))
        assertEquals("Retrying: UNKNOWN", SyncFailures.outboxError(SyncFailureKind.UNKNOWN, IllegalStateException("raw eyJ token")))
    }
}

/** R4.1 secondary corrections: typed protocol/capability errors, retryable transactions, stored-text hygiene. */
class SyncFailureClassificationR41Test {
    @Test fun protocolCapabilityAndRetryableTransactionKinds() {
        assertEquals(SyncFailureKind.PROTOCOL, SyncFailures.classify(SyncProtocolException("upsert representation")))
        assertEquals(SyncFailureKind.COMPATIBILITY, SyncFailures.classify(SyncCapabilityException("put_training_graph_v3")))
        assertEquals(SyncFailureKind.CONFLICT, SyncFailures.classify(SyncRemoteDiffersException()))
        assertEquals(SyncFailureKind.RETRYABLE_TRANSACTION, SyncFailures.classify(SyncHttpException(409, "40001")))
        assertEquals(SyncFailureKind.RETRYABLE_TRANSACTION, SyncFailures.classify(SyncHttpException(500, "40P01")))
        assertTrue(SyncFailureKind.RETRYABLE_TRANSACTION.transient)
        assertFalse(SyncFailureKind.PROTOCOL.transient); assertFalse(SyncFailureKind.COMPATIBILITY.transient)
        // A malformed body is a protocol failure, never a permanent payload rejection.
        assertNotEquals(SyncFailureKind.VALIDATION, SyncFailures.classify(SyncProtocolException("x", JSONException("bad"))))
        // Structured 401, not message text.
        assertEquals(SyncFailureKind.AUTHENTICATION, SyncFailures.classify(SyncHttpException(401, "PGRST301")))
        assertEquals(SyncFailureKind.UNKNOWN, SyncFailures.classify(IllegalStateException("contains 401 and PGRST301")))
    }

    @Test fun persistedCodesAreValidatedEvenForHandBuiltExceptions() {
        assertEquals("Pending: SERVER (HTTP 503)", SyncFailures.outboxError(SyncFailureKind.SERVER, SyncHttpException(503, "bad code; drop")))
        assertEquals("Retrying: UNKNOWN", SyncFailures.outboxError(SyncFailureKind.UNKNOWN, SyncHttpException(999, "23514")))
        assertEquals("Pending: COMPATIBILITY", SyncFailures.outboxError(SyncFailureKind.COMPATIBILITY, SyncCapabilityException("v3")))
    }

    @Test fun legacyStoredTextIsNormalized() {
        assertEquals("Conflict: CONFLICT", SyncFailures.sanitizeStored("Conflict: Account write failed (409): {\"weight\":73500,\"token\":\"eyJ\"}"))
        assertEquals("Quarantined: UNKNOWN", SyncFailures.sanitizeStored("Quarantined: Account write failed (400): {\"note\":\"private\"}"))
        assertEquals("Retrying: UNKNOWN", SyncFailures.sanitizeStored("Interrupted response with eyJ token"))
        assertEquals("Conflict: CONFLICT (HTTP 409, 23505)", SyncFailures.sanitizeStored("Conflict: CONFLICT (HTTP 409, 23505)"))
        assertEquals(SyncFailures.REMOTE_DIFFERS, SyncFailures.sanitizeStored(SyncFailures.REMOTE_DIFFERS))
        assertNull(SyncFailures.sanitizeStored(null))
        assertEquals("Server response could not be verified; changes are kept", SyncFailures.describe(SyncProtocolException("x")))
        assertEquals("Cloud Sync needs a server update; changes are kept", SyncFailures.describe(SyncCapabilityException("v3")))
    }

    @Test fun graphReceiptDecodingIsStrict() {
        assertEquals(GraphCommit(3, false), parseGraphCommit("""{"revision":3,"replayed":false}"""))
        assertEquals(GraphCommit(2, true), parseGraphCommit("""{"revision":2,"replayed":true}"""))
        for (bad in listOf("", "null", "3", "{}", """{"revision":0,"replayed":false}""", """{"revision":"3","replayed":false}""", """{"revision":3}""", "<html>"))
            assertTrue(bad, runCatching { parseGraphCommit(bad) }.exceptionOrNull() is SyncProtocolException)
    }
}
