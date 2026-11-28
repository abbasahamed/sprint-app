package com.sprint.health.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/**
 * Sprint Experience 3.0 — Today/Home Dashboard.
 *
 * Implements the approved Atelier Minimalist (70% Apple Studio Editorial × 30% Motorsport Precision) design:
 * 1. Editorial Top Header: Uppercase category kicker, prominent date presentation, profile avatar button,
 *    and seamless "Return to Today" navigation chip when browsing past dates.
 * 2. Activity Hero Glass Card: Featuring the 360° Circular Activity Ring with honest missing states,
 *    goal management trigger, and 3-column precision telemetry grid (Distance, Active Energy, Active Time).
 * 3. Health Highlights: Floating Glass paired telemetry cards for Sleep and Active Consistency.
 * 4. Hydration Module: Precision Floating Glass tracker with linear indicator and +250 ml quick-add.
 * 5. Training Launcher: Athletic floating glass launcher with elevated icon plate and play action.
 * 6. Weekly Activity Overview: Interactive 7-day pill bar chart with peak indicator and day navigation.
 */
@Composable
fun TodayScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onDate: (LocalDate) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onToday: () -> Unit,
    onNavigate: (String) -> Unit,
    onSaveGoal: (Long) -> Boolean,
    onAddHydration: () -> Unit,
    displayName: String? = null,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    healthStatus: (@Composable () -> Unit)? = null
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val dateFormat = remember(locale) { DateTimeFormatter.ofPattern("EEEE, MMM d", locale) }
    val m = state.measurements
    var editGoal by remember { mutableStateOf(false) }
    val bottomClearance = rememberBottomBarClearance()

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space16, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space20)
    ) {
        // 1. Editorial Header (Sprint Editorial Bold — Matching exact visual reference)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        text = state.selectedDate.format(dateFormat),
                        style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary
                    )
                    if (isDevelopment) {
                        Box(
                            modifier = Modifier
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.divider, SprintTheme.shapes.pill)
                                .padding(horizontal = space.space8, vertical = 2.dp)
                        ) {
                            Text(
                                stringResource(R.string.sprint_demo_badge),
                                style = SprintTheme.typography.badge,
                                color = colors.textActionAccent
                            )
                        }
                    }
                }

                Spacer(Modifier.height(space.space4))

                Text(
                    text = if (state.selectedDate == state.today) {
                        if (!displayName.isNullOrBlank()) "Hi, $displayName" else "Home"
                    } else "Home",
                    modifier = Modifier.semantics { heading() },
                    style = SprintTheme.typography.screenTitle,
                    color = colors.textPrimary
                )

                if (state.selectedDate != state.today) {
                    Spacer(Modifier.height(space.space4))
                    Box(
                        modifier = Modifier
                            .clip(SprintTheme.shapes.pill)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.divider, SprintTheme.shapes.pill)
                            .clickable(onClick = onToday)
                            .padding(horizontal = space.space12, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(space.space4)
                        ) {
                            SprintIcon(
                                icon = R.drawable.sprint_time,
                                tint = colors.brandAccent,
                                size = 12.dp
                            )
                            Text(
                                text = "Return to Today",
                                style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
                                color = colors.brandAccent
                            )
                        }
                    }
                }
            }

            // Compact 40dp Circular Floating Glass Profile Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.divider, CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Profile and settings",
                        onClick = { onNavigate("Profile") }
                    ),
                contentAlignment = Alignment.Center
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_profile,
                    tint = colors.textPrimary,
                    size = 20.dp
                )
            }
        }

        // 2. Activity Hero Card (Atelier Minimalist Floating Glass Surface)
        SprintGlassCard(hero = true) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                SprintSectionHeader(
                    stringResource(R.string.sprint_ui_activity_81c0d9),
                    onActionClick = { onNavigate("Steps") },
                    showChevron = true
                )

                // 360° Circular Activity Ring
                SprintDial(
                    state = m.stepState,
                    steps = m.steps,
                    goal = m.goal,
                    animateUpdates = state.selectedDate == state.today
                )

                val summary = when {
                    m.steps == null -> if (m.goal != null && !isDevelopment) "Default goal: ${number.format(m.goal)} steps" else "No step reading for this date"
                    m.goal == null || m.goal <= 0 -> "Daily goal unavailable"
                    m.steps >= m.goal -> "Daily goal achieved"
                    else -> "${number.format(m.goal - m.steps)} steps remaining"
                }

                val isGoalAchieved = m.steps != null && m.goal != null && m.steps >= m.goal

                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stackGoal = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.3f
                    val editGoalEnabled = isDevelopment || state.selectedDate == state.today
                    if (stackGoal) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(space.space4)
                        ) {
                            if (isGoalAchieved) {
                                Text(
                                    text = "★ $summary",
                                    style = SprintTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                                    color = colors.brandAccent,
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                Text(
                                    summary,
                                    style = SprintTheme.typography.body,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                            SprintTextAction(
                                stringResource(R.string.sprint_ui_edit_goal_2a9e72),
                                { editGoal = true },
                                enabled = editGoalEnabled
                            )
                        }
                    } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = space.space4),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (isGoalAchieved) {
                                Text(
                                    text = "★ $summary",
                                    style = SprintTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                                    color = colors.brandAccent,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            } else {
                                Text(
                                    summary,
                                    style = SprintTheme.typography.body,
                                    color = colors.textSecondary,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            SprintTextAction(
                                stringResource(R.string.sprint_ui_edit_goal_2a9e72),
                                { editGoal = true },
                                enabled = editGoalEnabled
                            )
                        }
                    }
                }

                healthStatus?.invoke()

                SprintDivider()

                // 3-Column Precision Telemetry Grid (Distance, Energy, Active Time)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stacked = maxWidth < 260.dp || LocalDensity.current.fontScale >= 1.4f
                    if (stacked) {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                            MovementMetric(
                                "Distance",
                                m.distance,
                                "km",
                                R.drawable.sprint_distance,
                                onClick = { onNavigate("Distance") }
                            )
                            MovementMetric(
                                "Energy",
                                m.energy,
                                "kcal",
                                R.drawable.sprint_energy,
                                accessibilityLabel = "Active energy",
                                onClick = { onNavigate("ActiveEnergy") }
                            )
                            MovementMetric(
                                "Active time",
                                m.activeTime,
                                "min",
                                R.drawable.sprint_time,
                                onClick = { onNavigate("ActiveTime") }
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(space.space8),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                MovementMetric(
                                    "Distance",
                                    m.distance,
                                    "km",
                                    R.drawable.sprint_distance,
                                    onClick = { onNavigate("Distance") }
                                )
                            }
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                MovementMetric(
                                    "Energy",
                                    m.energy,
                                    "kcal",
                                    R.drawable.sprint_energy,
                                    accessibilityLabel = "Active energy",
                                    onClick = { onNavigate("ActiveEnergy") }
                                )
                            }
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                MovementMetric(
                                    "Active time",
                                    m.activeTime,
                                    "min",
                                    R.drawable.sprint_time,
                                    onClick = { onNavigate("ActiveTime") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Health Highlights (Floating Glass Paired Cards + Hydration)
        val activeDays = remember(state.weekSteps) {
            state.weekSteps.values.takeIf { values -> values.any { it != null } }?.count { it != null && it > 0 }
        }
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            SprintSectionHeader(
                stringResource(R.string.sprint_ui_health_highlights_8bc94c),
                actionLabel = "See all",
                onActionClick = { onNavigate("Health") }
            )
            BoxWithConstraints {
                val stackHighlights = maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.4f
                if (stackHighlights) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                        SleepHighlight(m.sleep) { onNavigate("Sleep") }
                        ActivityConsistencyHighlight(activeDays) { onNavigate("ActiveDays") }
                    }
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(space.space12)
                    ) {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            SleepHighlight(m.sleep, Modifier.fillMaxHeight()) { onNavigate("Sleep") }
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            ActivityConsistencyHighlight(activeDays, Modifier.fillMaxHeight()) { onNavigate("ActiveDays") }
                        }
                    }
                }
            }
            SprintHydrationPanel(
                amount = m.hydrationMl,
                goal = m.hydrationGoalMl,
                unit = "mL",
                quickAddLabel = "+250 ml",
                onQuickAdd = onAddHydration,
                enabled = state.selectedDate == state.today
            )
        }

        // 4. Training Section
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            SprintSectionHeader(
                stringResource(R.string.sprint_ui_training_b6fe7f),
                actionLabel = "See all",
                onActionClick = { onNavigate("Training") }
            )
            SprintTrainingPanel(onClick = { onNavigate("Training") })
        }

        // 5. Weekly Overview (Floating Glass Card)
        WeeklyOverview(
            start = state.weekStart,
            selected = state.selectedDate,
            today = state.today,
            values = state.weekSteps,
            onSelectDate = onDate,
            onNavigateSteps = { onNavigate("Steps") }
        )
    }

    if (editGoal) {
        GoalSheet(
            m.goal,
            onDismiss = { editGoal = false },
            onSave = {
                if (onSaveGoal(it)) editGoal = false
            }
        )
    }
}

