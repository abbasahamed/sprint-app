package com.sprint.health

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class NavigationGestureTest {

    @get:Rule
    val compose = createAndroidComposeRule<DemoActivity>()

    @Test
    fun testTapNavigationAcrossAllTabs() {
        // Start on Home
        compose.onNodeWithText("Activity").assertExists()

        // 1. Tap Health
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // 2. Tap Training
        compose.onNodeWithContentDescription("Training").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your training").assertExists()
        compose.onNodeWithText("Workout routines").assertExists()

        // 3. Tap Trends
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Activity patterns & volume", substring = true).assertExists()

        // 4. Return to Home
        compose.onNodeWithContentDescription("Home").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Activity").assertExists()
    }

    @Test
    fun testDragFromHomeToHealth() {
        compose.onNodeWithText("Activity").assertExists()

        // Drag from Home tab rightward into Health
        compose.onNodeWithContentDescription("Home").performTouchInput {
            val start = center
            val end = Offset(start.x + 250f, start.y)
            swipe(start, end, durationMillis = 200)
        }
        compose.waitForIdle()

        // Health screen should be open
        compose.onNodeWithText("Your health").assertExists()
    }

    @Test
    fun testDragFromHealthToTraining() {
        // Navigate to Health first
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // Drag rightward into Training
        compose.onNodeWithContentDescription("Health").performTouchInput {
            val start = center
            val end = Offset(start.x + 250f, start.y)
            swipe(start, end, durationMillis = 200)
        }
        compose.waitForIdle()

        // Training screen should be open
        compose.onNodeWithText("Your training").assertExists()
    }

    @Test
    fun testDragFromTrainingToTrends() {
        // Navigate to Training first
        compose.onNodeWithContentDescription("Training").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your training").assertExists()

        // Drag rightward into Trends
        compose.onNodeWithContentDescription("Training").performTouchInput {
            val start = center
            val end = Offset(start.x + 250f, start.y)
            swipe(start, end, durationMillis = 200)
        }
        compose.waitForIdle()

        // Trends screen should be open
        compose.onNodeWithText("Activity patterns & volume", substring = true).assertExists()
    }

    @Test
    fun testDragTrendsBackToHome() {
        // Navigate to Trends first
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Activity patterns & volume", substring = true).assertExists()

        // Drag leftward across the bar toward Home
        compose.onNodeWithContentDescription("Trends").performTouchInput {
            val start = center
            val end = Offset(start.x - 700f, start.y)
            swipe(start, end, durationMillis = 300)
        }
        compose.waitForIdle()

        // Should return to Home
        compose.onNodeWithText("Activity").assertExists()
    }

    @Test
    fun testAmbiguousShortDragSnapsBackToOrigin() {
        compose.onNodeWithText("Activity").assertExists()

        // Perform tiny drag (less than half tab width, e.g. 30 pixels)
        compose.onNodeWithContentDescription("Home").performTouchInput {
            val start = center
            val end = Offset(start.x + 30f, start.y)
            swipe(start, end, durationMillis = 100)
        }
        compose.waitForIdle()

        // Still on Home screen
        compose.onNodeWithText("Activity").assertExists()
    }

    @Test
    fun testReSelectingCurrentTabDoesNotPushDuplicate() {
        compose.onNodeWithText("Activity").assertExists()
        compose.onNodeWithContentDescription("Home").performClick()
        compose.onNodeWithContentDescription("Home").performClick()
        compose.waitForIdle()

        // Still cleanly on Home
        compose.onNodeWithText("Activity").assertExists()
    }

    @Test
    fun testAccessibilitySemantics() {
        compose.onNodeWithContentDescription("Home").assertIsSelected()
        compose.onNodeWithContentDescription("Health").assertIsNotSelected()
        compose.onNodeWithContentDescription("Training").assertIsNotSelected()
        compose.onNodeWithContentDescription("Trends").assertIsNotSelected()
    }

    @Test
    fun testNavigationGeometryAndTouchTargets() {
        // Assert selected indicator is visible and spans the active tab
        val indicatorBounds = compose.onNodeWithTag("sprint_nav_indicator").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(indicatorBounds.width > 0f)
        org.junit.Assert.assertTrue(indicatorBounds.height > 0f)

        // Assert all four destination touch targets are at least 48dp in both width and height
        listOf("Home", "Health", "Training", "Trends").forEach { desc ->
            val node = compose.onNodeWithContentDescription(desc)
            val bounds = node.fetchSemanticsNode().boundsInRoot
            val density = compose.activity.resources.displayMetrics.density
            val widthDp = bounds.width / density
            val heightDp = bounds.height / density
            org.junit.Assert.assertTrue("Width for $desc was $widthDp dp (< 48dp)", widthDp >= 48f)
            org.junit.Assert.assertTrue("Height for $desc was $heightDp dp (< 48dp)", heightDp >= 48f)
        }
    }
}
