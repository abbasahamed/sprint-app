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
class Phase3B1ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(600)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        val file = File(dir, "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        // Also save to /sdcard/Download/ for easy adb pull
        try {
            val downloadDir = File("/sdcard/Download").apply { mkdirs() }
            val downloadFile = File(downloadDir, "$name.png")
            FileOutputStream(downloadFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (_: Exception) {}
    }

    private fun clickSafely(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performScrollTo().performTouchInput {
            click(topCenter)
        }
        compose.waitForIdle()
    }

    @Test
    fun captureAllPhase3B1Screenshots() {
        // 1. Initial Connected Home
        compose.waitForIdle()
        capture("01-connected-home-initial")

        // 2. Step Goal Editing Sheet
        if (compose.onAllNodesWithText("Edit goal").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Edit goal").performClick()
            compose.waitForIdle()
            capture("02-step-goal-editing")

            // Enter new goal: 12,000 steps
            compose.onNodeWithText("Daily steps").performTextReplacement("12000")
            compose.waitForIdle()
            compose.onNodeWithText("Save").performClick()
            compose.waitForIdle()
            capture("03-step-goal-saved-home")
        }

        // 3. Navigate to Health Hub
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Your health").assertExists()

        // 4. Navigate to Hydration Detail (Empty state)
        clickSafely(hasText("Hydration"))
        compose.waitForIdle()
        capture("04-hydration-detail-empty")

        // 5. Custom Hydration Intake Sheet
        compose.onNodeWithText("Custom").performClick()
        compose.waitForIdle()
        capture("05-hydration-custom-sheet")

        // Select 350 mL and log
        compose.onNodeWithText("350").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Log intake").performClick()
        compose.waitForIdle()

        // 6. Quick add +250 mL
        compose.onNodeWithText("+250 ml").performClick()
        compose.waitForIdle()

        // Quick add +500 mL
        compose.onNodeWithText("+500 ml").performClick()
        compose.waitForIdle()
        capture("06-hydration-detail-logged")

        // 7. Hydration Goal Editing Sheet
        compose.onNodeWithText("Edit goal").performClick()
        compose.waitForIdle()
        capture("07-hydration-goal-sheet")

        // Select 3.0L preset and save
        compose.onNodeWithText("3.0L").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Save goal").performClick()
        compose.waitForIdle()
        capture("08-hydration-goal-updated")

        // 8. Delete an entry to trigger Undo Snackbar
        val deleteButtons = compose.onAllNodesWithContentDescription("Delete", substring = true)
        if (deleteButtons.fetchSemanticsNodes().isNotEmpty()) {
            deleteButtons[0].performClick()
            compose.waitForIdle()
            capture("09-hydration-delete-undo")
        }

        // 9. Navigate back to Home and verify persistent hydration progress
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Today").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Hydration")).performScrollTo()
        capture("10-connected-home-hydration-logged")

        // 10. Navigate to Trends and capture Weekly Hydration Card
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Weekly hydration")).performScrollTo()
        capture("11-trends-weekly-hydration")
    }
}