@Composable
private fun MovementMetric(
    label: String,
    state: SprintMetricDisplay,
    unit: String,
    icon: Int,
    accessibilityLabel: String = label,
    onClick: (() -> Unit)? = null
) {
    val colors = SprintTheme.colors
    val type = SprintTheme.typography
    val space = SprintTheme.spacing
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(SprintTheme.shapes.controlSmall)
                        .clickable(onClick = onClick)
                        .semantics { role = Role.Button }
                } else Modifier
            )
            .padding(vertical = space.space4, horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(space.space8)
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(SquircleShape())
                .background(colors.surfaceElevated)
                .border(1.dp, colors.divider, SquircleShape()),
            contentAlignment = Alignment.Center
        ) {
            SprintIcon(
                icon = icon,
                tint = colors.categoryActivity,
                size = 16.dp
            )
        }
        Text(
            text = label,
            style = type.supportingLabel,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics {
                if (accessibilityLabel != label) contentDescription = accessibilityLabel
            }
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(space.space4),
            verticalArrangement = Arrangement.spacedBy(space.space4)
        ) {
            Text(
                text = (state as? SprintMetricDisplay.Reading)?.value ?: stringResource(R.string.sprint_no_value),
                style = type.secondaryMetric,
                modifier = Modifier.alignByBaseline(),
                color = colors.textPrimary
            )
            if (state is SprintMetricDisplay.Reading) {
                Text(
                    text = unit,
                    style = type.supportingLabel,
                    color = colors.textSecondary,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }
    }
}

