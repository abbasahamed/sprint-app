package com.sprint.health.feature.trends

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SPRINT_TYPOGRAPHY_SCALE_FACTOR
import com.sprint.health.ui.theme.SprintTheme
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
fun TrendsScreen(
    viewModel: TrendsViewModel,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDevelopment: Boolean = false,
    healthStatus: (@Composable (LocalDate, Collection<LocalDate>) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val scrollState = rememberScrollState()
    val bottomClearance = com.sprint.health.ui.components.rememberBottomBarClearance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space20)
    ) {
        // 1. Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isDevelopment) "Activity patterns & volume · Demo" else "Activity patterns & volume",
                    style = SprintTheme.typography.supportingLabel,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(space.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_trends_716f3f),
                    modifier = Modifier.semantics { heading() },
                    style = SprintTheme.typography.screenTitle,
                    color = colors.textPrimary
                )
            }
            SprintIconButton(
                icon = R.drawable.sprint_profile,
                label = stringResource(R.string.sprint_ui_profile_and_settings_9b3d12),
                onClick = onProfileClick,
                filled = true
            )
        }

        // 2. Period Selector
        SprintSegmentedControl(
            labels = TrendsPeriod.entries.map { it.displayName },
            selectedIndex = state.selectedPeriod.ordinal,
            onSelect = { index ->
                viewModel.selectPeriod(TrendsPeriod.entries[index])
            }
        )

        if (!state.isPeriodSupported) {
            // Honest Unsupported Period State (Month / Year)
            SprintGlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = space.space24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(SprintTheme.shapes.pill)
                            .background(colors.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(
                            icon = R.drawable.sprint_info,
                            tint = colors.brandAccent,
                            size = 24.dp
                        )
                    }
                    Text(
                        text = stringResource(R.string.sprint_ui_limited_history_077a02),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "${state.selectedPeriod.displayName} charts are unavailable. View recorded days and coverage for the current week.",
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = space.space16)
                    )
                    Spacer(Modifier.height(space.space4))
                    SprintSecondaryButton(
                        stringResource(R.string.sprint_ui_view_week_trends_dc94c2),
                        { viewModel.selectPeriod(TrendsPeriod.Week) }
                    )
                }
            }
        } else {
            // Supported Period (Week)
            val metrics = state.metrics
            val valid = state.stepRecords.values.filterNotNull()
            val max = valid.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            val weekEnd = state.weekStart.plusDays(6)

            if (healthStatus != null) {
                SprintGlassCard {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(space.panelPadding)
                    ) {
                        healthStatus(state.today, state.stepRecords.keys)
                    }
                }
            }

            // Main Steps Trends Chart Card
            SprintGlassCard(hero = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space16)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(
                            text = "${state.weekStart.month.getDisplayName(TextStyle.SHORT, locale)} ${state.weekStart.dayOfMonth} – ${weekEnd.month.getDisplayName(TextStyle.SHORT, locale)} ${weekEnd.dayOfMonth}, ${state.weekStart.year}",
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textSecondary
                        )
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val stackMetrics = maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.3f
                            if (stackMetrics) {
                                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                                    ) {
                                        Text(
                                            text = if (metrics.recordedDays > 0) number.format(metrics.totalSteps) else "—",
                                            style = SprintTheme.typography.largeMetric,
                                            color = colors.textPrimary,
                                            modifier = Modifier.alignByBaseline()
                                        )
                                        Text(
                                            text = stringResource(R.string.sprint_ui_total_steps_a6cd4b),
                                            style = SprintTheme.typography.body,
                                            color = colors.textSecondary,
                                            modifier = Modifier.alignByBaseline()
                                        )
                                    }
                                    if (metrics.averageSteps != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(space.space8)
                                        ) {
                                            Text(stringResource(R.string.sprint_ui_daily_avg_583dc4), style = SprintTheme.typography.caption, color = colors.textSecondary)
                                            Row(
                                                verticalAlignment = Alignment.Bottom,
                                                horizontalArrangement = Arrangement.spacedBy(space.space4)
                                            ) {
                                                Text(
                                                    text = number.format(metrics.averageSteps),
                                                    style = SprintTheme.typography.componentTitle,
                                                    color = colors.textActionAccent,
                                                    fontWeight = FontWeight.Bold,
                                                    softWrap = false,
                                                    modifier = Modifier.alignByBaseline()
                                                )
                                                Text(
                                                    text = stringResource(R.string.sprint_ui_day_ce4d56),
                                                    style = SprintTheme.typography.caption,
                                                    color = colors.textSecondary,
                                                    modifier = Modifier.alignByBaseline(),
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f, fill = false),
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                                    ) {
                                        Text(
                                            text = if (metrics.recordedDays > 0) number.format(metrics.totalSteps) else "—",
                                            style = SprintTheme.typography.largeMetric,
                                            color = colors.textPrimary,
                                            modifier = Modifier.alignByBaseline()
                                        )
                                        Text(
                                            text = stringResource(R.string.sprint_ui_total_steps_a6cd4b),
                                            style = SprintTheme.typography.body,
                                            color = colors.textSecondary,
                                            modifier = Modifier.alignByBaseline()
                                        )
                                    }
                                    if (metrics.averageSteps != null) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(stringResource(R.string.sprint_ui_daily_avg_583dc4), style = SprintTheme.typography.caption, color = colors.textSecondary)
                                            Row(
                                                verticalAlignment = Alignment.Bottom,
                                                horizontalArrangement = Arrangement.spacedBy(space.space4)
                                            ) {
                                                Text(
                                                    text = number.format(metrics.averageSteps),
                                                    style = SprintTheme.typography.componentTitle,
                                                    color = colors.textActionAccent,
                                                    fontWeight = FontWeight.Bold,
                                                    softWrap = false,
                                                    modifier = Modifier.alignByBaseline()
                                                )
                                                Text(
                                                    text = stringResource(R.string.sprint_ui_day_ce4d56),
                                                    style = SprintTheme.typography.caption,
                                                    color = colors.textSecondary,
                                                    modifier = Modifier.alignByBaseline(),
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Interactive Bar Chart
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                contentDescription = if (metrics.recordedDays == 0) "Weekly steps trend chart. Steps unavailable."
                                else "Weekly steps trend chart: ${number.format(metrics.totalSteps)} total steps across ${metrics.recordedDays} recorded days."
                            },
                        horizontalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        (0L..6L).forEach { offset ->
                            val date = state.weekStart.plusDays(offset)
                            val count = state.stepRecords[date]
                            val isSelected = date == state.selectedDate
                            val isToday = date == state.today
                            val isFuture = date > state.today

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !isFuture) { viewModel.selectDate(date) }
                                    .semantics { role = Role.Button },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(space.space4)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    when {
                                        count != null && count > 0L -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.6f)
                                                    .fillMaxHeight((count.toFloat() / max).coerceIn(0.08f, 1f))
                                                    .background(
                                                        if (isSelected) colors.progressAccent else colors.chartBarNeutral,
                                                        SprintTheme.shapes.controlSmall
                                                    )
                                            )
                                        }
                                        count == 0L -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.6f)
                                                    .height(3.dp)
                                                    .background(
                                                        if (isSelected) colors.progressAccent else colors.chartBarNeutral,
                                                        SprintTheme.shapes.pill
                                                    )
                                            )
                                        }
                                        isFuture -> {
                                            // Future date: empty
                                        }
                                        else -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.6f)
                                                    .height(2.dp)
                                                    .background(
                                                        colors.divider.copy(alpha = 0.5f),
                                                        SprintTheme.shapes.pill
                                                    )
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                                    style = SprintTheme.typography.caption,
                                    color = when {
                                        isSelected -> colors.textPrimary
                                        isFuture -> colors.disabledContent
                                        else -> colors.textSecondary
                                    },
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else null
                                )
                            }
                        }
                    }

                    // Selected Date Detail Panel
                    state.selectedDate?.let { sel ->
                        val selectedCount = state.stepRecords[sel]
                        SprintDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = sel.format(dateFormat),
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = selectedCount?.let { "${number.format(it)} steps" } ?: "—",
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (selectedCount != null) {
                                val selGoal = state.goals[sel] ?: 10000L
                                Box(
                                    modifier = Modifier
                                        .clip(SprintTheme.shapes.pill)
                                        .background(colors.surfaceElevated)
                                        .padding(horizontal = space.space8, vertical = space.space4)
                                ) {
                                    Text(
                                        text = if (selectedCount >= selGoal) "Goal achieved" else "${number.format(selGoal - selectedCount)} remaining",
                                        style = SprintTheme.typography.caption,
                                        color = if (selectedCount >= selGoal) colors.statusSuccess else colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Summary Analytics Cards (2x2 Grid)
            SprintSectionHeader(stringResource(R.string.sprint_ui_summary_analytics_a67dc0))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                // Recorded-day average
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_recorded_avg_1b4146), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = metrics.averageSteps?.let { number.format(it) } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Across ${metrics.recordedDays} recorded days",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // Best day
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_best_day_d62946), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = metrics.bestDaySteps?.let { number.format(it) } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textActionAccent
                            )
                            Text(
                                text = metrics.bestDayDate?.format(dateFormat) ?: "No records",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                // Active days
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_active_days_340f3c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = if (metrics.recordedDays > 0) "${metrics.activeDays} days" else "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary
                            )
                            Text(
                                text = stringResource(R.string.sprint_ui_with_recorded_activity_02d5c0),
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // Goals achieved
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_goals_reached_294872), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = if (metrics.totalGoalDays > 0) "${metrics.goalsAchieved} of ${metrics.totalGoalDays}" else "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = if (metrics.goalsAchieved > 0) colors.statusSuccess else colors.textSecondary
                            )
                            Text(
                                text = stringResource(R.string.sprint_ui_compared_against_applicable_daily_goals_4e1e48),
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                // Weekly hydration volume
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_weekly_hydration_eb7f78), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = metrics.weeklyHydrationMl?.let { "${number.format(it / 1000.0)} L" } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.categoryHydration
                            )
                            Text(
                                text = if (metrics.weeklyHydrationMl != null) "Total recorded volume" else "No hydration logged",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }
                }

                // Daily hydration average
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_daily_hydration_avg_897715), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            val avgMl = metrics.weeklyHydrationMl?.let { it / 7 }
                            Text(
                                text = avgMl?.let { "${number.format(it / 1000.0)} L" } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (avgMl != null) "7-day average" else "No hydration logged",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            // Movement trends (Distance & Energy)
            SprintSectionHeader(stringResource(R.string.sprint_ui_movement_totals_c2d3eb))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_distance_423208), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = metrics.totalDistanceKm?.let { String.format(java.util.Locale.US, "%.1f km", it) } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary
                            )
                            Text(if (metrics.totalDistanceKm != null) "Weekly total" else "No distance recorded", style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    SprintGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_active_energy_63a05d), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = metrics.totalEnergyKcal?.let { "${number.format(it)} kcal" } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary
                            )
                            Text(if (metrics.totalEnergyKcal != null) "Weekly total" else "No energy recorded", style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }
                    }
                }
            }
            if (metrics.totalExerciseDurationSeconds != null) {
                SprintGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                            Text(stringResource(R.string.sprint_ui_recorded_exercise_time_e2e1d7), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            Text(
                                text = "${metrics.totalExerciseDurationSeconds / 60L} min",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.categoryActivity
                            )
                            Text(stringResource(R.string.sprint_ui_weekly_recorded_exercise_duration_854b75), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }
                    }
                }
            }

            // Body weight trends
            TrendsBodyWeightSection(
                summary = metrics.weightSummary,
                weightUnit = state.selectedWeightUnit,
                weekStart = state.weekStart,
                today = state.today,
                locale = locale
            )

            // Strength & Workouts trends
            TrendsWorkoutSection(
                metrics = metrics,
                isDevelopment = isDevelopment
            )

            // Recovery & Sleep trends
            SprintSectionHeader(stringResource(R.string.sprint_ui_recovery_sleep_3bca93))
            SprintGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(stringResource(R.string.sprint_ui_sleep_trends_b07436), style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                        Text(
                            text = if (metrics.averageSleepDurationMinutes != null) {
                                "Average duration · ${metrics.totalSleepSessions} recorded nights"
                            } else "No sleep sessions recorded in this period",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = if (metrics.averageSleepDurationMinutes != null) {
                            val hrs = metrics.averageSleepDurationMinutes / 60
                            val mins = metrics.averageSleepDurationMinutes % 60
                            "${hrs}h ${String.format(java.util.Locale.US, "%02dm", mins)}"
                        } else "—",
                        style = SprintTheme.typography.secondaryMetric,
                        color = if (metrics.averageSleepDurationMinutes != null) colors.categorySleep else colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendsBodyWeightSection(
    summary: TrendsWeightSummary,
    weightUnit: WeightUnit,
    weekStart: LocalDate,
    today: LocalDate,
    locale: java.util.Locale
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val number = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }

    SprintSectionHeader(stringResource(R.string.sprint_ui_body_weight_trends_946740))
    if (summary.points.isEmpty()) {
        SprintGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                    Text(stringResource(R.string.sprint_ui_weight_trends_1a188f), style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                    Text(
                        stringResource(R.string.sprint_ui_no_weight_logged_in_this_period_discrete_4fb530),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
                Text("—", style = SprintTheme.typography.secondaryMetric, color = colors.textSecondary)
            }
        }
    } else {
        val latestVal = summary.latestDisplayValue(weightUnit)
        val deltaVal = summary.deltaDisplayValue(weightUnit)
        val earliestVal = summary.earliestDisplayValue(weightUnit)

        SprintGlassCard(hero = true) {
            Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(stringResource(R.string.sprint_ui_latest_weight_713209), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(space.space4)
                        ) {
                            Text(
                                text = latestVal?.let { number.format(it) } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary,
                                modifier = Modifier.alignByBaseline()
                            )
                            Text(
                                text = weightUnit.symbol,
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                        val periodLabel = "${weekStart.month.getDisplayName(TextStyle.SHORT, locale)} ${weekStart.dayOfMonth}–${weekStart.plusDays(6).dayOfMonth}"
                        Text(
                            text = "Period: $periodLabel",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }

                    if (deltaVal != null) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(space.space4)
                        ) {
                            Text(stringResource(R.string.sprint_ui_period_change_315f5c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            val sign = if (deltaVal > 0) "+" else ""
                            Text(
                                text = "$sign${number.format(deltaVal)} ${weightUnit.symbol}",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.categoryRecovery
                            )
                            Text(
                                text = "vs earliest (${number.format(earliestVal ?: 0.0)} ${weightUnit.symbol})",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.sprint_ui_single_measurement_408e93),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                }

                BodyWeightPointsChart(
                    points = summary.points,
                    weightUnit = weightUnit,
                    weekStart = weekStart,
                    locale = locale
                )

                Text(
                    text = stringResource(R.string.sprint_ui_aggregation_latest_measurement_of_each_d_61582f),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun BodyWeightPointsChart(
    points: List<TrendsWeightPoint>,
    weightUnit: WeightUnit,
    weekStart: LocalDate,
    locale: java.util.Locale
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val number = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }

    val pointMap = remember(points) { points.associateBy { it.date } }
    val minWeight = points.minOf { it.displayValue(weightUnit) }
    val maxWeight = points.maxOf { it.displayValue(weightUnit) }
    val range = (maxWeight - minWeight).coerceAtLeast(0.5)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = space.space8),
        verticalArrangement = Arrangement.spacedBy(space.space8)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            (0L..6L).forEach { offset ->
                val date = weekStart.plusDays(offset)
                val pt = pointMap[date]
                val dayLabel = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (pt != null) {
                        val displayVal = pt.displayValue(weightUnit)
                        Text(
                            text = number.format(displayVal),
                            style = SprintTheme.typography.captionMicro,
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(space.space4))
                        val fraction = if (range > 0) ((displayVal - minWeight) / range).toFloat() else 0.5f
                        val barHeight = (28 + fraction * 42).dp
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(barHeight)
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.categoryRecovery)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(colors.surfaceElevated)
                        )
                    }
                    Spacer(Modifier.height(space.space8))
                    Text(
                        text = dayLabel,
                        style = SprintTheme.typography.caption,
                        color = if (pt != null) colors.textPrimary else colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendsWorkoutSection(
    metrics: TrendsMetrics,
    isDevelopment: Boolean
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintSectionHeader(stringResource(R.string.sprint_ui_strength_workouts_253dbb))

    if (metrics.totalWorkouts == 0) {
        SprintGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                    Text(stringResource(R.string.sprint_ui_workout_trends_d4383b), style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                    Text(
                        stringResource(R.string.sprint_ui_no_completed_workouts_in_this_period_off_2ed167),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
                Text("—", style = SprintTheme.typography.secondaryMetric, color = colors.textSecondary)
            }
        }
    } else {
        SprintGlassCard(hero = true) {
            Column(
                modifier = Modifier.padding(vertical = space.space4),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.sprint_ui_workouts_completed_654c80), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            "${metrics.totalWorkouts}",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textPrimary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.sprint_ui_total_duration_03d44b), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        val mins = metrics.totalWorkoutDurationSeconds / 60
                        Text(
                            "${mins} min",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textPrimary
                        )
                    }
                }

                SprintDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.sprint_ui_total_volume_7d4a00), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            "${String.format(Locale.US, "%.1f", metrics.totalWorkoutVolumeKg)} kg",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textActionAccent
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.sprint_ui_active_training_days_9239a6), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            "${metrics.workoutDaysCount} days",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

