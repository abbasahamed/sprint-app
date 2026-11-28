package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase3DScreenshotsTest {

    @get:Rule
    val compose = createAndroidComposeRule<DemoActivity>()

    @Before
    fun setup() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("mkdir -p /sdcard/Download/phase-3d")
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
            .executeShellCommand("screencap -p /sdcard/Download/phase-3d/$name.png")
            .close()
        Thread.sleep(400)
    }

    private fun clickSafely(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performScrollTo().performTouchInput {
            click(topCenter)
        }
        compose.waitForIdle()
    }

    @Test
    fun captureAllPhase3DScreenshots() {
        // 1. Home Screen Movement Measurements
        compose.waitForIdle()
        capture("01-home-movement-measurements")

        // 2. Health Categories (Movement + Daily wellness)
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        capture("02-health-categories")

        // 3. Distance Detail Screen
        clickSafely(hasText("Distance"))
        compose.waitForIdle()
        capture("03-distance-detail")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        // 4. Active Energy Detail Screen
        clickSafely(hasText("Active energy"))
        compose.waitForIdle()
        capture("04-active-energy-detail")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        // 5. Exercise Duration / Active Time Detail Screen
        clickSafely(hasText("Active time"))
        compose.waitForIdle()
        capture("05-exercise-duration-detail")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        // 6. Sleep Detail Screen with Stages (today has sleep stages)
        clickSafely(hasText("Sleep"))
        compose.waitForIdle()
        capture("06-sleep-detail-with-stages")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        // 7. Sleep Detail Screen without Stages (Select yesterday's date which has empty stages)
        compose.activity.runOnUiThread {
            compose.activity.today.selectDate(java.time.LocalDate.of(2024, 11, 12))
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        clickSafely(hasText("Sleep"))
        compose.waitForIdle()
        capture("07-sleep-detail-without-stages")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        // Return to today
        compose.activity.runOnUiThread {
            compose.activity.today.returnToToday()
        }
        compose.waitForIdle()

        // 8. Trends Screen with Measurements & Recovery
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        capture("08-trends-measurements")

        // 9. Partial Permission State (Data Sources screen via Trends profile)
        compose.onNodeWithContentDescription("Profile and settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Data sources").performScrollTo().performClick()
        compose.waitForIdle()
        capture("09-partial-permission-state")
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        // 10. Missing Records with Honest Dashes
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Month").performClick()
        compose.waitForIdle()
        capture("10-missing-records-honest-dashes")
        compose.onNodeWithText("Week").performClick()
        compose.waitForIdle()

        // 11. Porcelain Light Theme
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night no")
            .close()
        Thread.sleep(600)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Today").performClick()
        compose.waitForIdle()
        capture("11-porcelain-light-theme")

        // 12. Increased Font Scale (1.4f)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.4")
            .close()
        Thread.sleep(600)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        capture("12-increased-font-scale")

        // Reset settings
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put system font_scale 1.0")
            .close()
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("cmd uimode night yes")
            .close()
        Thread.sleep(300)
    }
}
