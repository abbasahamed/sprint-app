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

@Composable
fun DistanceDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val m = state.weekMeasurements[state.selectedDate] ?: state.measurements
    val reading = (m.distance as? SprintMetricDisplay.Reading)?.value

    val numberFormat = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_distance_423208),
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
                            SprintIcon(SprintIcons.Distance, tint = colors.categoryActivity, size = 18.dp)
                        }
                        Text(
                            text = stringResource(R.string.sprint_ui_today_s_distance_c8741e),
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
                            text = stringResource(R.string.sprint_ui_km_08ec69),
                            style = SprintTheme.typography.metricUnit,
                            color = colors.textSecondary,
                            modifier = Modifier.alignByBaseline()
                        )
                    }

                    Text(
                        text = stringResource(R.string.sprint_ui_recorded_via_activity_provider_level_gro_1d4922),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }

            // Weekly Distance Distribution Panel
            SprintSectionHeader(stringResource(R.string.sprint_ui_weekly_distance_8fce27))
            SprintPanel {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    val weekDays = (0..6).map { state.weekStart.plusDays(it.toLong()) }
                    val recordedDistances = mutableListOf<Double>()

                    val dayRows = weekDays.map { date ->
                        val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
                        val shortDate = "${date.month.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth}"
                        val dayMeasurement = state.weekMeasurements[date]
                        val distStr = (dayMeasurement?.distance as? SprintMetricDisplay.Reading)?.value
                        val distVal = distStr?.toDoubleOrNull()
                        if (distVal != null && date <= state.today) {
                            recordedDistances.add(distVal)
                        }
                        val classification = DateRecordState.classify(
                            date = date,
                            today = state.today,
                            hasRecord = distVal != null,
                            isZero = distVal == 0.0
                        )
                        val displayStr = when (classification) {
                            DateRecordClassification.Future -> "Future date"
                            DateRecordClassification.Recorded -> "$distStr km"
                            DateRecordClassification.RecordedZero -> "0.0 km"
                            DateRecordClassification.Missing -> "—"
                        }
                        Triple("$dayName ($shortDate)", displayStr, classification == DateRecordClassification.Recorded)
                    }

                    dayRows.forEach { (dayLabel, dist, active) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(dayLabel, style = SprintTheme.typography.componentTitle, color = if (active) colors.textPrimary else colors.textSecondary)
                            Text(dist, style = SprintTheme.typography.body, color = if (active) colors.categoryActivity else colors.textSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }

                    SprintDivider()

                    val totalDistance = recordedDistances.sum()
                    val avgDistance = if (recordedDistances.isNotEmpty()) totalDistance / recordedDistances.size else 0.0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.sprint_ui_total_recorded_83714c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text("${numberFormat.format(totalDistance)} km", style = SprintTheme.typography.largeMetric, color = colors.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Daily average (${recordedDistances.size} recorded days)", style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text("${numberFormat.format(avgDistance)} km/day", style = SprintTheme.typography.componentTitle, color = colors.categoryActivity, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // About Metric Information
            SprintSectionHeader(stringResource(R.string.sprint_ui_about_distance_c1035a))
            SprintPanel {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    Text(
                        stringResource(R.string.sprint_ui_how_distance_is_calculated_144f72),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_distance_measures_cumulative_ground_trav_03f2fe),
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
                    SprintIcon(SprintIcons.Distance, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_distance_records_07dbfa),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_distance_data_will_appear_once_activity__9047cf),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}


