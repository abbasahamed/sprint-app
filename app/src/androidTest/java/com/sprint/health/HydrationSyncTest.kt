package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class HydrationSyncTest {

    @get:Rule
    val compose = createAndroidComposeRule<DemoActivity>()

    private fun clickSafely(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performScrollTo().performTouchInput {
            click(topCenter)
        }
        compose.waitForIdle()
    }

    @Test
    fun testHydrationSynchronizationAcrossHomeAndDetail() {
        // Step 1: Start on Home screen and verify initial hydration state
        compose.onNodeWithText("Activity").assertExists()
        compose.onNode(hasText("Hydration")).performScrollTo().assertExists()

        // Step 2: Navigate to Health Hub
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Step 3: Navigate to Hydration Detail Screen safely
        clickSafely(hasText("Hydration"))
        compose.onNodeWithText("Today's water intake").assertExists()
        compose.onNodeWithText("Today's log").assertExists()

        // Step 4: Verify initial detail intake (1.75 L)
        compose.onNodeWithText("1.75").assertExists()

        // Step 5: Perform Quick Add action (+250 ml)
        compose.onNodeWithText("+250 ml").performClick()
        compose.waitForIdle()

        // Step 6: Verify updated intake in detail screen (2 or 2.0 L)
        compose.onNodeWithText("2").assertExists()
        compose.onNodeWithText("250 ml · Quick add").assertExists()

        // Step 7: Navigate back to Health Hub
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Step 8: Return to Home
        compose.onNodeWithContentDescription("Today").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Activity").assertExists()

        // Step 9: Verify Home screen reflects the synchronized value (2 L and / 2.5 L)
        compose.onNode(hasText("Hydration")).performScrollTo().assertExists()
        compose.onNode(hasText("2 L")).assertExists()
        compose.onNode(hasText("/ 2.5 L")).assertExists()

        // Step 10: Perform Quick Add directly from Home and verify it updates to 2.25 L
        compose.onNode(hasContentDescription("Add 250 milliliters of water")).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("2.25 L")).assertExists()
    }
}
