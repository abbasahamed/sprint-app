package com.sprint.health.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import java.time.Instant
import java.time.ZoneId
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintTheme
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@Composable
fun SprintCalendarDay(
    date: LocalDate,
    today: LocalDate,
    selected: Boolean,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val label = remember(date,formatter) { date.format(formatter) }
    val todayLabel = stringResource(R.string.sprint_today)
    val colors = SprintTheme.colors
    val haptic = com.sprint.health.ui.theme.rememberSprintHaptic()
    val enabled = date <= today
    val foreground = when {
        selected -> colors.onAction
        enabled -> colors.textPrimary
        else -> colors.disabledContent
    }
    Column(
        modifier.sizeIn(minWidth = SprintTheme.spacing.minimumTouchTarget, minHeight = SprintTheme.spacing.minimumTouchTarget)
            .clip(SprintTheme.shapes.controlSmall)
            .background(when {
                selected -> colors.actionFill
                date == today -> colors.surfaceElevated
                else -> colors.background
            })
            .selectable(selected, enabled = enabled, role = Role.RadioButton) { if(!selected) haptic(com.sprint.health.ui.theme.SprintHaptic.Selection); onSelect(date) }
            .semantics {
                contentDescription = label
                if (date == today) stateDescription = todayLabel
            }
            .padding(vertical = SprintTheme.spacing.space8),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val decorative = Modifier.clearAndSetSemantics {}
        Text(date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), decorative,
            style = SprintTheme.typography.caption, color = foreground)
        Text(NumberFormat.getIntegerInstance(locale).format(date.dayOfMonth), decorative,
            style = SprintTheme.typography.button, color = foreground)
        if (date == today) {
            Box(Modifier.size(SprintTheme.spacing.space4).background(
                if (selected) foreground else colors.textActionAccent, SprintTheme.shapes.pill
            ))
        } else Spacer(Modifier.height(SprintTheme.spacing.space4))
    }
}

