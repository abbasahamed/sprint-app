package com.sprint.health.showcase

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.time.LocalDate
import java.time.temporal.WeekFields

@Composable
internal fun ComponentGallery(initialSection: Int = 0) {
    var section by rememberSaveable { mutableIntStateOf(initialSection.coerceIn(0, 4)) }
    var message by rememberSaveable { mutableStateOf("") }
    val spacing = SprintTheme.spacing
    val colors = SprintTheme.colors
    Column(
        Modifier.fillMaxSize().background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        key(section) {
            if (section == 3) {
                SprintMotionGallery(onBack = { section = 0 }, modifier = Modifier.weight(1f))
            } else if (section == 4) {
                SprintDesignPrototypesGallery(onBack = { section = 0 }, modifier = Modifier.weight(1f))
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = spacing.screenHorizontalCompact, vertical = spacing.space16),
                    verticalArrangement = Arrangement.spacedBy(spacing.space12)
                ) {
                    Text("Sprint components", style = SprintTheme.typography.screenTitle, color = colors.textPrimary)
                    Text("Debug gallery · Synthetic measurements", style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary)
                    SprintSegmentedControl(listOf("Actions", "Metrics", "Calendar", "Motion", "Prototypes"), section, {
                        message = ""
                        section = it
                    })
                    when (section) {
                        0 -> ActionsGallery { message = it }
                        1 -> MetricsGallery { message = it }
                        2 -> CalendarGallery { message = it }
                    }
                    if (message.isNotEmpty()) {
                        Text(message, style = SprintTheme.typography.body, color = colors.textPrimary)
                    }
                }
            }
        }
        if (section == 2) {
            var destination by rememberSaveable { mutableStateOf(SprintDestination.Home) }
            SprintBottomNavigation(destination, { destination = it })
        } else Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionsGallery(onAction: (String) -> Unit) {
    val spacing = SprintTheme.spacing
    SprintSectionHeader("Action states")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.space8)) {
        SprintPrimaryButton("Continue", { onAction("Continue selected") }, icon = R.drawable.sprint_chevron_end, trailingIcon = true)
        SprintSecondaryButton("View details", { onAction("Details selected") })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.space8)) {
        SprintPrimaryButton("Continue", {}, loading = true)
        SprintSecondaryButton("Unavailable", {}, enabled = false)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.space8)) {
        SprintTextAction("Edit goal", { onAction("Goal action selected") })
        SprintIconButton(R.drawable.sprint_plus, "Add sample", { onAction("Sample action selected") }, filled = true)
    }
    SprintPanel {
        Text("Standard panel", style = SprintTheme.typography.componentTitle, color = SprintTheme.colors.textPrimary)
    }
    SprintPanel(hero = true, elevated = true) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.space4)) {
            Text("Hero panel", style = SprintTheme.typography.sectionHeading, color = SprintTheme.colors.textPrimary)
            Text("Elevated surface", style = SprintTheme.typography.body, color = SprintTheme.colors.textSecondary)
        }
    }
    SprintTrainingPanel({ onAction("Workout launcher selected") })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetricsGallery(onAction: (String) -> Unit) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    var water by rememberSaveable { mutableIntStateOf(0) }
    SprintSectionHeader("Health highlights")
    SprintHealthHighlight("Sleep", SprintMetricDisplay.Reading("7 h 24 min"), colors.categorySleep,
        R.drawable.sprint_sleep, context = "Last night", onClick = { onAction("Sleep selected") })
    SprintHealthHighlight("Resting HR", SprintMetricDisplay.Reading("58", SprintMetricDisplay.Freshness.Refreshing),
        colors.categoryHeart, R.drawable.sprint_heart, unit = "bpm", context = "Latest resting reading")
    SprintHydrationPanel(water, 2000, "mL", "Add 250 mL", { water += 250 })
    SprintSectionHeader("Measurement states")
    SprintPanel {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.space16),
            verticalArrangement = Arrangement.spacedBy(spacing.space12)
        ) {
            SprintMetric("Steps", SprintMetricDisplay.Reading("0"), unit = "steps")
            SprintMetric("Distance", SprintMetricDisplay.Unavailable.Missing)
            SprintMetric("Sleep", SprintMetricDisplay.Unavailable.PermissionRequired)
            SprintMetric("Energy", SprintMetricDisplay.Unavailable.Error)
            SprintMetric("Activity", SprintMetricDisplay.Unavailable.Unsupported)
            SprintMetric("Weight", SprintMetricDisplay.Unavailable.Loading)
            SprintMetric("Resting HR", SprintMetricDisplay.Reading("58", SprintMetricDisplay.Freshness.Stale), unit = "bpm")
        }
    }
}

@Composable
private fun CalendarGallery(onAction: (String) -> Unit) {
    val today = LocalDate.of(2026, 11, 11)
    val firstDay = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
    val start = today.minusDays(((today.dayOfWeek.value - firstDay.value + 7) % 7).toLong())
    var day by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var week by rememberSaveable { mutableLongStateOf(start.toEpochDay()) }
    var range by rememberSaveable { mutableIntStateOf(1) }
    SprintSectionHeader("Calendar week")
    SprintWeekSelector(LocalDate.ofEpochDay(week), today, LocalDate.ofEpochDay(day),
        onSelect = { day = it.toEpochDay() },
        onPreviousWeek = { week -= 7 }, onNextWeek = { week += 7 },
        onReturnToToday = {
            day = today.toEpochDay()
            week = start.toEpochDay()
        })
    SprintSectionHeader("Chart range")
    SprintSegmentedControl(listOf("Day", "Week", "Month", "Year"), range, { range = it })
    SprintInteractivePanel({ onAction("Activity details selected") }) {
        Text("Activity details", style = SprintTheme.typography.componentTitle)
    }
}

@Preview(name = "Actions · Dark", widthDp = 411, heightDp = 880, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ActionsPreview() = SprintTheme { ComponentGallery(0) }

@Preview(name = "Metrics · Light", widthDp = 411, heightDp = 880)
@Composable
private fun MetricsPreview() = SprintTheme(darkTheme = false) { ComponentGallery(1) }

@Preview(name = "Calendar · Compact · 200%", widthDp = 320, heightDp = 880, fontScale = 2f)
@Composable
private fun CalendarPreview() = SprintTheme { ComponentGallery(2) }
