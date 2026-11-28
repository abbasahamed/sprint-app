package com.sprint.health

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExperienceComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun cancelledNavigationDragDoesNotCommitAnotherDestination() {
        var selected by mutableStateOf(SprintDestination.Home)
        var calls=0
        compose.setContent { SprintTheme { SprintFluidNavigationBar(selected,{ selected=it;calls++ }) } }
        compose.onNodeWithContentDescription("Today").performTouchInput {
            down(center);moveBy(Offset(240f,0f));cancel()
        }
        compose.onNodeWithContentDescription("Today").assertIsSelected()
        compose.runOnIdle { assertEquals(0,calls) }
        compose.onNodeWithContentDescription("Training").performClick().assertIsSelected()
    }

    @Test fun largeFontNavigationKeepsFourNamedReachableTargets() {
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,2f)) {
                SprintTheme { Box(Modifier.width(320.dp)) { SprintFluidNavigationBar(SprintDestination.Home,{}) } }
            }
        }
        for(label in listOf("Today","Health","Training","Trends")) {
            compose.onNodeWithContentDescription(label).assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
    }

    @Test fun rtlNavigationRetainsLogicalSelectionWithReducedMotion() {
        var selected by mutableStateOf(SprintDestination.Home)
        compose.setContent { SprintTheme {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,LocalSprintMotion provides sprintMotion(true)) {
                SprintFluidNavigationBar(selected,{selected=it})
            }
        } }
        fun indicatorMatches(label:String) {
            val tab=compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot
            val indicator=compose.onNodeWithTag("sprint_nav_indicator").fetchSemanticsNode().boundsInRoot
            assertTrue("Indicator must follow the physical RTL tab", kotlin.math.abs(tab.center.x-indicator.center.x)<2f)
        }
        indicatorMatches("Today")
        compose.onNodeWithContentDescription("Trends").performClick().assertIsSelected()
        indicatorMatches("Trends")
        compose.onNodeWithContentDescription("Today").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Today").performTouchInput {
            swipe(center,Offset(center.x-250f,center.y),durationMillis=200)
        }
        compose.onNodeWithContentDescription("Health").assertIsSelected()
        indicatorMatches("Health")
    }

    @Test fun hiddenNavigationDoesNotReserveFloatingBarSpace() {
        var visible by mutableStateOf(true)
        var clearance=0.dp
        compose.setContent { SprintTheme {
            CompositionLocalProvider(LocalFloatingNavigationVisible provides visible) {
                val current=rememberBottomBarClearance()
                SideEffect { clearance=current }
                Text("Clearance",Modifier.padding(bottom=current))
            }
        } }
        var withBar=0.dp
        compose.runOnIdle { withBar=clearance;visible=false }
        compose.runOnIdle { assertEquals(90.dp,withBar-clearance) }
    }

    @Test fun revokedMetricImmediatelyRemovesProtectedValueWithReducedMotion() {
        var authorized by mutableStateOf(true)
        compose.setContent { SprintTheme {
            CompositionLocalProvider(LocalSprintMotion provides sprintMotion(true)) {
                SprintDial(if(authorized) SprintMetricDisplay.Reading("7890") else SprintMetricDisplay.Unavailable.PermissionRevoked,
                    if(authorized) 7890L else null,10000L)
            }
        } }
        compose.onNodeWithContentDescription("7,890 steps.",substring=true).assertExists()
        compose.runOnIdle { authorized=false }
        compose.onNodeWithContentDescription("7,890 steps.",substring=true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Steps unavailable.",substring=true).assertExists()
    }

    @Test fun personalDetailsReflowAtDoubleFontWithoutLosingLongValues() {
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,2f)) {
                SprintTheme { Surface { Column(Modifier.width(300.dp).verticalScroll(rememberScrollState())) {
                    SprintLabeledValue("Date of birth","November 16, 1990 · 36 years")
                    SprintPrimaryButton("Continue to your preferences",{})
                } } }
            }
        }
        compose.onNodeWithText("November 16, 1990 · 36 years").assertIsDisplayed()
        compose.onNodeWithText("Continue to your preferences").assertIsDisplayed()
        val label=compose.onNodeWithText("Date of birth").fetchSemanticsNode().boundsInRoot
        val value=compose.onNodeWithText("November 16, 1990 · 36 years").fetchSemanticsNode().boundsInRoot
        assertTrue(value.top>=label.bottom)
    }
    @Test fun editingRepetitionsPreservesCanonicalWeightAndOptionalEffort() {
        var set by mutableStateOf(com.sprint.health.data.workout.WorkoutSet(
            id="synthetic-set",exerciseId="synthetic-exercise",setNumber=1,weightGrams=74551,reps=7,rpe=8.5
        ))
        compose.setContent { SprintTheme {
            com.sprint.health.feature.training.SetTableRow(set,1,"—",com.sprint.health.data.repository.WeightUnit.KG,
                onUpdate={set=it},onToggleComplete={value,done->set=value.copy(isCompleted=done)},onDelete={})
        } }
        compose.onNode(hasSetTextAction() and hasText("Reps")).performTextReplacement("8")
        compose.runOnIdle { assertEquals(74551,set.weightGrams);assertEquals(8,set.reps);assertEquals(8.5,set.rpe) }
        compose.onNodeWithContentDescription("Complete set 1").assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertTrue(set.isCompleted) }
    }

    @Test fun effortValidationRejectsInvalidValuesWithoutWriting() {
        var set by mutableStateOf(com.sprint.health.data.workout.WorkoutSet("synthetic","exercise",1))
        var writes=0
        compose.setContent { SprintTheme {
            com.sprint.health.feature.training.SetTableRow(set,1,"—",com.sprint.health.data.repository.WeightUnit.KG,
                onUpdate={set=it;writes++},onToggleComplete={_,_->},onDelete={})
        } }
        compose.onNodeWithText("RPE",useUnmergedTree=true).performClick()
        compose.onNode(hasSetTextAction() and hasText("RPE (optional)")).performTextReplacement("11")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0,writes) }
        compose.onNode(hasSetTextAction() and hasText("RPE (optional)")).performTextReplacement("8.5")
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle { assertEquals(8.5,set.rpe);assertEquals(1,writes) }
    }

}
