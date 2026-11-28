package com.sprint.health

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Captures existing guest data only; never inserts records or changes account/session state. */
class Phase210FidelityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val args get() = InstrumentationRegistry.getArguments()
    private fun capture(name: String) {
        compose.waitForIdle()
        android.os.SystemClock.sleep(350)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "phase-210-fidelity/${args.getString("captureLabel", "dark")}").apply { mkdirs() }
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tab(label: String) = compose.onNodeWithContentDescription(label).performClick()
    @Test fun captureExistingDataAcrossDestinations() {
        org.junit.Assume.assumeTrue("Requires the explicitly selected existing guest capture session", args.containsKey("captureLabel"))
        compose.waitUntil(15000) { compose.onAllNodesWithContentDescription("Today").fetchSemanticsNodes().isNotEmpty() }
        tab("Today")
        capture("01-home")
        compose.onNodeWithText("Start workout").performScrollTo()
        capture("02-home-training")
        // The action is within the content viewport, above the floating capsule.
        val action = compose.onNodeWithText("Start workout").fetchSemanticsNode().boundsInRoot
        val nav = compose.onNodeWithContentDescription("Today").fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Training action must clear navigation", action.bottom <= nav.top)
        tab("Health"); capture("03-health")
        for ((index, label) in listOf("Steps", "Distance", "Active energy", "Active time", "Active days", "Sleep", "Hydration", "Weight").withIndex()) {
            compose.onNodeWithText(label).performScrollTo().performClick()
            capture("${index + 4}-detail-${label.replace(' ', '-')}")
            compose.onNodeWithContentDescription("Back").performClick()
        }
        capture("17-health-wellness")
        tab("Training"); capture("12-training")
        compose.onNodeWithText("Exercise library").performScrollTo()
        compose.onAllNodesWithText("Chest")[0].performClick()
        capture("13-training-library")
        compose.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex) and
            SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Barbell bench press"))
        compose.onNodeWithText("Barbell bench press").performClick()
        capture("14-training-exercise")
        compose.onNodeWithContentDescription("Back").performClick()
        tab("Trends"); capture("15-trends")
    }
}
