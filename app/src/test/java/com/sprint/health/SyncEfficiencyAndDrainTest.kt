package com.sprint.health

import com.sprint.health.data.sync.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/**
 * Phase 9 R5 (F-11 / F-16): retryability classification and sync efficiency unit checks.
 */
class SyncEfficiencyAndDrainTest {

    @Test
    fun retryableFailureClassificationMatchesTransientPolicy() {
        assertTrue(SyncFailures.toResult(IOException("offline")).isRetryable)
        assertTrue(SyncFailures.toResult(SyncHttpException(429, retryAfterSeconds = 15)).isRetryable)
        assertTrue(SyncFailures.toResult(SyncHttpException(503)).isRetryable)
        assertTrue(SyncFailures.toResult(SyncHttpException(500, code = "40001")).isRetryable)

        assertFalse(SyncFailures.toResult(SyncHttpException(400, code = "23514")).isRetryable)
        assertFalse(SyncFailures.toResult(SyncHttpException(409, code = "23505")).isRetryable)
        assertFalse(SyncFailures.toResult(UnauthorizedException()).isRetryable)
        assertFalse(SyncFailures.toResult(MalformedServerRecordException("bad")).isRetryable)
    }

    @Test
    fun retryDeadlinePreservesServerDelaysLongerThanOneHourAndSaturates() {
        val now = 1_000_000L
        assertEquals(now + 7_200_000L, retryAfterDeadline(now, 7200))
        assertEquals(now, retryAfterDeadline(now, 0))
        assertTrue(retryAfterDeadline(now, Long.MAX_VALUE) > Long.MAX_VALUE - 1000L)
    }
}