@Composable
fun SprintWeekSelector(
    weekStart: LocalDate,
    today: LocalDate,
    selectedDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onReturnToToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val end = weekStart.plusDays(6)
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    val spacing = SprintTheme.spacing
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = when {
            LocalDensity.current.fontScale >= 2f -> 3
            LocalDensity.current.fontScale >= 1.3f -> 4
            maxWidth >= spacing.minimumTouchTarget * 7 -> 7
            else -> 4
        }
        Column(verticalArrangement = Arrangement.spacedBy(spacing.space4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SprintIconButton(R.drawable.sprint_chevron_start, stringResource(R.string.sprint_previous_week), onPreviousWeek)
                val accessibleRange = stringResource(R.string.sprint_week_range, weekStart.format(dateFormat), end.format(dateFormat))
                val displayRange = if (LocalDensity.current.fontScale >= 1.3f) {
                    val first = weekStart.month.getDisplayName(TextStyle.SHORT, locale) + " " + weekStart.dayOfMonth
                    val last = if (weekStart.month == end.month) end.dayOfMonth.toString()
                        else end.month.getDisplayName(TextStyle.SHORT, locale) + " " + end.dayOfMonth
                    "$first–$last"
                } else if (weekStart.year == end.year) {
                    val startMonth = weekStart.month.getDisplayName(TextStyle.SHORT, locale)
                    if (weekStart.month == end.month) {
                        "$startMonth ${weekStart.dayOfMonth}–${end.dayOfMonth}, ${weekStart.year}"
                    } else {
                        val endMonth = end.month.getDisplayName(TextStyle.SHORT, locale)
                        "$startMonth ${weekStart.dayOfMonth} – $endMonth ${end.dayOfMonth}, ${weekStart.year}"
                    }
                } else {
                    accessibleRange
                }
                Text(
                    displayRange,
                    Modifier.weight(1f).semantics { contentDescription = accessibleRange },
                    textAlign = TextAlign.Center,
                    style = SprintTheme.typography.supportingLabel, color = SprintTheme.colors.textSecondary
                )
                SprintIconButton(R.drawable.sprint_chevron_end, stringResource(R.string.sprint_next_week), onNextWeek, enabled = end < today)
            }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(spacing.space4)) {
                List(7) { weekStart.plusDays(it.toLong()) }.chunked(columns).forEach { dates ->
                    Row {
                        dates.forEach { date ->
                            SprintCalendarDay(date, today, date == selectedDate, onSelect, Modifier.weight(1f))
                        }
                        repeat(columns - dates.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (selectedDate != today || today !in weekStart..end) {
                SprintTextAction(stringResource(R.string.sprint_today), onReturnToToday, Modifier.align(Alignment.End))
            }
        }
    }
}

@Composable
fun SprintSegmentedControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (labels.isEmpty()) return
    val colors = SprintTheme.colors
    val isDark = colors.isDark
    val spacing = SprintTheme.spacing
    val motion = SprintTheme.motion
    val haptic = com.sprint.health.ui.theme.rememberSprintHaptic()
    BoxWithConstraints(
        modifier.fillMaxWidth().clip(SprintTheme.shapes.button)
            .background(colors.surface)
            .then(if (!isDark) Modifier.border(1.dp, colors.cardBorder, SprintTheme.shapes.button) else Modifier)
            .padding(spacing.space4).selectableGroup()
    ) {
        val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = LocalDensity.current
        val labelStyle = SprintTheme.typography.button
        val slotWidth = (maxWidth - spacing.space4 * (labels.size - 1)) / labels.size
        val labelsFit = labels.all { label ->
            val width = textMeasurer.measure(label, labelStyle).size.width
            with(density) { width.toDp() } + spacing.space16 <= slotWidth
        }
        val columns = if (density.fontScale >= 1.3f ||
            maxWidth < 76.dp * labels.size || !labelsFit) 1 else labels.size
        Column(verticalArrangement = Arrangement.spacedBy(spacing.space4)) {
            labels.indices.chunked(columns).forEach { indices ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.space4)) {
                    indices.forEach { index ->
                        val selected = index == selectedIndex
                        val fill by animateColorAsState(
                            if (selected) colors.selectedSurface else colors.surface,
                            tween(motion.durationFast, easing = motion.easingStandard), label = "Segment selection"
                        )
                        val textCol = if (selected) {
                            if (isDark) colors.textPrimary else colors.textActionAccent
                        } else {
                            colors.textSecondary
                        }
                        Box(
                            Modifier.weight(1f).heightIn(min = spacing.minimumTouchTarget)
                                .clip(SprintTheme.shapes.controlSmall).background(fill)
                                .then(
                                    if (selected && !isDark && colors.trainingBorder != null) {
                                        Modifier.border(1.dp, colors.trainingBorder!!, SprintTheme.shapes.controlSmall)
                                    } else Modifier
                                )
                                .selectable(selected, role = Role.RadioButton) {
                                    if (index != selectedIndex) {
                                        haptic(com.sprint.health.ui.theme.SprintHaptic.Selection)
                                        onSelect(index)
                                    }
                                }
                                .padding(spacing.space8),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                labels[index],
                                style = SprintTheme.typography.button,
                                color = textCol,
                                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else null,
                                textAlign = TextAlign.Center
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
fun CompactDateSelector(
    selectedDate: LocalDate,
    today: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onReturnToToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    var showDatePicker by remember { mutableStateOf(false) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = SprintTheme.spacing.minimumTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_previous_day_e2b6b0),
                onClick = { onSelectDate(selectedDate.minusDays(1)) }
            )
            TextButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.heightIn(min = SprintTheme.spacing.minimumTouchTarget),
                shape = SprintTheme.shapes.controlSmall,
                contentPadding = PaddingValues(horizontal = SprintTheme.spacing.space12, vertical = SprintTheme.spacing.space8)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)
                ) {
                    Text(
                        selectedDate.format(dateFormat),
                        style = SprintTheme.typography.button,
                        color = SprintTheme.colors.textPrimary
                    )
                    if (selectedDate == today) {
                        Box(
                            Modifier.size(SprintTheme.spacing.space4)
                                .background(SprintTheme.colors.brandAccent, SprintTheme.shapes.pill)
                        )
                    }
                }
            }
            SprintIconButton(
                icon = R.drawable.sprint_chevron_end,
                label = stringResource(R.string.sprint_ui_next_day_38f859),
                onClick = { onSelectDate(selectedDate.plusDays(1)) },
                enabled = selectedDate < today
            )
        }
        if (selectedDate != today) {
            SprintTextAction(stringResource(R.string.sprint_ui_today_24345a), onReturnToToday, Modifier.align(Alignment.End))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val date = Instant.ofEpochMilli(utcTimeMillis)
                        .atZone(ZoneId.of("UTC")).toLocalDate()
                    return date <= today
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                SprintPrimaryButton(stringResource(R.string.sprint_ui_select_859822), {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis)
                            .atZone(ZoneId.of("UTC")).toLocalDate()
                        if (picked <= today) onSelectDate(picked)
                    }
                    showDatePicker = false
                })
            },
            dismissButton = {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_cancel_77dfd2), { showDatePicker = false })
            }
        ) {
            DatePicker(datePickerState)
        }
    }
}

