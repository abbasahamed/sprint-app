package com.sprint.health.feature.steps

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import com.sprint.health.feature.trends.TrendsCalculations
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
fun StepsScreen(
    viewModel: StepsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    isDevelopment: Boolean = false,
    healthStatus: (@Composable (LocalDate, Collection<LocalDate>) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val m = state.measurements
    val scrollState = rememberScrollState()
    val bottomClearance = com.sprint.health.ui.components.rememberBottomBarClearance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        // 1. Header with back button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_back_b52b36),
                onClick = onBack,
                filled = true
            )
            Spacer(Modifier.width(space.space12))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sprint_ui_activity_movement_fd94aa),
                    style = SprintTheme.typography.supportingLabel,
                    color = colors.textSecondary
                )
                Text(
                    text = stringResource(R.string.sprint_ui_steps_cdde4f),
                    modifier = Modifier.semantics { heading() },
                    style = SprintTheme.typography.screenTitle,
                    color = colors.textPrimary
                )
            }
        }

        if (isDevelopment) Text(stringResource(R.string.sprint_ui_demo_e52c85), style = SprintTheme.typography.caption, color = colors.textActionAccent)

        // 2. Period Switcher (Day / Week)
        SprintSegmentedControl(
            labels = listOf("Day", "Week"),
            selectedIndex = if (state.period == StepsPeriod.Day) 0 else 1,
            onSelect = { index ->
                viewModel.selectPeriod(if (index == 0) StepsPeriod.Day else StepsPeriod.Week)
            }
        )

        if (state.period == StepsPeriod.Day) {
            // Relocated Calendar Selector for Day mode
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val canFitSevenDays = maxWidth >= 360.dp && LocalDensity.current.fontScale < 1.3f
                if (canFitSevenDays) {
                    SprintWeekSelector(
                        weekStart = state.weekStart,
                        today = state.today,
                        selectedDate = state.selectedDate,
                        onSelect = viewModel::selectDate,
                        onPreviousWeek = { viewModel.moveWeek(-1) },
                        onNextWeek = { viewModel.moveWeek(1) },
                        onReturnToToday = viewModel::returnToToday
                    )
                } else {
                    CompactDateSelector(
                        selectedDate = state.selectedDate,
                        today = state.today,
                        onSelectDate = viewModel::selectDate,
                        onReturnToToday = viewModel::returnToToday
                    )
                }
            }

            // Hero Activity Dial
            SprintPanel(hero = true) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    SprintSectionHeader(stringResource(R.string.sprint_ui_daily_activity_230098))
                    SprintDial(
                        m.stepState,
                        m.steps,
                        m.goal,
                        animateUpdates = state.selectedDate == state.today
                    )
                    val summary = when {
                        m.steps == null -> if (healthStatus == null) "No step reading for this date" else null
                        m.goal == null || m.goal <= 0 -> "Daily goal unavailable"
                        m.steps >= m.goal -> "Daily goal achieved"
                        else -> "${number.format(m.goal - m.steps)} steps remaining"
                    }
                    if (summary != null) Text(
                        text = summary,
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    healthStatus?.invoke(state.selectedDate, emptyList())
                }
            }

            // Secondary movement metrics
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Box(Modifier.weight(1f)) {
                    StepsMetricCard(
                        label = "Distance",
                        display = m.distance,
                        unit = "km",
                        icon = R.drawable.sprint_distance
                    )
                }
                Box(Modifier.weight(1f)) {
                    StepsMetricCard(
                        label = "Energy",
                        display = m.energy,
                        unit = "kcal",
                        icon = R.drawable.sprint_energy
                    )
                }
                Box(Modifier.weight(1f)) {
                    StepsMetricCard(
                        label = "Active time",
                        display = m.activeTime,
                        unit = "min",
                        icon = R.drawable.sprint_time
                    )
                }
            }

            // Mini Week Distribution
            SprintWeeklyBarChart(
                weekStart = state.weekStart,
                selectedDate = state.selectedDate,
                today = state.today,
                goal = m.goal ?: 10000L,
                weekSteps = state.weekSteps,
                onSelectDate = viewModel::selectDate
            )
        } else {
            // Week Mode
            val valid = state.weekSteps.values.filterNotNull()
            val total = TrendsCalculations.totalSteps(state.weekSteps)
            val avg = TrendsCalculations.averageStepsPerRecordedDay(state.weekSteps)
            val goal = m.goal ?: 10000L
            val eligible = TrendsCalculations.goalEligibleDays(state.weekSteps, state.today, goal)
            val (daysMet, goalDays) = TrendsCalculations.goalsAchieved(eligible, goal)

            // Week Range & Navigation
            val weekEnd = state.weekStart.plusDays(6)
            val weekRangeStr = "${state.weekStart.month.getDisplayName(TextStyle.SHORT, locale)} ${state.weekStart.dayOfMonth} – " +
                "${if (state.weekStart.month == weekEnd.month) "" else weekEnd.month.getDisplayName(TextStyle.SHORT, locale) + " "}${weekEnd.dayOfMonth}, ${weekEnd.year}"

            SprintPanel(hero = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SprintIconButton(
                            icon = R.drawable.sprint_chevron_start,
                            label = stringResource(R.string.sprint_ui_previous_week_c4970e),
                            onClick = { viewModel.moveWeek(-1) }
                        )
                        Text(
                            text = weekRangeStr,
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        SprintIconButton(
                            icon = R.drawable.sprint_chevron_end,
                            label = stringResource(R.string.sprint_ui_next_week_5a2076),
                            onClick = { viewModel.moveWeek(1) },
                            enabled = weekEnd < state.today
                        )
                    }

                    healthStatus?.invoke(state.today, state.weekSteps.keys)

                    // Big weekly total stat
                    Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                        Text(
                            text = stringResource(R.string.sprint_ui_total_steps_dc801e),
                            style = SprintTheme.typography.supportingLabel,
                            color = colors.textSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(space.space8)
                        ) {
                            Text(
                                text = if (valid.isNotEmpty()) number.format(total) else "—",
                                style = SprintTheme.typography.heroActivityNumber,
                                color = colors.textPrimary
                            )
                            if (valid.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.sprint_ui_steps_657891),
                                    style = SprintTheme.typography.body,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(bottom = space.space8)
                                )
                            }
                        }
                    }

                    // Secondary stats row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.sprint_ui_recorded_day_avg_03807e),
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                            Text(
                                text = avg?.let { "${number.format(it)} / day" } ?: "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = colors.textPrimary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.sprint_ui_goal_reached_be1f2f),
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                            Text(
                                text = if (goalDays > 0) "$daysMet of $goalDays days" else "—",
                                style = SprintTheme.typography.secondaryMetric,
                                color = if (daysMet > 0) colors.textActionAccent else colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Interactive Weekly Bar Chart
            SprintWeeklyBarChart(
                weekStart = state.weekStart,
                selectedDate = state.selectedDate,
                today = state.today,
                goal = goal,
                weekSteps = state.weekSteps,
                onSelectDate = {
                    viewModel.selectDate(it)
                    viewModel.selectPeriod(StepsPeriod.Day)
                }
            )
        }
    }
}

