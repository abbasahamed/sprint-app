package com.sprint.health.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.text.NumberFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DialGallery(initialSteps: Long = 8432, initialState: String = "Available", context: Boolean = false) {
    var steps by rememberSaveable { mutableLongStateOf(initialSteps) }
    var goal by rememberSaveable { mutableLongStateOf(10000) }
    var mode by rememberSaveable { mutableStateOf(initialState.replace('_', ' ')) }
    val colors = SprintTheme.colors
    val number = NumberFormat.getIntegerInstance()
    val state = when (mode) {
        "Loading" -> SprintMetricDisplay.Unavailable.Loading
        "No records" -> SprintMetricDisplay.Unavailable.Missing
        "Permission required" -> SprintMetricDisplay.Unavailable.PermissionRequired
        "Permission revoked" -> SprintMetricDisplay.Unavailable.PermissionRevoked
        "Unsupported" -> SprintMetricDisplay.Unavailable.Unsupported
        "Error" -> SprintMetricDisplay.Unavailable.Error
        "Stale" -> SprintMetricDisplay.Reading(number.format(steps), SprintMetricDisplay.Freshness.Stale)
        "Refreshing" -> SprintMetricDisplay.Reading(number.format(steps), SprintMetricDisplay.Freshness.Refreshing)
        "Sync failed" -> SprintMetricDisplay.Reading(number.format(steps), SprintMetricDisplay.Freshness.SyncFailed)
        else -> SprintMetricDisplay.Reading(number.format(steps))
    }
    Column(Modifier.fillMaxSize().background(colors.background)
        .windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())
        .padding(SprintTheme.spacing.screenHorizontalCompact),
        verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)) {
        Text("Sprint Dial", style = SprintTheme.typography.screenTitle, color = colors.textPrimary)
        Text("Development fixtures · no health data", style = SprintTheme.typography.supportingLabel, color = colors.textSecondary)
        if (context) SprintPanel(hero = true) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Activity", style = SprintTheme.typography.sectionHeading, color = colors.textPrimary)
                SprintDial(state, steps, goal.takeIf { it > 0 })
                Text(if (steps >= goal) "Goal achieved" else "${number.format(goal - steps)} steps remaining",
                    style = SprintTheme.typography.body, color = colors.textSecondary)
                SprintTextAction("Edit goal", { goal = if (goal == 10000L) 12000 else 10000 })
                SprintDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SprintMetric("Distance", SprintMetricDisplay.Reading("6.4"), unit = "km")
                    SprintMetric("Energy", SprintMetricDisplay.Reading("312"), unit = "kcal")
                    SprintMetric("Time", SprintMetricDisplay.Reading("48"), unit = "min")
                }
            }
        } else SprintDial(state, steps, goal.takeIf { it > 0 })
        Text("Step presets", style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)) {
            listOf(0L, 1L, 8432L, 9999L, 10000L, 12400L, 120450L).forEach { value ->
                SprintSecondaryButton(number.format(value), { steps = value; mode = "Available" })
            }
        }
        SprintSecondaryButton("+250 steps", { steps += 250; mode = "Available" })
        SprintSecondaryButton("−250 steps", { steps = (steps - 250).coerceAtLeast(0); mode = "Available" })
        Text("Measurement states", style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)) {
            listOf("Available", "Loading", "No records", "Permission required", "Permission revoked",
                "Unsupported", "Error", "Stale", "Refreshing", "Sync failed").forEach { value ->
                SprintSecondaryButton(value, { mode = value })
            }
        }
        SprintSecondaryButton(if (goal > 0) "Make goal unavailable" else "Restore 10,000 goal",
            { goal = if (goal > 0) 0 else 10000 })
        SprintSecondaryButton("Set 12,000 goal", { goal = 12000 })
    }
}
