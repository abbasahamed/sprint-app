package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase3B3ScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("mkdir -p /sdcard/Download/phase-3b.3")
            .close()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night yes")
            .close()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.0")
            .close()
        Thread.sleep(500)
    }

    @After
    fun tearDown() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night yes")
            .close()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.0")
            .close()
        Thread.sleep(300)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(800)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/phase-3b.3/$name.png")
            .close()
        Thread.sleep(400)
    }

    @Test
    fun captureAllPhase3B3Screenshots() {
        // 1. Training Dashboard (Top view with Quick Workout and Create Routine buttons)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Training").performClick()
        compose.waitForIdle()
        capture("01-training-dashboard")

        // 3. Empty Workout State (Start Quick Workout directly from the top)
        compose.onNodeWithText("Quick workout").performClick()
        compose.waitForIdle()
        capture("03-empty-workout-state")

        // Add Exercise to Session
        compose.onNodeWithText("Add exercise").performClick()
        compose.waitForIdle()
        val benchInSession = compose.onAllNodesWithText("Barbell bench press", substring = true)
        if (benchInSession.fetchSemanticsNodes().isNotEmpty()) {
            benchInSession[0].performClick()
            compose.waitForIdle()
        }

        // Complete Set 1
        val completeSet1 = compose.onAllNodesWithContentDescription("Complete set 1")
        if (completeSet1.fetchSemanticsNodes().isNotEmpty()) {
            completeSet1[0].performClick()
            compose.waitForIdle()
        }

        // Add Set 2 and complete it
        val addSetButtons = compose.onAllNodesWithText("Add set")
        if (addSetButtons.fetchSemanticsNodes().isNotEmpty()) {
            addSetButtons[0].performClick()
            compose.waitForIdle()
            val completeSet2 = compose.onAllNodesWithContentDescription("Complete set 2")
            if (completeSet2.fetchSemanticsNodes().isNotEmpty()) {
                completeSet2[0].performClick()
                compose.waitForIdle()
            }
        }

        // 4. Active Workout with Multiple Completed Sets
        capture("04-active-workout-multiple-sets")

        // 5. Paused Workout or Resumable Session
        compose.onNodeWithText("Pause").performClick()
        compose.waitForIdle()
        capture("05-paused-workout-session")

        // Resume Workout
        compose.onNodeWithText("Resume").performClick()
        compose.waitForIdle()

        // 8. Finish Workout & Completed Workout Summary
        // Scroll down in workout session to bring Finish button into view
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()

        val finishButtons = compose.onAllNodesWithText("Finish workout")
        if (finishButtons.fetchSemanticsNodes().isNotEmpty()) {
            finishButtons[0].performClick()
            compose.waitForIdle()
        }

        val finishAnyway = compose.onAllNodesWithText("Finish Anyway")
        if (finishAnyway.fetchSemanticsNodes().isNotEmpty()) {
            finishAnyway[0].performClick()
            compose.waitForIdle()
        }

        // Capture Workout Summary View
        capture("08-completed-workout-summary")

        // Scroll down in summary view to reach Done button if needed
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()

        val doneButtons = compose.onAllNodesWithText("Done")
        if (doneButtons.fetchSemanticsNodes().isNotEmpty()) {
            doneButtons[0].performClick()
            compose.waitForIdle()
        }

        // Return to top of Training Hub
        compose.onRoot().performTouchInput { swipeDown() }
        compose.waitForIdle()

        // 6. Custom Routine Creation
        val createRoutineButtons = compose.onAllNodesWithText("Create routine")
        if (createRoutineButtons.fetchSemanticsNodes().isNotEmpty()) {
            createRoutineButtons[0].performClick()
            compose.waitForIdle()

            // Type name
            compose.onNodeWithText("e.g. Upper Body Strength, Legs & Core").performTextInput("Hypertrophy Push")
            closeSoftKeyboard()
            compose.waitForIdle()
            // Select muscle chip
            compose.onNodeWithText("Chest").performClick()
            compose.waitForIdle()
            // Add exercise to routine
            compose.onNodeWithText("Add exercise").performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Barbell bench press").performClick()
            compose.onNodeWithText("1. Barbell bench press").assertExists()
            capture("06-custom-routine-creation")

            // Save custom routine
            compose.onNodeWithText("Save routine").performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Training").assertIsDisplayed()
        }

        // 7. Saved Custom Routines Tab & Routine Editing
        Thread.sleep(1000)
        compose.waitForIdle()
        val myRoutinesTabs = compose.onAllNodesWithText("My Routines", substring = true)
        if (myRoutinesTabs.fetchSemanticsNodes().isNotEmpty()) {
            myRoutinesTabs[0].performClick()
            compose.waitForIdle()
            Thread.sleep(1000)
            // Tap Edit on custom routine
            val editActions = compose.onAllNodesWithText("Edit")
            if (editActions.fetchSemanticsNodes().isNotEmpty()) {
                editActions[0].performClick()
                compose.waitForIdle()
                Thread.sleep(1000)
                capture("07-custom-routine-editing")

                // Return to Training Hub
                compose.onNodeWithContentDescription("Back").performClick()
                compose.waitForIdle()
            }
        }

        // 9. Workout History Screen
        val historyButtons = compose.onAllNodesWithContentDescription("Workout history")
        if (historyButtons.fetchSemanticsNodes().isNotEmpty()) {
            historyButtons[0].performClick()
            compose.waitForIdle()
            capture("09-workout-history")

            // 10. Workout Detail Screen
            val historyCards = compose.onAllNodesWithText("Quick Workout", substring = true)
            if (historyCards.fetchSemanticsNodes().isNotEmpty()) {
                historyCards[0].performClick()
                compose.waitForIdle()
                capture("10-workout-detail")

                // 11. Historical Set Editing Dialog
                val setRows = compose.onAllNodesWithText("Set 1", substring = true)
                if (setRows.fetchSemanticsNodes().isNotEmpty()) {
                    setRows[0].performClick()
                    compose.waitForIdle()
                    capture("11-historical-set-editing")

                    // Dismiss dialog
                    val cancelButtons = compose.onAllNodesWithText("Cancel")
                    if (cancelButtons.fetchSemanticsNodes().isNotEmpty()) {
                        cancelButtons[0].performClick()
                        compose.waitForIdle()
                    }
                }

                // Back to History
                compose.onNodeWithContentDescription("Back").performClick()
                compose.waitForIdle()
            }

            // Back to Training Hub
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForIdle()
        }

        // Switch back to Curated tab
        val curatedTabs = compose.onAllNodesWithText("Curated", substring = true)
        if (curatedTabs.fetchSemanticsNodes().isNotEmpty()) {
            curatedTabs[0].performClick()
            compose.waitForIdle()
        }

        // Ensure scrolled to top to see filter chips
        compose.onRoot().performTouchInput { swipeDown() }
        compose.waitForIdle()

        // 12. Exercise Detail Progression & History Feed (Barbell bench press from catalog)
        // Filter by Chest to immediately access Barbell bench press
        val chestChips = compose.onAllNodesWithText("Chest")
        if (chestChips.fetchSemanticsNodes().isNotEmpty()) {
            chestChips[0].performClick()
            compose.waitForIdle()
        }

        val catalogBench = compose.onAllNodesWithText("Barbell bench press", substring = true)
        if (catalogBench.fetchSemanticsNodes().isNotEmpty()) {
            catalogBench[0].performClick()
            compose.waitForIdle()
            capture("12-exercise-detail-progression")

            // Back to Training Hub
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForIdle()
        }

        // Reset filter to All and capture Exercise Catalog
        val allChips = compose.onAllNodesWithText("All")
        if (allChips.fetchSemanticsNodes().isNotEmpty()) {
            allChips[0].performClick()
            compose.waitForIdle()
        }
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("02-exercise-catalog")

        // 13. Trends Workout Summary
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        capture("13-trends-workout-summary")

        // 14. Porcelain Light Theme
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night no")
            .close()
        Thread.sleep(1200)
        compose.waitForIdle()
        capture("14-porcelain-light-theme")

        // Restore Dark Mode
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night yes")
            .close()
        Thread.sleep(1200)

        // 15. Increased Font Scale (1.30)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.30")
            .close()
        Thread.sleep(1200)
        compose.waitForIdle()
        capture("15-increased-font-scale")
    }
}
