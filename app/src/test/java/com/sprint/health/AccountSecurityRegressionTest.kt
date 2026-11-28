package com.sprint.health

import com.sprint.health.data.account.*
import com.sprint.health.data.repository.StepGoalRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class AccountSecurityRegressionTest {
    @Test fun unresolvedHasNoScope() {
        val coordinator = AccountScopeCoordinator()
        assertEquals(AccountLifecycle.Unresolved, coordinator.lifecycle.value)
        assertNull(coordinator.activeDatabase())
        assertNull(coordinator.activeHydrationRepository)
    }
    @Test fun signedOutHasNoScope() {
        val coordinator = AccountScopeCoordinator()
        coordinator.signOut()
        assertEquals(AccountLifecycle.SignedOut, coordinator.lifecycle.value)
        assertNull(coordinator.currentScope())
    }
    @Test fun failedInitializationCannotPublishDependencies() {
        val coordinator = AccountScopeCoordinator()
        assertTrue(runCatching { coordinator.switchToAccount("a") }.isFailure)
        assertEquals(AccountLifecycle.Failed("a"), coordinator.lifecycle.value)
        assertNull(coordinator.activeDatabase())
        assertNull(coordinator.activeWorkoutRepository)
        assertNull(coordinator.activeProfileRepository)
    }
    @Test fun invalidationIsIdempotent() {
        val lease = AccountLease("a", 1)
        lease.invalidate(); lease.invalidate()
        assertTrue(runCatching { lease.requireActive() }.exceptionOrNull() is CancellationException)
    }
    @Test fun capabilityRejectsDifferentOwner() {
        assertTrue(runCatching { AccountLease("a", 1).requireActive("b") }.isFailure)
    }
    @Test fun newGenerationDoesNotReactivateOldCapability() {
        val old = AccountLease("a", 1); old.invalidate()
        AccountLease("a", 2).requireActive()
        assertTrue(runCatching { old.requireActive() }.isFailure)
    }
    @Test fun revokedOperationNeverStarts() = runTest {
        val lease = AccountLease("a", 1); lease.invalidate()
        var invoked = false
        assertTrue(runCatching { lease.run { invoked = true } }.isFailure)
        assertFalse(invoked)
    }
    @Test fun nonCooperativeDelayedResultIsRejected() = runBlocking {
        val lease = AccountLease("a", 1)
        val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val result = async { runCatching { lease.run { withContext(NonCancellable) { started.complete(Unit); release.await(); "private a" } } } }
        started.await(); lease.invalidate(); release.complete(Unit)
        assertTrue(result.await().isFailure)
    }
    @Test fun delayedFlowCannotPublishAfterInvalidation() = runBlocking {
        val lease = AccountLease("a", 1)
        val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val values = mutableListOf<String>()
        val result = async { runCatching { lease.guardFlow(flow { withContext(NonCancellable) { started.complete(Unit); release.await() }; emit("private a") }).toList(values) } }
        started.await(); lease.invalidate(); release.complete(Unit); assertTrue(result.await().exceptionOrNull() is CancellationException)
        assertTrue(values.isEmpty())
    }

    @Test fun revokedLeaseNeverStartsFlowCollection() = runBlocking {
        val lease = AccountLease("a", 1)
        val guarded = lease.guardFlow(flow<Int> { error("Revoked upstream collected") })
        lease.invalidate()
        assertTrue(runCatching { guarded.collect() }.exceptionOrNull() is CancellationException)
    }

    @Test fun revocationCancelsIdleUpstreamAndWaitsForItsCleanup() = runBlocking {
        withTimeout(5000) {
            val lease = AccountLease("a", 1)
            val entered = CompletableDeferred<Unit>()
            val cleaning = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            val collector = async {
                runCatching {
                    lease.guardFlow(flow<Int> {
                        entered.complete(Unit)
                        try { awaitCancellation() } finally {
                            cleaning.complete(Unit)
                            withContext(NonCancellable) { finish.await() }
                        }
                    }).collect()
                }
            }
            try {
                entered.await()
                lease.invalidate()
                cleaning.await()
                val idle = async(start = CoroutineStart.UNDISPATCHED) { lease.awaitIdle() }
                assertFalse(idle.isCompleted)
                finish.complete(Unit)
                idle.await()
                assertTrue(collector.await().exceptionOrNull() is CancellationException)
            } finally { finish.complete(Unit); collector.cancel() }
        }
    }

    @Test fun cancellingOneCollectorKeepsAccountLeaseActive() = runBlocking {
        withTimeout(5000) {
            val lease = AccountLease("a", 2)
            val entered = CompletableDeferred<Unit>()
            val stopped = CompletableDeferred<Unit>()
            val collector = launch {
                lease.guardFlow(flow<Int> {
                    entered.complete(Unit)
                    try { awaitCancellation() } finally { stopped.complete(Unit) }
                }).collect()
            }
            entered.await()
            collector.cancelAndJoin()
            stopped.await()
            assertEquals(listOf(7), lease.guardFlow(flowOf(7)).toList())
            lease.invalidate()
        }
    }

    @Test fun bindSessionEnforcesExpectedGeneration() {
        val lease = AccountLease("a", 1)
        lease.bindSession("a", "token1", expectedGeneration = 1)
        lease.requireToken("token1")
        val failure = runCatching {
            lease.bindSession("a", "token2", expectedGeneration = 2)
        }
        assertTrue(failure.isFailure)
        assertTrue(failure.exceptionOrNull()?.message?.contains("Account lease generation mismatch") == true)
        lease.requireToken("token1")
    }

    @Test fun updateAccessTokenEnforcesExpectedGeneration() {
        val lease = AccountLease("a", 3)
        lease.updateAccessToken("a", "token1", expectedGeneration = 3)
        lease.requireToken("token1")
        val failure = runCatching {
            lease.updateAccessToken("a", "token2", expectedGeneration = 2)
        }
        assertTrue(failure.isFailure)
        lease.requireToken("token1")
    }
}
