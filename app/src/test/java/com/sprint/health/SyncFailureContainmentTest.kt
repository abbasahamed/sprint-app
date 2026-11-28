package com.sprint.health

import com.sprint.health.data.account.AccountLease
import com.sprint.health.data.sync.MalformedServerRecordException
import com.sprint.health.data.sync.SyncFailures
import com.sprint.health.data.sync.SyncResult
import com.sprint.health.data.sync.SyncStatus
import com.sprint.health.data.sync.UnauthorizedException
import com.sprint.health.feature.profile.containAccountOperation
import com.sprint.health.feature.profile.runSyncOperation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONException
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/** F-05: operation-level containment, cancellation propagation and redaction. */
class SyncFailureContainmentTest {

    @Test fun expectedFailuresBecomeResults() {
        for (error in listOf(IOException("offline"), JSONException("bad"), MalformedServerRecordException("x"),
            IllegalStateException("Account write failed (500): {}"), android.database.SQLException("disk"))) {
            val result = SyncFailures.contain<Int> { throw error }
            assertSame(error, result.exceptionOrNull())
        }
        assertEquals(3, SyncFailures.contain { Result.success(3) }.getOrThrow())
    }

    @Test fun cancellationAndLeaseRevocationPropagate() {
        val cancelled = runCatching { SyncFailures.contain<Int> { throw CancellationException("Account scope invalidated") } }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        val lease = AccountLease("user-a", 1).also { it.invalidate() }
        val revoked = runCatching { SyncFailures.contain<Unit> { lease.requireActive(); Result.success(Unit) } }
        assertTrue(revoked.exceptionOrNull() is CancellationException)
    }

    @Test fun fatalErrorsAreNotCaught() {
        val error = runCatching { SyncFailures.contain<Int> { throw StackOverflowError() } }.exceptionOrNull()
        assertTrue(error is StackOverflowError)
        assertTrue(runCatching { containAccountOperation { throw OutOfMemoryError("synthetic") } }.exceptionOrNull() is OutOfMemoryError)
    }

    @Test fun failureDescriptionsNeverLeakBodiesValuesOrTokens() {
        val secretBody = IllegalStateException("Account write failed (400): {\"weight_grams\":73500,\"access_token\":\"eyJabc\",\"id\":\"rec-42\"}")
        val text = SyncFailures.describe(secretBody)
        assertEquals("Server rejected the request (HTTP 400)", text)
        for (leak in listOf("73500", "eyJ", "rec-42", "weight")) assertFalse(text.contains(leak))
        assertEquals("Server returned a record Sprint cannot apply",
            SyncFailures.describe(MalformedServerRecordException("invalid created_at", IllegalArgumentException("2026-bad"))))
        assertEquals("Authentication required", SyncFailures.describe(UnauthorizedException()))
        assertEquals("Sync failed (JSONException)", SyncFailures.describe(JSONException("value 73500 at weight")))
    }

    @Test fun networkClassificationFollowsCauseChain() {
        val wrapped = RuntimeException("wrapper", java.net.UnknownHostException("host"))
        assertTrue(SyncFailures.isNetwork(wrapped))
        val failure: SyncResult.Failure = SyncFailures.toResult(wrapped)
        assertTrue(failure.isNetworkError)
        assertEquals("Network unavailable", failure.message)
        assertFalse(SyncFailures.toResult(MalformedServerRecordException("x")).isNetworkError)
    }

    @Test fun syncStatusAlwaysLeavesLoadingState() {
        val seen = mutableListOf<SyncStatus>()
        assertEquals(SyncStatus.SUCCESS, runSyncOperation({ seen += it }) { SyncStatus.SUCCESS })
        assertEquals(listOf(SyncStatus.SYNCING, SyncStatus.SUCCESS), seen)

        seen.clear()
        assertEquals(SyncStatus.ERROR, runSyncOperation({ seen += it }) { throw IOException("offline") })
        assertEquals(listOf(SyncStatus.SYNCING, SyncStatus.ERROR), seen)

        seen.clear()
        val cancelled = runCatching { runSyncOperation({ seen += it }) { throw CancellationException("revoked") } }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
        assertEquals(listOf(SyncStatus.SYNCING, SyncStatus.ERROR), seen)
    }

    @Test fun exportAndAdoptionFailuresReportInsteadOfThrowing() {
        var reported: Exception? = null
        val result = containAccountOperation(onFailure = { reported = it }) { throw IOException("No space left on device") }
        assertNull(result)
        assertTrue(reported is IOException)
        assertEquals("ok", containAccountOperation { "ok" })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun leaseScopeSurvivesAnUncontainedFailureAsLastResort() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val thread = Thread.currentThread()
        val previous = thread.uncaughtExceptionHandler
        val uncaught = mutableListOf<Throwable>()
        thread.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, e -> uncaught += e }
        try {
            val lease = AccountLease("user-a", 1)
            lease.scope.launch { throw IllegalStateException("missed failure") }
            var ranAfter = false
            lease.scope.launch { ranAfter = true }
            assertTrue(ranAfter)
            assertTrue(uncaught.isEmpty())
            lease.invalidate()
        } finally {
            thread.uncaughtExceptionHandler = previous
            Dispatchers.resetMain()
        }
    }
}
