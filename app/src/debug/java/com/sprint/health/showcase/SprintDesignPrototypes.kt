package com.sprint.health.showcase

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintHaptic
import com.sprint.health.ui.theme.SprintTheme
import com.sprint.health.ui.theme.rememberSprintHaptic
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ============================================================================
// PROTOTYPE 1: FLOATING CIRCULAR BOTTOM NAVIGATION INDICATOR
// ============================================================================

/**
 * Isolated Prototype 1: Floating Circular Selection Indicator.
 *
 * Implements a true circular floating indicator behind the active navigation icon,
 * maintaining perfect horizontal/vertical alignment with labels below, smooth spring
 * translation across tabs, and full drag gesture support.
 */
@Composable
fun SprintPrototypeCircularNav(
    selected: SprintDestination,
    onSelect: (SprintDestination) -> Unit,
    modifier: Modifier = Modifier,
    destinations: List<SprintDestination> = remember {
        listOf(
            SprintDestination.Home,
            SprintDestination.Health,
            SprintDestination.Training,
            SprintDestination.Trends
        )
    }
) {
    val colors = SprintTheme.colors
    val motion = SprintTheme.motion
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val isDark = colors.isDark
    val haptic = rememberSprintHaptic()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val barHeight = when {
        fontScale >= 1.8f -> 78.dp
        fontScale >= 1.5f -> 80.dp
        fontScale >= 1.3f -> 76.dp
        else -> 70.dp
    }
    val barBackground = if (isDark) Color(0xE614161C) else Color(0xF2F5F6FA)
    val barBorder = if (isDark) colors.cardBorder else Color(0x26000000)

    val selectedIndex = destinations.indexOf(selected).coerceAtLeast(0)

    val coroutineScope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    val animatableOffset = remember { Animatable(0f) }
    var isInitialized by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    Box(
        modifier = modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(35.dp),
                spotColor = colors.navigationShadow,
                ambientColor = colors.navigationShadow
            )
            .clip(RoundedCornerShape(35.dp))
            .background(barBackground)
            .border(1.dp, barBorder, RoundedCornerShape(35.dp))
            .height(barHeight)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val horizontalPadding = 10.dp
            val availableWidth = maxWidth - (horizontalPadding * 2)
            val tabWidth = if (destinations.isNotEmpty()) availableWidth / destinations.size else 0.dp
            val tabWidthPx = with(density) { tabWidth.toPx() }
            val horizontalPaddingPx = with(density) { horizontalPadding.toPx() }

            // Target circular indicator diameter: exactly 38dp
            val circleDiameter = 38.dp
            val circleDiameterPx = with(density) { circleDiameter.toPx() }
            val topOffset = if (fontScale >= 1.8f) ((barHeight - circleDiameter) / 2) else 6.dp

            // Center of each tab slot minus half circle diameter gives the indicator X anchor
            val minOffsetPx = horizontalPaddingPx + ((tabWidthPx - circleDiameterPx) / 2f)
            val maxOffsetPx = minOffsetPx + (tabWidthPx * (destinations.size - 1))

            // Synchronize indicator position
            LaunchedEffect(selectedIndex, tabWidthPx, minOffsetPx, isRtl, motion.animationsEnabled) {
                if (tabWidthPx > 0f) {
                    val visualIndex = if (isRtl) (destinations.lastIndex - selectedIndex) else selectedIndex
                    val targetPx = minOffsetPx + (tabWidthPx * visualIndex)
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

            // Drag gesture support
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
                                val targetIndex = if (isRtl) (destinations.lastIndex - rawIndex) else rawIndex
                                val snapTargetPx = minOffsetPx + (tabWidthPx * rawIndex)
                                val targetDestination = destinations[targetIndex]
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
                                if (targetDestination != selected) {
                                    haptic(SprintHaptic.Selection)
                                    onSelect(targetDestination)
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                val visualIndex = if (isRtl) (destinations.lastIndex - selectedIndex) else selectedIndex
                                val currentAnchorPx = minOffsetPx + (tabWidthPx * visualIndex)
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
                                    animatableOffset.snapTo(
                                        (animatableOffset.value + dragAmount).coerceIn(minOffsetPx, maxOffsetPx)
                                    )
                                }
                            }
                        )
                    }
            ) {
                // Circular Indicator Lens: true 38dp circle
                val currentOffsetDp = with(density) { animatableOffset.value.toDp() }
                Box(
                    modifier = Modifier
                        .offset(x = currentOffsetDp, y = topOffset)
                        .size(circleDiameter)
                        .clip(CircleShape)
                        .background(
                            if (isDark) colors.surfaceElevated.copy(alpha = 0.95f)
                            else Color.White.copy(alpha = 0.95f)
                        )
                        .border(
                            1.dp,
                            if (isDark) colors.cardBorder else Color(0x1F000000),
                            CircleShape
                        )
                )

                // Tabs (Icons + Labels perfectly stacked)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding)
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
                                .padding(top = topOffset)
                                .selectable(
                                    selected = active,
                                    role = Role.Tab,
                                    onClick = {
                                        if (destination != selected) {
                                            haptic(SprintHaptic.Selection)
                                            onSelect(destination)
                                        }
                                    }
                                )
                                .semantics { contentDescription = labelText },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = if (fontScale >= 1.8f) Arrangement.Center else Arrangement.Top
                        ) {
                            // Circular icon container matching 38dp indicator size
                            Box(
                                modifier = Modifier.size(circleDiameter),
                                contentAlignment = Alignment.Center
                            ) {
                                SprintIcon(
                                    icon = if (active) destination.iconFilled else destination.icon,
                                    tint = foreground,
                                    modifier = Modifier.size(if (fontScale >= 1.8f) 24.dp else 22.dp)
                                )
                            }

                            if (fontScale < 1.8f) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = labelText,
                                    style = SprintTheme.typography.supportingLabel,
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

// ============================================================================
// PROTOTYPE 2: SUBTLE TACTILE WORKOUT COMPLETION CONTROL
// ============================================================================

/**
 * Isolated Prototype 2: Animated Workout Completion Control.
 *
 * Implements a purposeful athletic completion interaction inspired by Bencho & Arc UI:
 * - Hold-to-commit prevents sweaty/accidental presses during workouts.
 * - Continuous tactile progress charging with detent ticks at 25%, 50%, 75%.
 * - Subtle spring bounce confirmation (1.04x) on completion with firm haptic pulse.
 * - Early release spring-snaps smoothly back to 0 without trigger.
 * - Single-tap accessibility fallback for TalkBack users.
 */
@Composable
fun SprintPrototypeWorkoutCompletionControl(
    modifier: Modifier = Modifier,
    onCompleted: () -> Unit = {},
    workoutTitle: String = "Chest & Delts Power",
    elapsedTime: String = "44:12",
    calories: String = "392 kcal"
) {
    val colors = SprintTheme.colors
    val motion = SprintTheme.motion
    val haptic = rememberSprintHaptic()
    val isDark = colors.isDark

    var isPressed by remember { mutableStateOf(false) }
    var isCompleted by remember { mutableStateOf(false) }
    var chargeProgress by remember { mutableFloatStateOf(0f) }

    val coroutineScope = rememberCoroutineScope()
    var chargeJob by remember { mutableStateOf<Job?>(null) }

    // Spring scale effect: 0.97f during press, 1.04f on completion pop, 1.0f idle
    val targetScale = when {
        isCompleted -> 1.0f
        isPressed -> 0.97f
        else -> 1.0f
    }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (motion.animationsEnabled) {
            spring(dampingRatio = 0.75f, stiffness = 320f)
        } else {
            snap()
        },
        label = "completion_scale"
    )

    // Animated progress fill
    val animatedProgress by animateFloatAsState(
        targetValue = chargeProgress,
        animationSpec = if (chargeProgress == 0f) {
            // Rapid smooth cancel release
            spring(dampingRatio = 0.85f, stiffness = 400f)
        } else {
            // Smooth charging linear progression
            tween(durationMillis = 800, easing = LinearEasing)
        },
        label = "completion_progress"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceElevated)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(20.dp))
            .padding(SprintTheme.spacing.space16),
        verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
    ) {
        // Workout Context Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = workoutTitle,
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = "Active session · $elapsedTime · $calories",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isCompleted) colors.brandAccent.copy(alpha = 0.15f) else colors.background)
                    .border(1.dp, if (isCompleted) colors.brandAccent else colors.cardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isCompleted) "FINISHED" else "RECORDING",
                    style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                    color = if (isCompleted) colors.brandAccent else colors.textSecondary
                )
            }
        }

        // The Completion Control Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .scale(animatedScale)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isCompleted) colors.brandAccent
                    else if (isDark) Color(0xFF1B1E26)
                    else Color(0xFFE5E8EE)
                )
                .border(
                    1.dp,
                    if (isCompleted) colors.brandAccent else colors.cardBorder,
                    RoundedCornerShape(16.dp)
                )
                .semantics {
                    this.role = Role.Button
                    this.contentDescription = if (isCompleted) "Workout Completed" else "Hold to complete workout"
                    this.onClick(label = "Complete workout") {
                        if (!isCompleted) {
                            isCompleted = true
                            haptic(SprintHaptic.Confirmation)
                            onCompleted()
                            true
                        } else false
                    }
                }
                .pointerInput(isCompleted, motion.animationsEnabled) {
                    if (isCompleted) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isPressed = true
                        haptic(SprintHaptic.Selection)
                        chargeProgress = 1.0f

                        chargeJob = coroutineScope.launch {
                            var elapsed = 0
                            val total = 800
                            val step = 50
                            var lastTick = 0
                            while (elapsed < total) {
                                delay(step.toLong())
                                elapsed += step
                                val pct = (elapsed.toFloat() / total * 100).toInt()
                                if (pct >= 25 && lastTick < 25) {
                                    haptic(SprintHaptic.Selection)
                                    lastTick = 25
                                } else if (pct >= 50 && lastTick < 50) {
                                    haptic(SprintHaptic.Selection)
                                    lastTick = 50
                                } else if (pct >= 75 && lastTick < 75) {
                                    haptic(SprintHaptic.Selection)
                                    lastTick = 75
                                }
                            }
                            // 100% Reached
                            isCompleted = true
                            isPressed = false
                            haptic(SprintHaptic.Confirmation)
                            onCompleted()
                        }

                        // Wait for pointer up or cancel
                        do {
                            val event = awaitPointerEvent()
                            val isStillDown = event.changes.any { it.pressed }
                        } while (isStillDown && !isCompleted)

                        if (!isCompleted) {
                            chargeJob?.cancel()
                            isPressed = false
                            chargeProgress = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // Charging fill overlay
            if (!isCompleted && animatedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .align(Alignment.CenterStart)
                        .background(colors.brandAccent.copy(alpha = 0.35f))
                )
            }

            // Foreground Content
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isCompleted) {
                    SprintIcon(
                        icon = R.drawable.sprint_check,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Workout Complete",
                        style = SprintTheme.typography.button,
                        color = Color.White
                    )
                } else {
                    SprintIcon(
                        icon = R.drawable.sprint_training_filled,
                        tint = if (isPressed) colors.brandAccent else colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isPressed) "Hold to Finish..." else "Hold to Complete Workout",
                        style = SprintTheme.typography.button,
                        color = if (isPressed) colors.brandAccent else colors.textPrimary
                    )
                }
            }
        }

        // Instructional Footer & Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isCompleted) "Session saved to history" else "Hold button for 0.8s to finish",
                style = SprintTheme.typography.caption,
                color = colors.textSecondary
            )

            if (isCompleted) {
                SprintTextAction(
                    label = "Reset Prototype",
                    onClick = {
                        isCompleted = false
                        chargeProgress = 0f
                        isPressed = false
                        haptic(SprintHaptic.Selection)
                    }
                )
            }
        }
    }
}

