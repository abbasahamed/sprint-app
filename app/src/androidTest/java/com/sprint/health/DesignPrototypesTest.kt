package com.sprint.health

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sprint.health.showcase.SprintPrototypeCircularNav
import com.sprint.health.showcase.SprintPrototypeWorkoutCompletionControl
import com.sprint.health.ui.components.SprintDestination
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DesignPrototypesTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun testPrototypeCircularNavTabSelection() {
        var currentTab by mutableStateOf(SprintDestination.Home)

        compose.setContent {
            SprintTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    SprintPrototypeCircularNav(
                        selected = currentTab,
                        onSelect = { currentTab = it }
                    )
                }
            }
        }

        // Initially Home is selected
        compose.onNodeWithContentDescription("Home").assertIsSelected()
        compose.onNodeWithContentDescription("Health").assertIsNotSelected()

        // Tap Health
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        assertEquals(SprintDestination.Health, currentTab)
        compose.onNodeWithContentDescription("Health").assertIsSelected()
        compose.onNodeWithContentDescription("Home").assertIsNotSelected()

        // Tap Training
        compose.onNodeWithContentDescription("Training").performClick()
        compose.waitForIdle()
        assertEquals(SprintDestination.Training, currentTab)

        // Tap Trends
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.waitForIdle()
        assertEquals(SprintDestination.Trends, currentTab)
    }

    @Test
    fun testPrototypeCircularNavLightMode() {
        var currentTab by mutableStateOf(SprintDestination.Health)

        compose.setContent {
            SprintTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    SprintPrototypeCircularNav(
                        selected = currentTab,
                        onSelect = { currentTab = it }
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Health").assertIsSelected()
        compose.onNodeWithContentDescription("Home").performClick()
        compose.waitForIdle()
        assertEquals(SprintDestination.Home, currentTab)
    }

    @Test
    fun testPrototypeWorkoutCompletionControlClickSemantics() {
        var completed = false

        compose.setContent {
            SprintTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    SprintPrototypeWorkoutCompletionControl(
                        onCompleted = { completed = true },
                        workoutTitle = "Power Clean & Jerk"
                    )
                }
            }
        }

        // Check initial state
        compose.onNodeWithText("Power Clean & Jerk").assertExists()
        compose.onNodeWithText("Hold to Complete Workout").assertExists()

        // Screen reader / accessibility semantic click action
        compose.onNodeWithContentDescription("Hold to complete workout")
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        assertTrue(completed)
        compose.onNodeWithText("Workout Complete").assertExists()
        compose.onNodeWithText("Reset Prototype").assertExists()

        // Reset prototype
        compose.onNodeWithText("Reset Prototype").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Hold to Complete Workout").assertExists()
    }

    @Test
    fun testPrototypeWorkoutCompletionHoldGesture() {
        var completed = false

        compose.setContent {
            SprintTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    SprintPrototypeWorkoutCompletionControl(
                        onCompleted = { completed = true },
                        workoutTitle = "Athletic Intervals"
                    )
                }
            }
        }

        // Press and hold for 900ms to complete
        compose.onNodeWithContentDescription("Hold to complete workout").performTouchInput {
            down(center)
            advanceEventTime(900)
            up()
        }
        compose.waitForIdle()

        assertTrue(completed)
        compose.onNodeWithText("Workout Complete").assertExists()
    }

    @Test
    fun testPrototypeCircularNavTouchTargetAndEqualSpacing() {
        var currentTab by mutableStateOf(SprintDestination.Home)

        compose.setContent {
            SprintTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    SprintPrototypeCircularNav(
                        selected = currentTab,
                        onSelect = { currentTab = it }
                    )
                }
            }
        }

        val destinations = listOf("Home", "Health", "Training", "Trends")
        val widths = mutableListOf<Float>()

        destinations.forEach { label ->
            val node = compose.onNodeWithContentDescription(label)
            node.assertExists()
            val bounds = node.getUnclippedBoundsInRoot()
            val nodeHeight = bounds.bottom - bounds.top
            val nodeWidth = bounds.right - bounds.left
            // 48dp minimum touch target requirement
            assertTrue("Touch height must be >= 48dp", nodeHeight >= 48.dp)
            assertTrue("Touch width must be >= 48dp", nodeWidth >= 48.dp)
            widths.add(nodeWidth.value)
        }

        // Verify equal spacing across all four tabs
        val firstWidth = widths[0]
        widths.forEach { width ->
            assertEquals(firstWidth, width, 1.5f)
        }
    }

    @Test
    fun testPrototypeCircularNavRapidTaps() {
        var currentTab by mutableStateOf(SprintDestination.Home)

        compose.setContent {
            SprintTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    SprintPrototypeCircularNav(
                        selected = currentTab,
                        onSelect = { currentTab = it }
                    )
                }
            }
        }

        // Rapid taps without waiting
        compose.onNodeWithContentDescription("Health").performClick()
        compose.onNodeWithContentDescription("Training").performClick()
        compose.onNodeWithContentDescription("Trends").performClick()
        compose.onNodeWithContentDescription("Home").performClick()
        compose.waitForIdle()

        assertEquals(SprintDestination.Home, currentTab)
        compose.onNodeWithContentDescription("Home").assertIsSelected()
        compose.onNodeWithContentDescription("Health").assertIsNotSelected()
        compose.onNodeWithContentDescription("Training").assertIsNotSelected()
        compose.onNodeWithContentDescription("Trends").assertIsNotSelected()
    }

    @Test
    fun testPrototypeCircularNavScaledFont15() {
        var currentTab by mutableStateOf(SprintDestination.Training)

        compose.setContent {
            val currentDensity = androidx.compose.ui.platform.LocalDensity.current
            val scaledDensity = androidx.compose.ui.unit.Density(
                density = currentDensity.density,
                fontScale = 1.5f
            )
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides scaledDensity
            ) {
                SprintTheme(darkTheme = false) {
                    Box(Modifier.fillMaxSize()) {
                        SprintPrototypeCircularNav(
                            selected = currentTab,
                            onSelect = { currentTab = it }
                        )
                    }
                }
            }
        }

        compose.onNodeWithContentDescription("Training").assertIsSelected()
        compose.onNodeWithContentDescription("Health").performClick()
        compose.waitForIdle()
        assertEquals(SprintDestination.Health, currentTab)
        compose.onNodeWithContentDescription("Health").assertIsSelected()
    }
}

