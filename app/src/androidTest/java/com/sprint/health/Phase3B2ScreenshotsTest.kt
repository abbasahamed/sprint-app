package com.sprint.health

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class Phase3B2ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(600)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/phase-3b.2/$name.png")
            .close()
        Thread.sleep(300)
    }

    private fun clickSafely(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performScrollTo().performTouchInput {
            click(topCenter)
        }
        compose.waitForIdle()
    }

    @Test
    fun captureAllPhase3B2Screenshots() {
        // 1. Health Hub (Initial State)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        capture("01-health-hub-initial")

        // 2. Navigate to Weight Detail Screen (Empty state)
        clickSafely(hasText("Weight"))
        compose.waitForIdle()
        capture("02-weight-detail-empty")

        // 3. Open Log Weight Sheet
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForIdle()
        capture("03-weight-log-sheet-empty")

        // 4. Fill in weight (74.5 kg) and note
        compose.onNodeWithText("Weight (kg)").performTextInput("74.5")
        compose.waitForIdle()
        compose.onNodeWithText("Optional note").performTextInput("Morning post-workout")
        compose.waitForIdle()
        capture("04-weight-log-sheet-filled")

        // Save weight
        compose.onNodeWithText("Save weight").performClick()
        compose.waitForIdle()
        capture("05-weight-detail-logged")

        // 5. Add a second measurement for yesterday (74.8 kg)
        compose.onNodeWithText("Log weight").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Weight (kg)").performTextInput("74.8")
        compose.waitForIdle()
        compose.onNodeWithText("Yesterday").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Optional note").performTextInput("Baseline weigh-in")
        compose.waitForIdle()
        compose.onNodeWithText("Save weight").performClick()
        compose.waitForIdle()
        capture("06-weight-detail-multiple-logged")

        // 6. Open Edit Sheet on the second entry
        val editNodes = compose.onAllNodesWithContentDescription("Edit weight measurement", substring = true)
        if (editNodes.fetchSemanticsNodes().isNotEmpty()) {
            compose.onRoot().performTouchInput { swipeUp() }
            compose.waitForIdle()
            editNodes[0].performClick()
            compose.waitForIdle()
            capture("07-weight-edit-sheet")
            compose.onNodeWithText("Cancel").performClick()
            compose.waitForIdle()
        }

        // 7. Delete one entry and capture undo snackbar
        val deleteNodes = compose.onAllNodesWithContentDescription("Delete weight measurement", substring = true)
        if (deleteNodes.fetchSemanticsNodes().isNotEmpty()) {
            deleteNodes[0].performClick()
            compose.waitForIdle()
            capture("08-weight-delete-undo-snackbar")
        }

        // 8. Scroll to top and toggle to LBS unit mode
        compose.onNodeWithText("Display unit").performScrollTo()
        compose.waitForIdle()
        compose.onAllNodesWithText("lbs")[0].performClick()
        compose.waitForIdle()
        capture("09-weight-detail-lbs-mode")

        // Return to KG mode
        compose.onAllNodesWithText("kg")[0].performClick()
        compose.waitForIdle()

        // 9. Navigate back to Health Hub (updated with 74.8 kg)
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("10-health-hub-updated")

        // 10. Navigate to Trends screen
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Trends")[0].assertExists()
        compose.onNode(hasText("Body weight trends")).performScrollTo()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("11-trends-body-weight-chart")

        // 11. Navigate back to Health -> Weight and capture Porcelain appearance
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        clickSafely(hasText("Weight"))
        compose.waitForIdle()
        compose.onNodeWithText("Display unit").performScrollTo()
        compose.waitForIdle()

        // Switch to Porcelain (light mode)
        try {
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd uimode night no")
            Thread.sleep(1200)
            compose.waitForIdle()
            capture("12-weight-detail-porcelain")
        } finally {
            // Restore dark mode
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cmd uimode night yes")
            Thread.sleep(1000)
            compose.waitForIdle()
        }
    }
}

