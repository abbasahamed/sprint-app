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
fun SleepDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val m = state.weekMeasurements[state.selectedDate] ?: state.measurements
    val reading = (m.sleep as? SprintMetricDisplay.Reading)?.value

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_sleep_3cac34),
        category = "Daily wellness",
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
                                .background(colors.categorySleepContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            SprintIcon(SprintIcons.Sleep, tint = colors.categorySleep, size = 18.dp)
                        }
                        Text(
                            text = stringResource(R.string.sprint_ui_time_asleep_231fbf),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textSecondary
                        )
                    }

                    Text(
                        text = reading,
                        style = SprintTheme.typography.heroActivityNumber,
                        color = colors.textPrimary
                    )

                    val session = m.sleepSession
                    val contextText = when {
                        session != null -> "Last night · Bedtime ${session.formatBedtime(java.time.ZoneId.systemDefault(), locale)} · Wake up ${session.formatWakeTime(java.time.ZoneId.systemDefault(), locale)}"
                        isDevelopment -> "Last night · Bedtime 11:15 PM · Wake up 6:57 AM"
                        else -> "Last night · Connected sleep session"
                    }

                    Text(
                        text = contextText,
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }

            // Sleep Stages Breakdown (when available) or honest notice
            val stages = m.sleepSession?.stages ?: emptyList()
            if (stages.isNotEmpty()) {
                SprintSectionHeader(stringResource(R.string.sprint_ui_sleep_stages_52045a))
                SprintPanel {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(space.space12)
                    ) {
                        val totalStageMinutes = stages.sumOf { it.durationMinutes }.coerceAtLeast(1)
                        stages.forEach { stage ->
                            val percent = (stage.durationMinutes * 100) / totalStageMinutes
                            val stageColor = when (stage.stage) {
                                5 -> colors.categorySleep // Deep
                                6 -> colors.categoryActivity // REM
                                4 -> colors.categoryRecovery // Light
                                1, 7 -> colors.statusWarning // Awake
                                else -> colors.textSecondary
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(stageColor)
                                    )
                                    Text(stage.stageName, style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(space.space4)
                                ) {
                                    Text("${stage.durationMinutes}m", style = SprintTheme.typography.body, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("($percent%)", style = SprintTheme.typography.caption, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            } else if (m.sleepSession != null) {
                SprintSectionHeader(stringResource(R.string.sprint_ui_sleep_stages_52045a))
                SprintPanel {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        Text(stringResource(R.string.sprint_ui_stage_breakdown_unavailable_083931), style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                        Text(
                            stringResource(R.string.sprint_ui_total_duration_recorded_without_detailed_91fd96),
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Sleep Duration History
            SprintSectionHeader(stringResource(R.string.sprint_ui_sleep_history_6a4c85))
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
                        val sleepStr = (dayMeasurement?.sleep as? SprintMetricDisplay.Reading)?.value
                        val sleepMin = parseSleepMinutes(sleepStr)
                        if (sleepMin != null && date <= state.today) {
                            recordedMinutes.add(sleepMin)
                        }
                        val classification = DateRecordState.classify(
                            date = date,
                            today = state.today,
                            hasRecord = sleepStr != null,
                            isZero = false
                        )
                        val displayStr = when (classification) {
                            DateRecordClassification.Future -> "Future date"
                            DateRecordClassification.Recorded -> sleepStr ?: "—"
                            DateRecordClassification.RecordedZero -> "0h 00m"
                            DateRecordClassification.Missing -> "—"
                        }
                        Triple("$dayName night ($shortDate)", displayStr, classification == DateRecordClassification.Recorded)
                    }

                    dayRows.forEach { (nightLabel, dur, active) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(nightLabel, style = SprintTheme.typography.componentTitle, color = if (active) colors.textPrimary else colors.textSecondary)
                            Text(dur, style = SprintTheme.typography.body, color = if (active) colors.categorySleep else colors.textSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }

                    SprintDivider()

                    val avgMinutes = if (recordedMinutes.isNotEmpty()) {
                        (recordedMinutes.sum().toDouble() / recordedMinutes.size).roundToInt()
                    } else 0
                    val avgDisplay = "${avgMinutes / 60}h ${String.format("%02dm", avgMinutes % 60)}"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.sprint_ui_target_duration_fb821c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Spacer(Modifier.height(space.space4))
                            Text(stringResource(R.string.sprint_ui_8h_00m_45907c), style = SprintTheme.typography.largeMetric, color = colors.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Average (${recordedMinutes.size} nights)", style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Spacer(Modifier.height(space.space4))
                            Text(avgDisplay, style = SprintTheme.typography.largeMetric, color = colors.categorySleep)
                        }
                    }
                }
            }

            // Sleep Measurement Disclosure
            SprintSectionHeader(stringResource(R.string.sprint_ui_sleep_measurement_notice_dd7b0d))
            SprintPanel {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    Text(
                        stringResource(R.string.sprint_ui_clinical_accuracy_hardware_c6c6c3),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_detailed_sleep_staging_rem_deep_light_re_61b74a),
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
                    SprintIcon(SprintIcons.Sleep, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_sleep_records_c046d3),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_sleep_duration_will_appear_once_connecte_c38faa),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

internal fun parseSleepMinutes(str: String?): Int? {
    if (str == null) return null
    val match = Regex("""(\d+)h\s*(\d*)m?""").find(str) ?: return null
    val hours = match.groupValues[1].toIntOrNull() ?: 0
    val minutes = match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
    return hours * 60 + minutes
}


