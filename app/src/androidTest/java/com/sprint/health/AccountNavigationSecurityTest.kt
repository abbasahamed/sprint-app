package com.sprint.health

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.auth.*
import com.sprint.health.data.local.SprintDatabase
import androidx.lifecycle.viewModelScope
import com.sprint.health.data.sync.SyncWork
import com.sprint.health.feature.training.TrainingViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import java.util.UUID

class AccountNavigationSecurityTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val a = "navigation_a_${UUID.randomUUID()}"
    private val b = "navigation_b_${UUID.randomUUID()}"
    private val coordinator = AccountScopeCoordinator(context)
    @After fun cleanup() = runBlocking {
        MainActivity.authRepositoryForTest = null
        MainActivity.defaultGuestModeForTest = null
        val active = coordinator.currentScope(); coordinator.signOut(); active?.lease?.closed?.await()
        for (id in listOf(a,b)) context.deleteDatabase("sprint_health_user_${SprintDatabase.hashAccountId(id)}.db")
    }
    @Test fun switchingAndRecreationCannotRestorePreviousAccountNavigation() = runBlocking {
        fun session(id: String) = AuthSession(id,"test@example.test","test-$id","refresh-test",System.currentTimeMillis()/1000+3600)
        val store = InMemorySessionStore().apply { saveSession(session(a)) }
        val service = object : SupabaseAuthService by RealSupabaseAuthService(SupabaseConfig.Unconfigured) {
            override val isConfigured = true
            override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success<UserProfile?>(UserProfile(userId,if(userId==a) "PRIVATE_ACCOUNT_A" else "PRIVATE_ACCOUNT_B",onboardingCompleted=true))
            override suspend fun login(email: String, password: String) = Result.success(session(b))
            override suspend fun signOut(accessToken: String) = Result.success(Unit)
        }
        val auth = AuthRepository(service,store,coordinator)
        auth.awaitInitialization()
        MainActivity.authRepositoryForTest = auth
        MainActivity.defaultGuestModeForTest = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Hi, PRIVATE_ACCOUNT_A").assertExists()
            lateinit var trainingA: TrainingViewModel
            scenario.onActivity { trainingA = it.training; trainingA.setSearchQuery("PRIVATE_QUERY_A") }
            val jobA = trainingA.viewModelScope.coroutineContext[Job]!!
            compose.onNodeWithContentDescription("Health").performClick()
            auth.signOut()
            compose.waitForIdle()
            compose.onNodeWithText("Hi, PRIVATE_ACCOUNT_A").assertDoesNotExist()
            auth.login("b@example.test","test-password").getOrThrow()
            compose.waitForIdle()
            compose.onNodeWithText("Hi, PRIVATE_ACCOUNT_B").assertExists()
            compose.onNodeWithText("Hi, PRIVATE_ACCOUNT_A").assertDoesNotExist()
            withTimeout(10000) { jobA.join() }
            assertTrue(jobA.isCancelled)
            lateinit var trainingB: TrainingViewModel
            scenario.onActivity { trainingB = it.training }
            assertNotSame(trainingA, trainingB)
            assertNotEquals("PRIVATE_QUERY_A", trainingB.uiState.value.searchQuery)
            scenario.recreate()
            compose.onNodeWithText("Hi, PRIVATE_ACCOUNT_B").assertExists()
            scenario.onActivity { assertSame(trainingB, it.training) }
            assertEquals(b,coordinator.requireScope(b).userId)
        }
    }
    @Test fun repeatedRecreationRetainsWorkoutAndInFlightDeliveryUntilLogout() = runBlocking {
        val session = AuthSession(a, "r9@example.test", "synthetic", "synthetic-refresh", System.currentTimeMillis()/1000+3600)
        val store = InMemorySessionStore().apply { saveSession(session) }
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val updates = java.util.concurrent.atomic.AtomicInteger()
        val reads = java.util.concurrent.atomic.AtomicInteger()
        val initial = UserProfile(a, "Synthetic runner", onboardingCompleted = true, recordVersion = 1)
        val service = object : SupabaseAuthService by RealSupabaseAuthService(SupabaseConfig.Unconfigured) {
            override val isConfigured = true
            override suspend fun fetchProfile(userId: String, accessToken: String): Result<UserProfile?> {
                reads.incrementAndGet()
                return Result.success(initial)
            }
            override suspend fun updateProfileWithVersion(profile: UserProfile, expectedVersion: Int, accessToken: String): Result<ProfileUpdateOutcome> {
                updates.incrementAndGet()
                entered.complete(Unit)
                release.await()
                return Result.success(ProfileUpdateOutcome.Acknowledged(profile.copy(recordVersion = expectedVersion + 1)))
            }
            override suspend fun signOut(accessToken: String) = Result.success(Unit)
        }
        val auth = AuthRepository(service, store, coordinator)
        auth.awaitInitialization()
        MainActivity.authRepositoryForTest = auth
        MainActivity.defaultGuestModeForTest = false
        val account = coordinator.requireScope(a)
        val workout = account.workout.startEmptySession("Rotation workout")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithText("Hi, Synthetic runner").assertExists()
            compose.onNodeWithContentDescription("Training").performClick()
            lateinit var training: TrainingViewModel
            lateinit var job: Job
            scenario.onActivity {
                training = it.training
                job = training.viewModelScope.coroutineContext[Job]!!
                training.setSearchQuery("rotation draft")
            }
            withTimeout(10000) { training.uiState.first { it.activeWorkoutSession?.id == workout.id } }
            compose.onNodeWithText("Rotation workout").performClick()
            compose.onNodeWithText("Rotation workout").performClick()
            compose.onNode(hasSetTextAction() and hasText("Rotation workout")).performTextReplacement("Unsubmitted title")
            account.profile.savePendingProfile(initial.copy(displayName = "After rotation")).getOrThrow()
            val worker = async(Dispatchers.IO) {
                SyncWork.execute(context, a, authRepositoryProvider = { auth }, sessionStoreProvider = { store })
            }
            try {
                withTimeout(10000) { entered.await() }
                repeat(2) {
                    scenario.recreate()
                    compose.onNode(hasSetTextAction() and hasText("Unsubmitted title")).assertExists()
                    scenario.onActivity {
                        assertEquals("Unsubmitted title", it.training.uiState.value.workoutTitleDraft)
                        assertSame(training, it.training)
                        assertSame(account, it.accountCoordinator.currentScope())
                        assertEquals("rotation draft", it.training.uiState.value.searchQuery)
                        assertEquals(workout.id, it.training.uiState.value.activeWorkoutSession?.id)
                    }
                }
            } finally { release.complete(Unit) }
            assertEquals(androidx.work.ListenableWorker.Result.success(), withTimeout(10000) { worker.await() })
            assertEquals(1, updates.get())
            assertEquals(1, reads.get())
            assertNull(account.profile.getPendingProfileMutation())
            val oldProfile = account.profile.profile
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            auth.signOut()
            withTimeout(10000) { job.join(); account.lease.closed.await() }
            assertTrue(job.isCancelled)
            assertTrue(runCatching { oldProfile.value }.exceptionOrNull() is CancellationException)
        }
    }
}
