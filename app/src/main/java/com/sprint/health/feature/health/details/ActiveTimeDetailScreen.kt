package com.sprint.health.feature.health.details

import com.sprint.health.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import java.time.format.TextStyle
import kotlin.math.roundToInt

@Composable
fun ActiveTimeDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val m = state.weekMeasurements[state.selectedDate] ?: state.measurements
    val reading = (m.activeTime as? SprintMetricDisplay.Reading)?.value

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_active_time_e3be4b),
        category = "Movement",
        onBack = onBack,
        isDevelopment = isDevelopment,
        modifier = modifier
    ) {
        if (reading != null) {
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
                                .background(colors.categoryActivityContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            SprintIcon(SprintIcons.ActiveTime, tint = colors.categoryActivity, size = 18.dp)
                        }
                        Text(
                            text = stringResource(R.string.sprint_ui_today_s_active_time_c88247),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textSecondary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(
                            text = reading,
                            style = SprintTheme.typography.heroActivityNumber,
                            color = colors.textPrimary,
                            modifier = Modifier.alignByBaseline()
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_min_b6c935),
                            style = SprintTheme.typography.metricUnit,
                            color = colors.textSecondary,
                            modifier = Modifier.alignByBaseline()
                        )
                    }

                    Text(
                        text = stringResource(R.string.sprint_ui_duration_of_brisk_walking_running_and_ph_81b35d),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }

            // Weekly Active Time Breakdown
            SprintSectionHeader(stringResource(R.string.sprint_ui_weekly_active_time_a25a3e))
            SprintPanel {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    val weekDays = (0..6).map { state.weekStart.plusDays(it.toLong()) }
                    val recordedMinutes = mutableListOf<Int>()

                    val dayRows = weekDays.map { date ->
                        val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
                        val shortDate = "${date.month.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth}"
                        val dayMeasurement = state.weekMeasurements[date]
                        val minStr = (dayMeasurement?.activeTime as? SprintMetricDisplay.Reading)?.value
                        val minVal = minStr?.toIntOrNull()
                        if (minVal != null && date <= state.today) {
                            recordedMinutes.add(minVal)
                        }
                        val classification = DateRecordState.classify(
                            date = date,
                            today = state.today,
                            hasRecord = minVal != null,
                            isZero = minVal == 0
                        )
                        val displayStr = when (classification) {
                            DateRecordClassification.Future -> "Future date"
                            DateRecordClassification.Recorded -> "$minStr min"
                            DateRecordClassification.RecordedZero -> "0 min"
                            DateRecordClassification.Missing -> "—"
                        }
                        Triple("$dayName ($shortDate)", displayStr, classification == DateRecordClassification.Recorded)
                    }

                    dayRows.forEach { (dayLabel, time, active) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(dayLabel, style = SprintTheme.typography.componentTitle, color = if (active) colors.textPrimary else colors.textSecondary)
                            Text(time, style = SprintTheme.typography.body, color = if (active) colors.categoryActivity else colors.textSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }

                    SprintDivider()

                    val totalMinutes = recordedMinutes.sum()
                    val totalDisplay = if (totalMinutes >= 60) {
                        "${totalMinutes / 60}h ${totalMinutes % 60}m"
                    } else {
                        "$totalMinutes min"
                    }
                    val avgMinutes = if (recordedMinutes.isNotEmpty()) {
                        (totalMinutes.toDouble() / recordedMinutes.size).roundToInt()
                    } else 0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.sprint_ui_total_active_082197), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(totalDisplay, style = SprintTheme.typography.largeMetric, color = colors.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Daily average (${recordedMinutes.size} recorded days)", style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text("$avgMinutes min/day", style = SprintTheme.typography.componentTitle, color = colors.categoryActivity, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // About Active Time
            SprintSectionHeader(stringResource(R.string.sprint_ui_about_active_time_bbf959))
            SprintPanel {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    Text(
                        stringResource(R.string.sprint_ui_measuring_physical_exertion_239e89),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_active_time_accumulates_when_cadence_or__d131d5),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            // Honest Unavailable State
            SprintPanel {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = space.space24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    SprintIcon(SprintIcons.ActiveTime, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_active_time_records_593c2c),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_active_time_will_accumulate_as_physical__6357b0),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}


