package com.sprint.health.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class SprintComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun loadingBlocksClickAndKeepsTheActionLabel() {
        var calls = 0
        compose.setContent {
            SprintTheme { SprintPrimaryButton("Save", { calls++ }, loading = true) }
        }
        compose.onNodeWithText("Save").assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Loading"))
            .performTouchInput { click() }
        compose.runOnIdle { assertEquals(0, calls) }
    }

    @Test
    fun zeroAndMissingHaveDifferentTextAndProgressSemantics() {
        compose.setContent {
            SprintTheme {
                Column {
                    SprintMetric("Recorded", SprintMetricDisplay.Reading("0"), unit = "steps")
                    SprintMetric("Missing", SprintMetricDisplay.Unavailable.Missing)
                    SprintLinearProgress(0f, Modifier.testTag("recorded"))
                    SprintLinearProgress(null, Modifier.testTag("missing"))
                }
            }
        }
        compose.onNodeWithText("0").assertExists()
        compose.onNodeWithText("—").assertExists()
        compose.onNodeWithText("No records").assertExists()
        compose.onNodeWithTag("recorded").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0f, 0f..1f))
        )
        compose.onNodeWithTag("missing").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
    }

    @Test
    fun compactLargeTextCalendarDisablesFutureAndRangeSelectionCallsBack() {
        val today = LocalDate.of(2026, 11, 11)
        val selectedRange = mutableIntStateOf(0)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                SprintTheme {
                    Column(Modifier.width(320.dp)) {
                        SprintWeekSelector(today.minusDays(2), today, today, {}, {}, {}, {})
                        SprintSegmentedControl(listOf("Day", "Week"), selectedRange.intValue, { selectedRange.intValue = it })
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Thursday, November 12, 2026")
            .assertIsNotEnabled().assertTouchWidthIsEqualTo((320f / 3f).dp)
        compose.onNodeWithContentDescription("Wednesday, November 11, 2026").assertIsSelected()
        compose.onNodeWithContentDescription("Next week").assertIsNotEnabled()
        compose.onNodeWithText("Week").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(1, selectedRange.intValue) }
    }

    @Test
    fun independentActionBesideInteractivePanelKeepsItsOwnClickTarget() {
        var panelClicks = 0
        var actionClicks = 0
        compose.setContent {
            SprintTheme {
                Column {
                    SprintInteractivePanel({ panelClicks++ }) {
                        androidx.compose.material3.Text("Sleep details")
                    }
                    SprintTextAction("Edit goal", { actionClicks++ })
                }
            }
        }
        compose.onNodeWithText("Edit goal").performClick()
        compose.runOnIdle {
            assertEquals(0, panelClicks)
            assertEquals(1, actionClicks)
        }
        compose.onNodeWithText("Sleep details").performClick()
        compose.runOnIdle { assertEquals(1, panelClicks) }
    }
}
