package com.sprint.health

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.data.adoption.LegacyDataSummary
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.data.sync.SyncStatus
import com.sprint.health.feature.auth.WelcomeScreen
import com.sprint.health.feature.profile.ProfileScreen
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class Phase4Package3ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("mkdir -p /sdcard/Download/phase-4-package-3").close()
        uiAutomation.executeShellCommand("cmd uimode night yes").close()
        uiAutomation.executeShellCommand("settings put system font_scale 1.0").close()
        Thread.sleep(500)
    }

    @After
    fun tearDown() {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("cmd uimode night yes").close()
        uiAutomation.executeShellCommand("settings put system font_scale 1.0").close()
        Thread.sleep(300)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(800)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), "phase-4-package-3").apply { mkdirs() }
        val localFile = File(dir, "$name.png")
        FileOutputStream(localFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }

        try {
            val downloadDir = File("/sdcard/Download/phase-4-package-3").apply { mkdirs() }
            val downloadFile = File(downloadDir, "$name.png")
            FileOutputStream(downloadFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {}
        Thread.sleep(300)
    }

    @Test
    fun captureAllPhase4Package3Screenshots() {
        var screenState by mutableStateOf("01-profile-cloud-sync-disabled")

        val athleteSession = AuthSession(
            userId = "00000000-0000-0000-0000-000000000001",
            email = "alex.rivera@sprint-health.org",
            accessToken = "mock_access_token_123",
            refreshToken = "mock_refresh_token_123",
            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000) + 3600
        )

        val completedProfile = UserProfile(
            id = "00000000-0000-0000-0000-000000000001",
            displayName = "Alex Rivera",
            dateOfBirth = "1996-08-24",
            heightMm = 1820,
            preferredUnits = "METRIC",
            fitnessGoals = listOf(FitnessGoalIds.BUILD_STRENGTH, FitnessGoalIds.IMPROVE_ENDURANCE),
            weeklyWorkoutTarget = 4,
            onboardingCompleted = true,
            recordVersion = 2
        )

        val sampleLegacySummary = LegacyDataSummary(
            stepGoalsCount = 2,
            hydrationGoalsCount = 1,
            hydrationEntriesCount = 8,
            weightEntriesCount = 5,
            workoutSessionsCount = 4,
            customRoutinesCount = 2,
            totalCount = 22
        )

        compose.setContent {
            SprintTheme {
                val scrollState = rememberScrollState()

                androidx.compose.runtime.LaunchedEffect(screenState) {
                    when (screenState) {
                        "01-profile-cloud-sync-disabled",
                        "03-profile-cloud-sync-enabled",
                        "04-syncing-state",
                        "07-legacy-data-adopted-success",
                        "11-porcelain-light-theme-sync",
                        "12-increased-font-scale-sync" -> scrollState.scrollTo(1300)
                        "05-legacy-data-detected-banner" -> scrollState.scrollTo(900)
                        "08-data-export-card" -> scrollState.scrollTo(2000)
                        else -> scrollState.scrollTo(0)
                    }
                }

                when (screenState) {
                    "01-profile-cloud-sync-disabled" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = false,
                            syncStatus = SyncStatus.DISABLED,
                            isLegacyAdopted = true,
                            scrollState = scrollState
                        )
                    }
                    "02-sync-consent-dialog" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = false,
                            syncStatus = SyncStatus.DISABLED,
                            showInitialSyncConsentDialog = true,
                            scrollState = scrollState
                        )
                    }
                    "03-profile-cloud-sync-enabled" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            lastSyncTimestampEpochMs = System.currentTimeMillis() - 120_000,
                            pendingMutationsCount = 0,
                            scrollState = scrollState
                        )
                    }
                    "04-syncing-state" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.SYNCING,
                            lastSyncTimestampEpochMs = System.currentTimeMillis() - 3600_000,
                            pendingMutationsCount = 4,
                            scrollState = scrollState
                        )
                    }
                    "05-legacy-data-detected-banner" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            legacyDataSummary = sampleLegacySummary,
                            isLegacyAdopted = false,
                            scrollState = scrollState
                        )
                    }
                    "06-legacy-data-adoption-confirm-dialog" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            legacyDataSummary = sampleLegacySummary,
                            isLegacyAdopted = false,
                            showInitialAdoptionDialog = true,
                            scrollState = scrollState
                        )
                    }
                    "07-legacy-data-adopted-success" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            lastSyncTimestampEpochMs = System.currentTimeMillis() - 30_000,
                            legacyDataSummary = null,
                            isLegacyAdopted = true,
                            scrollState = scrollState
                        )
                    }
                    "08-data-export-card" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            scrollState = scrollState
                        )
                    }
                    "09-delete-account-dialog" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            showInitialDeleteDialog = true,
                            scrollState = scrollState
                        )
                    }
                    "10-post-deletion-welcome-screen" -> {
                        WelcomeScreen(
                            onNavigateToRegister = {},
                            onNavigateToLogin = {},
                            onGoogleSignIn = {},
                            onContinueAsGuest = {}
                        )
                    }
                    "11-porcelain-light-theme-sync" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            lastSyncTimestampEpochMs = System.currentTimeMillis() - 60_000,
                            scrollState = scrollState
                        )
                    }
                    "12-increased-font-scale-sync" -> {
                        ProfileScreen(
                            session = athleteSession,
                            profile = completedProfile,
                            isGuest = false,
                            onBack = {},
                            onNavigateToDataSources = {},
                            onSignOut = {},
                            onSignIn = {},
                            isSyncEnabled = true,
                            syncStatus = SyncStatus.IDLE,
                            lastSyncTimestampEpochMs = System.currentTimeMillis() - 60_000,
                            scrollState = scrollState
                        )
                    }
                }
            }
        }

        // 01 - Profile Cloud Sync Disabled
        screenState = "01-profile-cloud-sync-disabled"
        compose.waitForIdle()
        capture("01-profile-cloud-sync-disabled")

        // 02 - Sync Consent Dialog
        screenState = "02-sync-consent-dialog"
        compose.waitForIdle()
        capture("02-sync-consent-dialog")

        // 03 - Profile Cloud Sync Enabled
        screenState = "03-profile-cloud-sync-enabled"
        compose.waitForIdle()
        capture("03-profile-cloud-sync-enabled")

        // 04 - Syncing State
        screenState = "04-syncing-state"
        compose.waitForIdle()
        capture("04-syncing-state")

        // 05 - Legacy Data Detected Banner
        screenState = "05-legacy-data-detected-banner"
        compose.waitForIdle()
        capture("05-legacy-data-detected-banner")

        // 06 - Legacy Data Adoption Confirm Dialog
        screenState = "06-legacy-data-adoption-confirm-dialog"
        compose.waitForIdle()
        capture("06-legacy-data-adoption-confirm-dialog")

        // 07 - Legacy Data Adopted Success
        screenState = "07-legacy-data-adopted-success"
        compose.waitForIdle()
        capture("07-legacy-data-adopted-success")

        // 08 - Data Export Card
        screenState = "08-data-export-card"
        compose.waitForIdle()
        capture("08-data-export-card")

        // 09 - Delete Account Dialog
        screenState = "09-delete-account-dialog"
        compose.waitForIdle()
        capture("09-delete-account-dialog")

        // 10 - Post Deletion Welcome Screen
        screenState = "10-post-deletion-welcome-screen"
        compose.waitForIdle()
        capture("10-post-deletion-welcome-screen")

        // 11 - Porcelain Light Theme
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night no")
            .close()
        Thread.sleep(600)
        screenState = "11-porcelain-light-theme-sync"
        compose.waitForIdle()
        capture("11-porcelain-light-theme-sync")

        // Reset night mode
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night yes")
            .close()
        Thread.sleep(300)

        // 12 - Increased Font Scale (1.3x)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.3")
            .close()
        Thread.sleep(600)
        screenState = "12-increased-font-scale-sync"
        compose.waitForIdle()
        capture("12-increased-font-scale-sync")

        // Reset font scale
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.0")
            .close()
        Thread.sleep(300)
    }
}
