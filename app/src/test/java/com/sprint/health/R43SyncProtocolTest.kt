package com.sprint.health

import com.sprint.health.data.sync.*
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class R43SyncProtocolTest {
    @Test fun retryAfterSupportsSecondsAndHttpDate() {
        val now = Instant.parse("2015-10-21T07:28:00.300Z")
        assertEquals(28L, parseRetryAfter("28", now))
        assertEquals(28L, parseRetryAfter("Wed, 21 Oct 2015 07:28:28 GMT", now))
        assertEquals(0L, parseRetryAfter("Wed, 21 Oct 2015 07:28:00 GMT", now))
        assertNull(parseRetryAfter("-20", now))
    }

    @Test fun mismatchedServerGraphIsProtocolDisagreement() {
        val error = SyncHttpException(400, "SG001")
        assertEquals(SyncFailureKind.PROTOCOL, SyncFailures.classify(error))
        assertEquals("Pending: PROTOCOL (HTTP 400, SG001)", SyncFailures.outboxError(SyncFailureKind.PROTOCOL, error))
    }
}
