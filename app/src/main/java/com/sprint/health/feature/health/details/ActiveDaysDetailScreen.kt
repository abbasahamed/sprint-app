package com.sprint.health.feature.health.details

import com.sprint.health.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sprint.health.feature.today.DateRecordClassification
import com.sprint.health.feature.today.DateRecordState
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.text.NumberFormat
import java.time.format.TextStyle
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.sprint.health.feature.trends.TrendsCalculations

@Composable
fun ActiveDaysDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    healthStatus: (@Composable () -> Unit)? = null
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }

    val start = state.weekStart
    val weekDays = remember(start) { (0..6).map { start.plusDays(it.toLong()) } }
    val currentGoal = state.measurements.goal ?: 10000L
    val goalRecords = remember(state.weekMeasurements, isDevelopment) {
        if (isDevelopment) state.weekMeasurements.mapValues { it.value.goal } else emptyMap()
    }
    val eligible = if (isDevelopment) state.weekSteps else
        TrendsCalculations.goalEligibleDays(state.weekSteps, state.today, currentGoal)
    val recordedGoalDays = eligible.values.count { it != null }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val best = TrendsCalculations.bestDay(state.weekSteps)

    val summary = remember(weekDays, state.today, state.weekSteps, goalRecords, currentGoal) {
        ActiveDaysCalculations.calculate(
            weekDays = weekDays,
            today = state.today,
            stepRecords = state.weekSteps,
            goalRecords = goalRecords,
            currentGoal = currentGoal
        )
    }

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_active_days_340f3c),
        category = "Movement",
        onBack = onBack,
        isDevelopment = isDevelopment,
        modifier = modifier
    ) {
        if (healthStatus != null) SprintPanel { healthStatus() }
        // Hero Metric Panel
        SprintPanel(hero = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.categoryActivityConsistencyContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(SprintIcons.ActiveDays, tint = colors.categoryRecovery, size = 18.dp)
                    }
                    Text(
                        text = stringResource(R.string.sprint_ui_weekly_active_days_9d8c07),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textSecondary
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(space.space4)
                ) {
                    Text(
                        text = if (summary.recordedDays > 0) "${summary.activeDays}" else "—",
                        style = SprintTheme.typography.heroActivityNumber,
                        color = colors.textPrimary,
                        modifier = Modifier.alignByBaseline()
                    )
                    Text(
                        text = stringResource(R.string.sprint_ui_days_5548ae),
                        style = SprintTheme.typography.metricUnit,
                        color = colors.textSecondary,
                        modifier = Modifier.alignByBaseline()
                    )
                }

                Text(
                    text = if (state.today in weekDays) "This week so far · Days with recorded steps" else "Days with recorded steps",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }

        // Weekly Summary Metrics Panel
        SprintSectionHeader(stringResource(R.string.sprint_ui_weekly_adherence_volume_e44d3b))
        SprintPanel {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                // Row 1: Goals achieved & Active days
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(stringResource(R.string.sprint_ui_goals_achieved_bcc620), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        val achievedText = if (recordedGoalDays > 0) {
                            "${summary.goalsAchieved} of $recordedGoalDays recorded days"
                        } else {
                            "—"
                        }
                        Text(
                            text = achievedText,
                            style = SprintTheme.typography.componentTitle,
                            color = if (summary.goalsAchieved > 0) colors.statusSuccess else colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (summary.isHistoricalGoalAvailable) {
                                "Daily goal: ${number.format(currentGoal)} steps"
                            } else {
                                "Compared against current goal (${number.format(currentGoal)})"
                            },
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(stringResource(R.string.sprint_ui_active_days_340f3c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            text = if (summary.recordedDays > 0) {
                                if (isDevelopment) "${summary.activeDays} of 7 days" else "${summary.activeDays} days"
                            } else "—",
                            style = SprintTheme.typography.componentTitle,
                            color = colors.categoryRecovery,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_positive_movement_bd11e9),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                }

                SprintDivider()

                // Row 2: Total steps & Recorded-day average
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(stringResource(R.string.sprint_ui_weekly_steps_a0165d), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            text = if (summary.recordedDays > 0) number.format(summary.totalSteps) else "—",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textPrimary
                        )
                        Text(stringResource(R.string.sprint_ui_recorded_this_week_43df39), style = SprintTheme.typography.caption, color = colors.textSecondary)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(stringResource(R.string.sprint_ui_recorded_day_avg_03807e), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        val avgText = summary.averageStepsPerRecordedDay?.let { "${number.format(it)} steps" } ?: "—"
                        Text(
                            text = avgText,
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.categoryRecovery
                        )
                        Text("Across ${summary.recordedDays} recorded days", style = SprintTheme.typography.caption, color = colors.textSecondary)
                    }
                }
            }
        }

        if (best != null) {
            SprintPanel {
                Text(
                    "Best recorded day · ${best.first.format(dateFormat)} · ${number.format(best.second)} steps",
                    style = SprintTheme.typography.body,
                    color = colors.textPrimary
                )
            }
        }

        // Daily Breakdown for Current Week
        SprintSectionHeader(stringResource(R.string.sprint_ui_week_calendar_breakdown_a33306))
        SprintPanel {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                weekDays.forEach { date ->
                    val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
                    val shortDate = "${date.month.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth}"
                    val steps = state.weekSteps[date]
                    val classification = DateRecordState.classify(
                        date = date,
                        today = state.today,
                        hasRecord = steps != null,
                        isZero = steps == 0L
                    )
                    val isActive = classification == DateRecordClassification.Recorded

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(dayName, style = SprintTheme.typography.componentTitle, color = if (isActive) colors.textPrimary else colors.textSecondary)
                            Text(shortDate, style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }

                        val statusText = when (classification) {
                            DateRecordClassification.Future -> "Future date"
                            DateRecordClassification.Recorded -> "${number.format(steps)} steps"
                            DateRecordClassification.RecordedZero -> "0 recorded steps"
                            DateRecordClassification.Missing -> when (val display = state.weekMeasurements[date]?.stepState) {
                                is SprintMetricDisplay.Unavailable -> androidx.compose.ui.res.stringResource(display.label)
                                else -> "No data recorded"
                            }
                        }

                        val statusColor = when (classification) {
                            DateRecordClassification.Recorded -> colors.categoryRecovery
                            DateRecordClassification.Future -> colors.disabledContent
                            DateRecordClassification.RecordedZero -> colors.textSecondary
                            DateRecordClassification.Missing -> colors.textSecondary
                        }

                        Text(
                            text = statusText,
                            style = SprintTheme.typography.body,
                            color = statusColor,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // About Active Days & Goal Adherence
        SprintSectionHeader(stringResource(R.string.sprint_ui_about_active_days_ce54a6))
        SprintPanel {
            Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                Text(
                    stringResource(R.string.sprint_ui_definition_data_honesty_b53e67),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.sprint_ui_an_active_day_is_defined_as_any_calendar_d07e4d),
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            }
        }
    }
}
