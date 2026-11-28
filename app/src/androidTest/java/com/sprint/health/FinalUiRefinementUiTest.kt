package com.sprint.health

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sprint.health.data.health.ownership.DeviceHealthProvider
import com.sprint.health.data.health.ownership.HealthOwnershipState
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.workout.WorkoutSet
import com.sprint.health.feature.health.HealthOwnershipControls
import com.sprint.health.feature.health.HealthScreen
import com.sprint.health.feature.health.StepSourceAttribution
import com.sprint.health.feature.today.TodayMeasurements
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.feature.training.SetTableLayout
import com.sprint.health.feature.training.SetTableRow
import com.sprint.health.ui.components.SprintMetricDisplay
import com.sprint.health.ui.theme.SprintTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** Synthetic-only UI regressions for source attribution, permission recovery and responsive sets. */
class FinalUiRefinementUiTest {
    @get:Rule val compose = createComposeRule()

    private fun healthState(source: StepSourceAttribution?, partial: Boolean = false): TodayUiState {
        val day = LocalDate.of(2026, 11, 28)
        return TodayUiState(
            today = day,
            weekStart = day.minusDays(6),
            measurements = TodayMeasurements(
                steps = 562,
                stepState = SprintMetricDisplay.Reading(""),
                goal = 10_000,
                stepSource = source,
                stepCoverageMayBeLimited = partial
            ),
            weekSteps = mapOf(day to 562L)
        )
    }

    @Test fun healthHubAttributesPhoneRecordingInsteadOfHealthConnect() {
        compose.setContent {
            SprintTheme { HealthScreen(onNavigate = {}, onProfileClick = {}, state = healthState(StepSourceAttribution.SprintPhone, partial = true)) }
        }
        compose.onNodeWithText("Today · Sprint phone · Partial coverage").assertExists()
        compose.onAllNodesWithText("Health Connect", substring = true).assertCountEquals(0)
    }

    @Test fun healthHubAttributesHealthConnectWhenItSuppliesTheValue() {
        compose.setContent {
            SprintTheme { HealthScreen(onNavigate = {}, onProfileClick = {}, state = healthState(StepSourceAttribution.HealthConnect)) }
        }
        compose.onNodeWithText("Today · Health Connect").assertExists()
        compose.onNodeWithContentDescription("Profile and settings").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test fun phonePermissionMissingOffersDirectAccessibleRecovery() {
        val requested = mutableListOf<DeviceHealthProvider>()
        compose.setContent {
            SprintTheme {
                Surface {
                    Box(Modifier.verticalScroll(rememberScrollState())) {
                        HealthOwnershipControls(
                            states = mapOf(
                                DeviceHealthProvider.HealthConnect to HealthOwnershipState.Authorized(false, java.time.Instant.EPOCH),
                                DeviceHealthProvider.PhoneRecording to HealthOwnershipState.PermissionMissing
                            ),
                            onAuthorize = { _, _ -> error("Ownership must not change") },
                            onDisconnect = { _, _ -> error("Ownership must not change") },
                            onRetryStop = {},
                            onDiscardLegacy = {},
                            onRequestPermission = { requested += it }
                        )
                    }
                }
            }
        }
        // Only the provider that is actually missing its Android permission gets the action.
        compose.onAllNodesWithText("Grant Health Connect access").assertCountEquals(0)
        compose.onNodeWithText("Allow physical activity access").assertHasClickAction()
            .assertHeightIsAtLeast(48.dp).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(DeviceHealthProvider.PhoneRecording), requested) }
    }

    @Test fun permissionActionIsAbsentWithoutALegitimateFlow() {
        compose.setContent {
            SprintTheme {
                HealthOwnershipControls(
                    states = mapOf(DeviceHealthProvider.PhoneRecording to HealthOwnershipState.PermissionMissing),
                    onAuthorize = { _, _ -> }, onDisconnect = { _, _ -> }, onRetryStop = {}, onDiscardLegacy = {}
                )
            }
        }
        compose.onAllNodesWithText("Allow physical activity access").assertCountEquals(0)
        compose.onAllNodesWithText("Disconnect this source").assertCountEquals(1)
    }

    @Test fun stackedSetRowFitsCompactWidthAtDoubleFontScale() {
        var set = WorkoutSet(id = "synthetic", exerciseId = "exercise", setNumber = 1, weightGrams = 102_500, reps = 12, rpe = 8.0)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                SprintTheme {
                    Box(Modifier.width(244.dp).testTag("compact-row")) {
                        SetTableRow(set, 1, "100.0 × 10", WeightUnit.KG,
                            onUpdate = { set = it }, onToggleComplete = { v, d -> set = v.copy(isCompleted = d) }, onDelete = {},
                            layout = SetTableLayout.Stacked)
                    }
                }
            }
        }
        // Previous reading, weight, reps and effort stay visible and complete.
        compose.onNodeWithText("Previous 100.0 × 10").assertIsDisplayed()
        compose.onNodeWithText("102.5").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("Reps")).assertIsDisplayed()
        compose.onNodeWithText("RPE 8.0", useUnmergedTree = true).assertIsDisplayed()
        val root = compose.onNodeWithTag("compact-row").fetchSemanticsNode().boundsInRoot
        listOf("Complete set 1", "Delete set 1", "Increase weight by 2.5 kg", "Decrease weight by 2.5 kg").forEach { label ->
            val node = compose.onNodeWithContentDescription(label)
            node.assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$label overflows the row", bounds.right <= root.right + 0.5f)
        }
        compose.onNode(hasSetTextAction() and hasText("Reps")).performTextReplacement("8")
        compose.runOnIdle { assertEquals(8, set.reps); assertEquals(102_500, set.weightGrams); assertEquals(8.0, set.rpe) }
    }

    @Test fun tableSetRowKeepsPreviousReadingAndTouchTargets() {
        compose.setContent {
            SprintTheme {
                Box(Modifier.width(336.dp)) {
                    SetTableRow(WorkoutSet("synthetic", "exercise", 2, weightGrams = 60_000, reps = 8), 2, "57.5 × 8", WeightUnit.KG,
                        onUpdate = {}, onToggleComplete = { _, _ -> }, onDelete = {})
                }
            }
        }
        compose.onNodeWithContentDescription("Previous 57.5 × 8").assertIsDisplayed()
        compose.onNodeWithContentDescription("Weight, kg, set 2").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("RPE", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Complete set 2").assertHeightIsAtLeast(48.dp)
    }
}