@Composable
private fun SleepHighlight(
    state: SprintMetricDisplay,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = SprintTheme.colors
    SprintHealthHighlight(
        label = "Sleep",
        state = state,
        accent = colors.categorySleep,
        icon = R.drawable.sprint_sleep,
        iconContainerColor = colors.categorySleepContainer,
        modifier = modifier,
        context = "Last night",
        onClick = onClick
    )
}

@Composable
private fun ActivityConsistencyHighlight(
    activeDays: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = SprintTheme.colors
    val state = if (activeDays != null) {
        SprintMetricDisplay.Reading("$activeDays")
    } else {
        SprintMetricDisplay.Unavailable.Missing
    }
    SprintHealthHighlight(
        label = "Active days",
        state = state,
        accent = colors.categoryRecovery,
        icon = SprintIcons.ActiveDays,
        iconContainerColor = colors.categoryActivityConsistencyContainer,
        modifier = modifier,
        unit = if (activeDays != null) "days" else null,
        context = "This week",
        onClick = onClick
    )
}

@Composable
private fun WeeklyOverview(
    start: LocalDate,
    selected: LocalDate,
    today: LocalDate,
    values: Map<LocalDate, Long?>,
    onSelectDate: (LocalDate) -> Unit = {},
    onNavigateSteps: () -> Unit = {}
) {
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val valid = values.values.filterNotNull()
    val total = com.sprint.health.feature.trends.TrendsCalculations.totalSteps(values)
    val max = valid.maxOrNull()?.coerceAtLeast(1) ?: 1
    val summary = if (valid.isEmpty()) "No weekly step records" else "${number.format(total)} recorded steps this week"

    Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)) {
        SprintSectionHeader(stringResource(R.string.sprint_ui_weekly_activity_4ade10))
        SprintGlassCard {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
                        Text(
                            if (selected != today && values.containsKey(selected)) {
                                val selectedCount = values[selected]
                                val formattedCount = if (selectedCount != null) "${number.format(selectedCount)} steps" else "No records"
                                "${selected.dayOfWeek.getDisplayName(TextStyle.FULL, locale)} · $formattedCount"
                            } else {
                                "${start.month.getDisplayName(TextStyle.SHORT, locale)} ${start.dayOfMonth}–${start.plusDays(6).dayOfMonth}"
                            },
                            style = SprintTheme.typography.componentTitle,
                            color = if (selected != today) SprintTheme.colors.brandAccent else SprintTheme.colors.textSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4),
                            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)
                        ) {
                            if (valid.isNotEmpty()) {
                                Text(
                                    number.format(total),
                                    style = SprintTheme.typography.largeMetric,
                                    color = SprintTheme.colors.textPrimary,
                                    modifier = Modifier.alignByBaseline()
                                )
                                Text(
                                    stringResource(R.string.sprint_ui_steps_657891),
                                    style = SprintTheme.typography.body,
                                    color = SprintTheme.colors.textSecondary,
                                    modifier = Modifier.alignByBaseline()
                                )
                            } else {
                                Text(
                                    "—",
                                    style = SprintTheme.typography.largeMetric,
                                    color = SprintTheme.colors.textSecondary,
                                    modifier = Modifier.alignByBaseline()
                                )
                                Text(
                                    stringResource(R.string.sprint_ui_no_records_04dfe4),
                                    style = SprintTheme.typography.body,
                                    color = SprintTheme.colors.textSecondary,
                                    modifier = Modifier.alignByBaseline()
                                )
                            }
                        }
                    }
                    if (valid.isNotEmpty()) {
                        Text(
                            "Peak: ${number.format(max)}",
                            style = SprintTheme.typography.caption,
                            color = SprintTheme.colors.textSecondary,
                            modifier = Modifier.padding(bottom = SprintTheme.spacing.space4)
                        )
                    }
                }

                // 7-Day Precision Activity Pill Bars
                Row(
                    Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = summary },
                    horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)
                ) {
                    (0L..6L).forEach { offset ->
                        val date = start.plusDays(offset)
                        val count = values[date]
                        val isSelected = date == selected
                        val isToday = date == today
                        val isFuture = date > today
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable(
                                    enabled = !isFuture,
                                    role = Role.Button,
                                    onClickLabel = "Select ${date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)}"
                                ) {
                                    if (isSelected && !isToday) onNavigateSteps()
                                    else onSelectDate(date)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(84.dp),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                when {
                                    count != null && count > 0L -> {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(0.55f)
                                                .fillMaxHeight((count.toFloat() / max).coerceIn(0.06f, 1f))
                                                .background(
                                                    if (isSelected) SprintTheme.colors.progressAccent
                                                    else if (isToday) SprintTheme.colors.brandAccent.copy(alpha = 0.5f)
                                                    else SprintTheme.colors.chartBarNeutral,
                                                    SprintTheme.shapes.pill
                                                )
                                        )
                                    }
                                    count == 0L -> {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(0.55f)
                                                .height(3.dp)
                                                .background(
                                                    if (isSelected) SprintTheme.colors.progressAccent else SprintTheme.colors.chartBarNeutral,
                                                    SprintTheme.shapes.pill
                                                )
                                        )
                                    }
                                    isFuture -> {
                                        // Future date: empty
                                    }
                                    else -> {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(0.55f)
                                                .height(2.dp)
                                                .background(
                                                    SprintTheme.colors.divider.copy(alpha = 0.5f),
                                                    SprintTheme.shapes.pill
                                                )
                                        )
                                    }
                                }
                            }
                            Text(
                                date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                                style = SprintTheme.typography.caption,
                                color = when {
                                    isSelected -> SprintTheme.colors.progressAccent
                                    isToday -> SprintTheme.colors.textPrimary
                                    isFuture -> SprintTheme.colors.disabledContent
                                    else -> SprintTheme.colors.textSecondary
                                },
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalSheet(goal: Long?, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by remember(goal) { mutableStateOf(goal?.toString() ?: "") }
    val parsed = text.toLongOrNull()
    val isValid = parsed != null && parsed > 0
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SprintTheme.colors.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = SprintTheme.spacing.space12)
                    .size(width = 36.dp, height = 4.dp)
                    .background(SprintTheme.colors.divider, SprintTheme.shapes.pill)
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SprintTheme.spacing.space24, vertical = SprintTheme.spacing.space16)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
                Text(
                    stringResource(R.string.sprint_ui_edit_daily_goal_f52099),
                    style = SprintTheme.typography.sectionHeading,
                    color = SprintTheme.colors.textPrimary
                )
                Text(
                    stringResource(R.string.sprint_ui_target_applies_to_today_and_upcoming_dat_27f681),
                    style = SprintTheme.typography.supportingLabel,
                    color = SprintTheme.colors.textSecondary
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.sprint_ui_daily_steps_a4d246)) },
                placeholder = { Text(stringResource(R.string.sprint_ui_e_g_10_000_a8e536)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = text.isNotEmpty() && !isValid,
                supportingText = {
                    if (text.isNotEmpty() && !isValid) {
                        Text(stringResource(R.string.sprint_ui_enter_a_positive_whole_number_1_100_000_82b26f), color = SprintTheme.colors.statusError)
                    } else {
                        Text(stringResource(R.string.sprint_ui_applies_to_today_and_future_step_trackin_afda49))
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SprintTheme.colors.textPrimary,
                    unfocusedTextColor = SprintTheme.colors.textPrimary,
                    focusedBorderColor = SprintTheme.colors.brandAccent,
                    unfocusedBorderColor = SprintTheme.colors.divider,
                    cursorColor = SprintTheme.colors.brandAccent,
                    focusedLabelColor = SprintTheme.colors.brandAccent,
                    unfocusedLabelColor = SprintTheme.colors.textSecondary
                )
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_cancel_77dfd2), onDismiss, Modifier.weight(1f))
                SprintPrimaryButton(stringResource(R.string.sprint_ui_save_efc007), { parsed?.let(onSave) }, Modifier.weight(1f), enabled = isValid)
            }
        }
    }
}