@Composable
private fun StepsMetricCard(
    label: String,
    display: SprintMetricDisplay,
    unit: String,
    icon: Int,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintPanel(
        modifier = modifier
            .fillMaxWidth()
            .clip(SprintTheme.shapes.panelStandard)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space4)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space4)
            ) {
                SprintIcon(
                    icon = icon,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }
            val valueText = when (display) {
                is SprintMetricDisplay.Reading -> display.value
                else -> "—"
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = valueText,
                    style = SprintTheme.typography.secondaryMetric,
                    color = if (display is SprintMetricDisplay.Reading) colors.textPrimary else colors.textSecondary,
                    modifier = Modifier.alignByBaseline()
                )
                if (display is SprintMetricDisplay.Reading && unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }
        }
    }
}

@Composable
private fun SprintWeeklyBarChart(
    weekStart: LocalDate,
    selectedDate: LocalDate,
    today: LocalDate,
    goal: Long,
    weekSteps: Map<LocalDate, Long?>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val valid = weekSteps.values.filterNotNull()
    val maxSteps = (valid + listOf(goal)).maxOrNull()?.coerceAtLeast(goal) ?: goal

    SprintPanel(
        modifier = modifier
            .fillMaxWidth()
            .clip(SprintTheme.shapes.panelStandard)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_weekly_activity_a4854b),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Goal: ${number.format(goal)}",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }

            // 7 Bar Columns
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalAlignment = Alignment.Bottom
            ) {
                (0L..6L).forEach { offset ->
                    val day = weekStart.plusDays(offset)
                    val count = weekSteps[day]
                    val isSelected = day == selectedDate
                    val isToday = day == today
                    val isFuture = day > today
                    val targetFraction = when {
                        count != null && maxSteps > 0 -> (count.toFloat() / maxSteps).coerceIn(0.04f, 1f)
                        count == 0L -> 0.03f
                        else -> 0f
                    }
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = tween(durationMillis = 350, easing = EaseOutCubic),
                        label = "BarHeightAnimation"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isFuture) { onSelectDate(day) }
                            .semantics {
                                role = Role.Button
                                contentDescription = "${day.dayOfWeek.getDisplayName(TextStyle.FULL, locale)}: " +
                                    (count?.let { "${number.format(it)} steps" } ?: "No data")
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        // Bar Box
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (animatedFraction > 0f) {
                                val barColor = when {
                                    isSelected -> colors.progressAccent
                                    count != null && count >= goal -> colors.progressAccent
                                    else -> colors.chartBarNeutral
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.65f)
                                        .fillMaxHeight(animatedFraction)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                        .background(barColor)
                                        .then(
                                            if (isSelected) Modifier.border(1.5.dp, colors.textPrimary, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                            else Modifier
                                        )
                                )
                            } else {
                                // Missing / future dot or empty dash
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(colors.disabledContent.copy(alpha = 0.5f))
                                )
                            }
                        }

                        Spacer(Modifier.height(space.space8))

                        // Day label (M, T, W, T, F, S, S)
                        val dayLabel = day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                        Text(
                            text = dayLabel,
                            style = SprintTheme.typography.caption,
                            color = when {
                                isSelected -> colors.brandAccent
                                isToday -> colors.textPrimary
                                isFuture -> colors.disabledContent
                                else -> colors.textSecondary
                            },
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )

                        // Today indicator dot
                        if (isToday) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(colors.brandAccent)
                            )
                        } else {
                            Spacer(Modifier.height(5.dp))
                        }
                    }
                }
            }
        }
    }
}
