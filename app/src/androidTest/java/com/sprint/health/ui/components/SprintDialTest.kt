package com.sprint.health.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Rule
import org.junit.Test

class SprintDialTest {
    @get:Rule val compose = createComposeRule()

    @Test fun readingZeroAndOverGoalHaveHonestSemantics() {
        val steps = mutableStateOf(0L)
        compose.setContent { SprintTheme { SprintDial(SprintMetricDisplay.Reading(""), steps.value, 10000) } }
        compose.onNodeWithContentDescription("0 steps. Daily goal 10,000 steps. 0 percent complete.")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0f, 0f..1f)))
        compose.runOnIdle { steps.value = 12400 }
        compose.onNodeWithContentDescription("12,400 steps. Daily goal 10,000 steps. 124 percent complete. Goal exceeded.")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(1f, 0f..1f)))
    }

    @Test fun missingAndRevokedNeverExposeCachedValue() {
        val state = mutableStateOf<SprintMetricDisplay>(SprintMetricDisplay.Reading(""))
        compose.setContent { SprintTheme { Column { SprintDial(state.value, 8432, 10000) } } }
        compose.onNodeWithContentDescription("8,432 steps. Daily goal 10,000 steps. 84 percent complete.").assertExists()
        compose.runOnIdle { state.value = SprintMetricDisplay.Unavailable.PermissionRequired }
        compose.onNodeWithContentDescription("Steps unavailable. Permission required.")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
        compose.onNodeWithText("8,432", useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { state.value = SprintMetricDisplay.Unavailable.Missing }
        compose.onNodeWithContentDescription("Steps unavailable. No records.").assertExists()
        compose.onNodeWithText("0", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun boldNumeralsRenderAcrossScaleAndValueThresholds() {
        val steps = mutableStateOf(4412L)
        compose.setContent { SprintTheme { SprintDial(SprintMetricDisplay.Reading(""), steps.value, 10000) } }
        compose.onNodeWithText("4,412", useUnmergedTree = true).assertExists()
        compose.runOnIdle { steps.value = 100000L }
        compose.onNodeWithText("100,000", useUnmergedTree = true).assertExists()
    }
}
