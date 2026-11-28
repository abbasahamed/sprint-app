package com.sprint.health

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class TodayScreenTest {
    @get:Rule val compose = createAndroidComposeRule<DemoActivity>()

    @Test fun dashboardShowsActualDialAndMajorSections() {
        val selectedDate = compose.activity.today.uiState.value.selectedDate
        val locale = compose.activity.resources.configuration.locales[0]
        val expectedDateText = selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMM d", locale))
        compose.onNodeWithText(expectedDateText).assertExists()
        compose.onNodeWithContentDescription("8,432 steps. Daily goal 10,000 steps. 84 percent complete.").assertExists()
        compose.onNodeWithText("Activity").assertExists()
        compose.onNodeWithText("Health highlights").assertExists()
    }

    @Test fun bottomNavigationOpensHonestShellAndBackReturns() {
        compose.onNodeWithContentDescription("Health").performClick()
        compose.onNodeWithText("Your health").assertExists()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("8,432 steps. Daily goal 10,000 steps. 84 percent complete.").assertExists()
    }

    @Test fun activityHeaderNavigatesToDetailsAndBackReturns() {
        compose.onNodeWithText("Activity").performClick()
        compose.onNodeWithText("Activity & Movement").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("8,432 steps. Daily goal 10,000 steps. 84 percent complete.").assertExists()
    }

    @Test fun initialViewportShowsMovementMetricsAndGoalSummary() {
        compose.onNodeWithText("1,568 steps remaining").assertExists()
        compose.onNodeWithText("Edit goal").assertExists()
        compose.onNodeWithText("Distance").assertExists()
        compose.onNodeWithText("Energy").assertExists()
        compose.onNodeWithContentDescription("Active energy").assertExists()
        compose.onNodeWithText("Active time").assertExists()
    }

    @Test fun goalSheetOpensAndDismisses() {
        compose.onNodeWithText("Edit goal").performClick()
        compose.onNodeWithText("Edit daily goal").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("1,568 steps remaining").assertExists()
    }

    @Test fun hydrationAndHealthHighlightsCoherentFormatting() {
        compose.onNodeWithText("+250 ml").assertExists()
        compose.onNodeWithContentDescription("Add 250 milliliters of water").assertExists()
        compose.onNodeWithText("Active days").assertExists()
        compose.onNodeWithText("Sleep").assertExists()
    }
}
