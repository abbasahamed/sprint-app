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
fun ActiveEnergyDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val m = state.weekMeasurements[state.selectedDate] ?: state.measurements
    val reading = (m.energy as? SprintMetricDisplay.Reading)?.value

    val numberFormat = remember(locale) {
        NumberFormat.getIntegerInstance(locale)
    }

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_active_energy_63a05d),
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
                            SprintIcon(SprintIcons.ActiveEnergy, tint = colors.categoryActivity, size = 18.dp)
                        }
                        Text(
                            text = stringResource(R.string.sprint_ui_today_s_active_energy_b3cd35),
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
                            text = stringResource(R.string.sprint_ui_kcal_72037b),
                            style = SprintTheme.typography.metricUnit,
                            color = colors.textSecondary,
                            modifier = Modifier.alignByBaseline()
                        )
                    }

                    Text(
                        text = stringResource(R.string.sprint_ui_calories_burned_strictly_through_movemen_587b8f),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }

            // Weekly Active Energy Breakdown
            SprintSectionHeader(stringResource(R.string.sprint_ui_weekly_active_energy_b106f7))
            SprintPanel {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    val weekDays = (0..6).map { state.weekStart.plusDays(it.toLong()) }
                    val recordedEnergies = mutableListOf<Int>()

                    val dayRows = weekDays.map { date ->
                        val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
                        val shortDate = "${date.month.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth}"
                        val dayMeasurement = state.weekMeasurements[date]
                        val energyStr = (dayMeasurement?.energy as? SprintMetricDisplay.Reading)?.value
                        val energyVal = energyStr?.toIntOrNull()
                        if (energyVal != null && date <= state.today) {
                            recordedEnergies.add(energyVal)
                        }
                        val classification = DateRecordState.classify(
                            date = date,
                            today = state.today,
                            hasRecord = energyVal != null,
                            isZero = energyVal == 0
                        )
                        val displayStr = when (classification) {
                            DateRecordClassification.Future -> "Future date"
                            DateRecordClassification.Recorded -> "$energyStr kcal"
                            DateRecordClassification.RecordedZero -> "0 kcal"
                            DateRecordClassification.Missing -> "—"
                        }
                        Triple("$dayName ($shortDate)", displayStr, classification == DateRecordClassification.Recorded)
                    }

                    dayRows.forEach { (dayLabel, energy, active) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(dayLabel, style = SprintTheme.typography.componentTitle, color = if (active) colors.textPrimary else colors.textSecondary)
                            Text(energy, style = SprintTheme.typography.body, color = if (active) colors.categoryActivity else colors.textSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }

                    SprintDivider()

                    val totalEnergy = recordedEnergies.sum()
                    val avgEnergy = if (recordedEnergies.isNotEmpty()) totalEnergy / recordedEnergies.size else 0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.sprint_ui_total_recorded_83714c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text("${numberFormat.format(totalEnergy)} kcal", style = SprintTheme.typography.largeMetric, color = colors.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Daily average (${recordedEnergies.size} recorded days)", style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text("${numberFormat.format(avgEnergy)} kcal/day", style = SprintTheme.typography.componentTitle, color = colors.categoryActivity, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Energy Expenditure Principles
            SprintSectionHeader(stringResource(R.string.sprint_ui_active_vs_basal_energy_e518d3))
            SprintPanel {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    Text(
                        stringResource(R.string.sprint_ui_acsm_standard_definition_7a74a4),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_active_energy_measures_calories_expended_3b167a),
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
                    SprintIcon(SprintIcons.ActiveEnergy, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_active_energy_records_759ec1),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_active_energy_measurements_will_appear_o_e85175),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