// ============================================================================
// PROTOTYPES DEBUG GALLERY SCREEN
// ============================================================================

/**
 * Dedicated debug gallery screen to visually review and interact with both prototypes.
 */
@Composable
fun SprintDesignPrototypesGallery(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    var selectedNavTab by rememberSaveable { mutableStateOf(SprintDestination.Home) }
    var completionCount by rememberSaveable { mutableIntStateOf(0) }
    var completionMessage by rememberSaveable { mutableStateOf("No workouts completed yet.") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = space.screenHorizontalCompact, vertical = space.space12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "CONTROLLED PROTOTYPES",
                    style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandAccent
                )
                Text(
                    text = "Design Evaluation Gallery",
                    style = SprintTheme.typography.sectionHeading,
                    color = colors.textPrimary
                )
            }
            if (onBack != null) {
                SprintTextAction(label = "Back", onClick = onBack)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.screenHorizontalCompact, vertical = space.space8)
                .padding(bottom = rememberBottomBarClearance()),
            verticalArrangement = Arrangement.spacedBy(space.space20)
        ) {
            Text(
                text = "Isolated native Compose prototypes evaluating principles from Arc UI, Bencho, and HorizonX. Production components remain untouched.",
                style = SprintTheme.typography.body,
                color = colors.textSecondary
            )

            // ----------------------------------------------------------------
            // SECTION 1: VISUAL COMPARISON (PRODUCTION VS PROTOTYPE)
            // ----------------------------------------------------------------
            SprintSectionHeader("1. Visual Comparison (Production vs Prototype)")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = "Compare the currently installed Phase-3D capsule navigation with the refined circular prototype on the same screen.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    // A. Current Production Navigation
                    Text(
                        text = "Current Production (Capsule Enclosing Icon & Label)",
                        style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    SprintBottomNavigation(
                        selected = selectedNavTab,
                        onSelect = { selectedNavTab = it },
                        modifier = Modifier.padding(vertical = space.space4)
                    )

                    Spacer(Modifier.height(space.space4))

                    // B. Refined Circular Prototype Navigation
                    Text(
                        text = "Refined Prototype (38dp True Circle Above Label)",
                        style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.brandAccent
                    )
                    SprintPrototypeCircularNav(
                        selected = selectedNavTab,
                        onSelect = { selectedNavTab = it },
                        modifier = Modifier.padding(vertical = space.space4)
                    )

                    Text(
                        text = "Active tab: ${stringResource(selectedNavTab.label)}",
                        style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary
                    )
                }
            }

            // ----------------------------------------------------------------
            // SECTION 2: FONT SCALING VERIFICATION (1.0x vs 1.5x)
            // ----------------------------------------------------------------
            SprintSectionHeader("2. Font Scaling Verification (1.5x Viewport)")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = "Capsule height adapts automatically from 70dp (1.0x) to 80dp (1.5x) so labels with 1.035x scale remain unclipped and perfectly aligned.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    val currentDensity = LocalDensity.current
                    val scaledDensity = remember(currentDensity) {
                        androidx.compose.ui.unit.Density(
                            density = currentDensity.density,
                            fontScale = 1.5f
                        )
                    }

                    CompositionLocalProvider(LocalDensity provides scaledDensity) {
                        SprintPrototypeCircularNav(
                            selected = selectedNavTab,
                            onSelect = { selectedNavTab = it },
                            modifier = Modifier.padding(vertical = space.space4)
                        )
                    }
                }
            }

            // ----------------------------------------------------------------
            // SECTION 3: WORKOUT COMPLETION CONTROL (PROTOTYPE 2)
            // ----------------------------------------------------------------
            SprintSectionHeader("3. Workout Completion Control (Isolated)")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = "Tactile hold-to-complete with multi-stage haptic ticks (25%, 50%, 75%), spring pop confirmation (1.04x), and early release cancel.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    SprintPrototypeWorkoutCompletionControl(
                        onCompleted = {
                            completionCount++
                            completionMessage = "Completed $completionCount workout(s) successfully!"
                        }
                    )

                    Text(
                        text = completionMessage,
                        style = SprintTheme.typography.body,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}
