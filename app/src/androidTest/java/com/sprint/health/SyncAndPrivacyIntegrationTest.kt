package com.sprint.health

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sprint.health.data.account.AccountScopeCoordinator
import com.sprint.health.data.account.SharedPreferencesAccountProfileRepository
import com.sprint.health.data.adoption.LegacyDataAdoptionManager
import com.sprint.health.data.auth.AuthRepository
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.EncryptedSessionStore
import com.sprint.health.data.auth.RealSupabaseAuthService
import com.sprint.health.data.local.SprintDatabase
import com.sprint.health.data.local.entity.HydrationEntryEntity
import com.sprint.health.data.local.entity.StepGoalEntity
import com.sprint.health.data.local.entity.WorkoutRoutineEntity
import com.sprint.health.data.local.entity.WorkoutSessionEntity
import com.sprint.health.data.privacy.AccountDeletionManager
import com.sprint.health.data.privacy.DataExportManager
import com.sprint.health.data.sync.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SyncAndPrivacyIntegrationTest {

    private lateinit var context: Context
    private val testUserId = "test_user_sync_${UUID.randomUUID().toString().take(8)}"
    private lateinit var coordinator: AccountScopeCoordinator

    private class TestSyncService : SupabaseSyncService {
        override val isConfigured: Boolean = true
        val pushedTables = mutableMapOf<String, MutableList<JSONObject>>()
        var accountDeleted = false

        override suspend fun upsertRecords(
            tableName: String,
            records: List<JSONObject>,
            accessToken: String
        ): Result<JSONArray> {
            pushedTables.computeIfAbsent(tableName) { mutableListOf() }.addAll(records)
            val arr = JSONArray()
            records.forEach { arr.put(it) }
            return Result.success(arr)
        }

        override suspend fun pullRecords(
            tableName: String,
            userId: String,
            updatedAfterIso: String?,
            accessToken: String
        ): Result<JSONArray> {
            return Result.success(JSONArray())
        }

        override suspend fun deleteUserAccount(accessToken: String): Result<Unit> {
            accountDeleted = true
            return Result.success(Unit)
        }
    }

    private val testSyncService = TestSyncService()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        coordinator = AccountScopeCoordinator(context, testSyncService)
        coordinator.switchToAccount(testUserId)
        coordinator.requireScope(testUserId).profile.setSyncEnabled(true)
        coordinator.requireScope(testUserId).lease.bindSession(testUserId, "test-token")
    }

    @After
    fun tearDown() {
        coordinator.signOut()
        SprintDatabase.closeAccount(testUserId)
        val hash = SprintDatabase.hashAccountId(testUserId)
        context.deleteDatabase("sprint_health_user_$hash.db")
    }

    @Test
    fun mutationsEnqueueIntoSyncOutbox_andPushClearsOutbox() {
        runBlocking {
            val db = coordinator.activeDatabase()
            assertNotNull("Active database must be available", db)
            val syncRepo = coordinator.activeSyncRepository
            assertNotNull("Active sync repository must be available", syncRepo)

            // 1. Record body weight entry
            val weightRepo = coordinator.activeBodyWeightRepository
            assertNotNull(weightRepo)
            val weightResult = weightRepo!!.addRecord(
                weightGrams = 74500,
                measuredAt = Instant.now()
            )
            assertTrue(weightResult.isSuccess)

            // 2. Record hydration entry
            val hydrationRepo = coordinator.activeHydrationRepository
            assertNotNull(hydrationRepo)
            val hydResult = hydrationRepo!!.addEntry(amountMl = 350)
            assertTrue(hydResult.isSuccess)

            // 3. Set step goal
            val stepGoalRepo = coordinator.activeStepGoalRepository
            assertNotNull(stepGoalRepo)
            val sgResult = stepGoalRepo!!.setGoal(targetSteps = 12500L, effectiveDate = LocalDate.now())
            assertTrue(sgResult.isSuccess)

            // 4. Verify mutations exist in outbox
            val pendingCount = syncRepo!!.getPendingCount()
            assertTrue("Outbox should have at least 3 pending mutations (got $pendingCount)", pendingCount >= 3)

            // 5. Push mutations via SyncRepository
            val pushResult = syncRepo.pushPendingMutations(testUserId, "test-token")
            assertTrue(pushResult.isSuccess)
            val pushedCount = pushResult.getOrThrow()
            assertTrue(pushedCount >= 3)

            // 6. Verify outbox is cleared
            val remaining = syncRepo.getPendingCount()
            assertEquals(0, remaining)
            assertTrue(testSyncService.pushedTables.containsKey("user_body_weight_entries"))
            assertTrue(testSyncService.pushedTables.containsKey("user_hydration_entries"))
            assertTrue(testSyncService.pushedTables.containsKey("user_step_goals"))
        }
    }

    @Test
    fun legacyDataAdoption_movesRecordsIntoAccountDatabase() {
        runBlocking {
            val legacyDb = SprintDatabase.createInMemory(context)
            try {
            val accountDb = coordinator.activeDatabase()!!
            val profileRepo = coordinator.activeProfileRepository!!

            // Seed legacy DB with an unlinked record
            val legacyGoalId = "legacy-sg-${UUID.randomUUID()}"
            legacyDb.stepGoalDao().insertGoal(
                StepGoalEntity(
                    id = legacyGoalId,
                    targetSteps = 11000L,
                    effectiveDate = "2026-11-15",
                    createdAt = System.currentTimeMillis(),
                    timeZoneId = "UTC"
                )
            )

            val adoptionManager = LegacyDataAdoptionManager(legacyDb, accountDb, profileRepo, coordinator.requireScope(testUserId).lease)
            val summary = adoptionManager.checkAvailableLegacyData()
            assertTrue(summary.hasDataToAdopt)
            assertTrue(summary.stepGoalsCount >= 1)

            val adoptResult = adoptionManager.adoptLegacyData(testUserId)
            assertTrue(adoptResult.isSuccess)
            assertTrue(profileRepo.isLegacyDataAdopted())

            // Verify the record now exists in the account database
            val adoptedRecord = accountDb.stepGoalDao().getAllGoals().firstOrNull { it.id == legacyGoalId }
            assertNotNull(adoptedRecord)
            assertEquals(11000L, adoptedRecord!!.targetSteps)

            assertTrue(legacyDb.stepGoalDao().getAllGoals().isEmpty())
            } finally { legacyDb.close() }
        }
    }

    @Test
    fun dataExportManager_generatesValidArchiveFile() {
        runBlocking {
            val accountDb = coordinator.activeDatabase()!!
            val profileRepo = coordinator.activeProfileRepository!!

            val exportManager = DataExportManager(context, accountDb, profileRepo)
            val exportFile = exportManager.exportToFile()

            assertTrue(exportFile.exists())
            assertTrue(exportFile.length() > 0)
            val text = exportFile.readText()
            val json = JSONObject(text)
            assertEquals(1, json.getInt("schemaVersion"))
            assertEquals("Sprint", json.getString("app"))
            assertTrue(json.has("health"))
            assertTrue(json.has("training"))

            exportFile.delete()
        }
    }

    @Test
    fun accountDeletion_purgesLocalDatabaseAndPreferences() {
        runBlocking {
            val accountDb = coordinator.activeDatabase()!!
            accountDb.openHelper.writableDatabase // Ensures physical file creation on disk
            val sessionStore = com.sprint.health.data.auth.InMemorySessionStore()
            sessionStore.saveSession(AuthSession(testUserId, "security@example.test", "test-token", "test-refresh", System.currentTimeMillis()/1000 + 3600))
            val authService = object : com.sprint.health.data.auth.SupabaseAuthService by RealSupabaseAuthService(com.sprint.health.data.auth.SupabaseConfig.Unconfigured) {
                override val isConfigured = true
                override suspend fun fetchProfile(userId: String, accessToken: String) = Result.success<com.sprint.health.data.auth.UserProfile?>(com.sprint.health.data.auth.UserProfile(userId, onboardingCompleted = true))
            }
            val authRepo = AuthRepository(authService, sessionStore, coordinator)
            authRepo.initialize()
            val deletionManager = AccountDeletionManager(authRepo, testSyncService)

            val dbHash = SprintDatabase.hashAccountId(testUserId)
            val dbFile = context.getDatabasePath("sprint_health_user_$dbHash.db")
            assertTrue("Account database file must exist before deletion", dbFile.exists())

            val result = deletionManager.deleteAccount(testUserId, "test-token")
            assertTrue(result.isSuccess)
            assertTrue(testSyncService.accountDeleted)
            assertFalse("Account database file must be erased after deletion", dbFile.exists())
        }
    }
}
