package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class HealthNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<DemoActivity>()

    private fun clickSafely(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performScrollTo().performTouchInput {
            click(topCenter)
        }
        compose.waitForIdle()
    }

    @Test
    fun testAllEightHealthDetailRoutesAndBackNavigation() {
        // 1. Navigate to Health tab
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 1: Steps
        clickSafely(hasText("Steps", ignoreCase = false))
        compose.onNodeWithText("Activity & Movement").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 2: Distance
        clickSafely(hasText("Distance"))
        compose.onNodeWithText("Today's distance").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 3: Active energy
        clickSafely(hasText("Active energy"))
        compose.onNodeWithText("Today's active energy").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 4: Active time
        clickSafely(hasText("Active time"))
        compose.onNodeWithText("Today's active time").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 5: Active days
        clickSafely(hasText("Active days"))
        compose.onNodeWithText("Weekly active days").assertExists()
        compose.onNodeWithText("0 of 3 recorded days").assertExists()
        compose.onNodeWithText("3 of 7 days").assertExists()
        compose.onNodeWithText("26,452").assertExists()
        compose.onNodeWithText("8,817 steps").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 6: Sleep
        clickSafely(hasText("Sleep"))
        compose.onNodeWithText("Time asleep").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 7: Hydration
        clickSafely(hasText("Hydration"))
        compose.onNodeWithText("Today's water intake").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Route 8: Weight
        clickSafely(hasText("Weight"))
        compose.onNodeWithText("Latest recorded weight").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()
    }

    @Test
    fun testHomeHealthHighlightNavigation() {
        // On Home screen
        compose.onNodeWithText("Activity").assertExists()

        // Tap Sleep highlight card
        clickSafely(hasText("Sleep"))
        compose.onNodeWithText("Time asleep").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Activity").assertExists()

        // Tap Active days highlight card
        clickSafely(hasText("Active days"))
        compose.onNodeWithText("Weekly active days").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Activity").assertExists()
    }
}
