package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.data.sync.ConflictResolution
import com.sprint.health.data.sync.SyncConflictInfo
import com.sprint.health.data.sync.SyncEntityType
import com.sprint.health.data.sync.SyncStatus
import com.sprint.health.feature.profile.ProfileScreen
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SyncConflictUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun conflictCardRenders_andResolutionRequiresExplicitConfirmation() {
        val testSession = AuthSession("u1", "athlete@sprint.org", "tok", "ref", 9999999999L)
        val testProfile = UserProfile("u1", "Athlete", onboardingCompleted = true)
        val conflict = SyncConflictInfo(
            entityType = SyncEntityType.WORKOUT_ROUTINE,
            entityId = "routine-101",
            errorMessage = "Conflict: Remote record is newer",
            lastAttemptEpochMs = System.currentTimeMillis()
        )

        var resolvedResolution: ConflictResolution? = null
        var resolvedConflict: SyncConflictInfo? = null

        compose.setContent {
            SprintTheme {
                ProfileScreen(
                    session = testSession,
                    profile = testProfile,
                    isGuest = false,
                    onBack = {},
                    onNavigateToDataSources = {},
                    onSignOut = {},
                    onSignIn = {},
                    isSyncEnabled = true,
                    syncStatus = SyncStatus.ERROR,
                    conflicts = listOf(conflict),
                    onResolveConflict = { c, r ->
                        resolvedConflict = c
                        resolvedResolution = r
                    }
                )
            }
        }

        // 1. Conflict card is visible with entity type
        compose.onNodeWithText("Sync Conflict").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(SyncEntityType.WORKOUT_ROUTINE).performScrollTo().assertIsDisplayed()

        // 2. Both Keep Local and Accept Cloud buttons are displayed
        compose.onNodeWithText("Keep Local").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Accept Cloud").performScrollTo().assertIsDisplayed()

        // 3. Clicking "Keep Local" does not resolve immediately; it opens the confirmation dialog
        compose.onNodeWithText("Keep Local").performScrollTo().performClick()
        assertNull("Must not resolve before confirmation", resolvedResolution)
        compose.onNodeWithText("Keep Local Changes?").assertIsDisplayed()
        compose.onNodeWithText("Warning: Your local changes will overwrite newer cloud data for ${SyncEntityType.WORKOUT_ROUTINE}. This action cannot be undone.").assertIsDisplayed()

        // 4. Clicking "Cancel" dismisses the dialog without resolving
        compose.onNodeWithText("Cancel").performClick()
        assertNull(resolvedResolution)

        // 5. Clicking "Keep Local" again, then "Confirm" executes resolution
        compose.onNodeWithText("Keep Local").performScrollTo().performClick()
        compose.onNodeWithText("Confirm").performClick()
        assertEquals(ConflictResolution.KEEP_LOCAL, resolvedResolution)
        assertEquals("routine-101", resolvedConflict?.entityId)
    }

    @Test
    fun acceptCloudResolutionRequiresConfirmation() {
        val testSession = AuthSession("u1", "athlete@sprint.org", "tok", "ref", 9999999999L)
        val testProfile = UserProfile("u1", "Athlete", onboardingCompleted = true)
        val conflict = SyncConflictInfo(
            entityType = SyncEntityType.HYDRATION_ENTRY,
            entityId = "hydration-202",
            errorMessage = "Conflict: Remote record is newer",
            lastAttemptEpochMs = System.currentTimeMillis()
        )

        var resolvedResolution: ConflictResolution? = null

        compose.setContent {
            SprintTheme {
                ProfileScreen(
                    session = testSession,
                    profile = testProfile,
                    isGuest = false,
                    onBack = {},
                    onNavigateToDataSources = {},
                    onSignOut = {},
                    onSignIn = {},
                    isSyncEnabled = true,
                    syncStatus = SyncStatus.ERROR,
                    conflicts = listOf(conflict),
                    onResolveConflict = { _, r ->
                        resolvedResolution = r
                    }
                )
            }
        }

        // Click "Accept Cloud" -> opens confirmation dialog
        compose.onNodeWithText("Accept Cloud").performScrollTo().performClick()
        assertNull(resolvedResolution)
        compose.onNodeWithText("Accept Cloud Version?").assertIsDisplayed()

        // Confirm -> executes resolution
        compose.onNodeWithText("Confirm").performClick()
        assertEquals(ConflictResolution.KEEP_REMOTE, resolvedResolution)
    }
}