enum class SprintDestination(
    @StringRes internal val label: Int,
    @DrawableRes internal val icon: Int,
    @DrawableRes internal val iconFilled: Int = icon
) {
    Home(R.string.sprint_home, R.drawable.sprint_home, R.drawable.sprint_home_filled),
    Health(R.string.sprint_health, R.drawable.sprint_health, R.drawable.sprint_health_filled),
    Training(R.string.sprint_training, R.drawable.sprint_training, R.drawable.sprint_training_filled),
    Trends(R.string.sprint_trends, R.drawable.sprint_trends, R.drawable.sprint_trends_filled);

    companion object {
        @Deprecated("Use Home", ReplaceWith("Home"))
        val Today: SprintDestination get() = Home
    }
}

@Composable
fun SprintFluidNavigationBar(
    selected: SprintDestination,
    onSelect: (SprintDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val isDark = colors.isDark
    val motion = SprintTheme.motion
    val haptic = com.sprint.health.ui.theme.rememberSprintHaptic()
    val barBackground = if (isDark) Color(0xF618181A) else Color(0xFAF8F7F4)
    val barBorder = if (isDark) Color(0x33FFFFFF) else colors.cardBorder
    val indicatorBackground = if (isDark) Color(0x33FFFFFF) else colors.selectedSurface
    val indicatorBorder = if (isDark) Color(0x24FFFFFF) else Color(0x80F4D8CA)
    val destinations = SprintDestination.entries
    val selectedIndex = destinations.indexOf(selected).coerceAtLeast(0)

    val density = LocalDensity.current
    val fontScale = density.fontScale
    val barHeight = if (fontScale >= 1.3f) 72.dp else 66.dp

    val coroutineScope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    val animatableOffset = remember { Animatable(0f) }
    var isInitialized by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(
        modifier = modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(34.dp),
                spotColor = if (isDark) Color.Black.copy(alpha = 0.6f) else Color(0x20352019),
                ambientColor = if (isDark) Color.Black.copy(alpha = 0.35f) else Color(0x0C352019)
            )
            .clip(RoundedCornerShape(34.dp))
            .background(barBackground)
            .border(1.dp, barBorder, RoundedCornerShape(34.dp))
            .height(barHeight)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val horizontalPadding = 6.dp
            val verticalPadding = 6.dp
            val availableWidth = maxWidth - (horizontalPadding * 2)
            val tabWidth = if (destinations.isNotEmpty()) availableWidth / destinations.size else 0.dp
            val tabWidthPx = with(density) { tabWidth.toPx() }
            val horizontalPaddingPx = with(density) { horizontalPadding.toPx() }
            val minOffsetPx = horizontalPaddingPx
            val maxOffsetPx = horizontalPaddingPx + (tabWidthPx * (destinations.size - 1))

            // Keep animatable synchronized with destination selection when not dragging
            LaunchedEffect(selectedIndex, tabWidthPx, minOffsetPx, isRtl, motion.animationsEnabled) {
                if (tabWidthPx > 0f) {
                    val targetPx = minOffsetPx + (tabWidthPx * selectedIndex)
                    if (!isInitialized || !motion.animationsEnabled) {
                        animatableOffset.snapTo(targetPx)
                        isInitialized = true
                    } else if (!isDragging) {
                        settleJob?.cancel()
                        settleJob = coroutineScope.launch {
                            animatableOffset.animateTo(
                                targetValue = targetPx,
                                animationSpec = motion.springIndicator
                            )
                        }
                    }
                }
            }

            // Draggable gesture detector attached to navigation surface
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(tabWidthPx, destinations.size, isRtl, motion.animationsEnabled) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                settleJob?.cancel()
                                isDragging = true
                            },
                            onDragEnd = {
                                isDragging = false
                                val rawIndex = ((animatableOffset.value - minOffsetPx + (tabWidthPx / 2f)) / tabWidthPx)
                                    .toInt().coerceIn(0, destinations.lastIndex)
                                val snapTargetPx = minOffsetPx + (tabWidthPx * rawIndex)
                                val targetDestination = destinations[rawIndex]
                                settleJob?.cancel()
                                settleJob = coroutineScope.launch {
                                    if (motion.animationsEnabled) {
                                        animatableOffset.animateTo(
                                            targetValue = snapTargetPx,
                                            animationSpec = motion.springIndicator
                                        )
                                    } else {
                                        animatableOffset.snapTo(snapTargetPx)
                                    }
                                }
                                onSelect(targetDestination)
                            },
                            onDragCancel = {
                                isDragging = false
                                val currentAnchorPx = minOffsetPx + (tabWidthPx * selectedIndex)
                                settleJob?.cancel()
                                settleJob = coroutineScope.launch {
                                    if (motion.animationsEnabled) {
                                        animatableOffset.animateTo(
                                            targetValue = currentAnchorPx,
                                            animationSpec = motion.springIndicator
                                        )
                                    } else {
                                        animatableOffset.snapTo(currentAnchorPx)
                                    }
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                settleJob?.cancel()
                                coroutineScope.launch {
                                    val delta = if (isRtl) -dragAmount else dragAmount
                                    animatableOffset.snapTo(
                                        (animatableOffset.value + delta).coerceIn(minOffsetPx, maxOffsetPx)
                                    )
                                }
                            }
                        )
                    }
            ) {
                // Movable selection capsule lens
                val currentOffsetDp = with(density) { animatableOffset.value.toDp() }
                Box(
                    Modifier
                        .offset(x = currentOffsetDp)
                        .testTag("sprint_nav_indicator")
                        .width(tabWidth)
                        .fillMaxHeight()
                        .padding(vertical = verticalPadding)
                        .clip(RoundedCornerShape(26.dp))
                        .background(indicatorBackground)
                        .border(1.dp, indicatorBorder, RoundedCornerShape(26.dp))
                )

                // Tab items (tap selection preserved!)
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
                        .selectableGroup()
                ) {
                    destinations.forEach { destination ->
                        val active = destination == selected
                        val foreground = if (active) {
                            if (isDark) colors.brandAccent else colors.textActionAccent
                        } else {
                            colors.textSecondary
                        }
                        val labelText = stringResource(destination.label)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(26.dp))
                                .selectable(
                                    selected = active,
                                    role = Role.Tab,
                                    onClick = {
                                        if (destination != selected) {
                                            haptic(com.sprint.health.ui.theme.SprintHaptic.Selection)
                                            onSelect(destination)
                                        }
                                    }
                                )
                                .semantics {
                                    contentDescription = labelText
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            SprintIcon(
                                icon = if (active) destination.iconFilled else destination.icon,
                                tint = foreground,
                                modifier = Modifier
                                    .size(22.dp)
                                    .semantics {
                                        if (destination == SprintDestination.Home) {
                                            contentDescription = "Today"
                                        }
                                    }
                            )
                            if (fontScale < 1.8f) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = labelText,
                                    style = SprintTheme.typography.navigationLabel,
                                    color = foreground,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SprintBottomNavigation(
    selected: SprintDestination,
    onSelect: (SprintDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    SprintFluidNavigationBar(selected = selected, onSelect = onSelect, modifier = modifier)
}

/** Pure geometry shared by drag completion and regression tests. */
internal fun navigationDragIndex(offset:Float,anchor:Float,width:Float,count:Int):Int {
    if(!offset.isFinite() || !width.isFinite() || width<=0f || count<=0) return 0
    return kotlin.math.floor(((offset-anchor)/width)+.5f).toInt().coerceIn(0,count-1)
}
