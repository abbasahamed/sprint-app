package com.sprint.health.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp

/**
 * Sprint Athletic Motion Tokens.
 * Authoritative source: DESIGN.md & .agents/skills/sprint-design/references/motion.md
 */
@Immutable
data class SprintMotion(
    val animationsEnabled: Boolean = true,
    // Durations in milliseconds
    val durationPress: Int = 120,
    val durationFast: Int = 180,
    val durationMedium: Int = 280,
    val durationStandard: Int = 320,
    val durationLong: Int = 350,
    val durationDialReveal: Int = 600,

    // Easing curves
    val easingStandard: Easing = FastOutSlowInEasing,
    val easingAccelerate: Easing = FastOutLinearInEasing,
    val easingDecelerate: Easing = LinearOutSlowInEasing,

    // Spring physics specifications (tuned with HyperFrames damping ratio principles)
    val springIndicator: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 400f
    ),
    val springIndicatorDp: FiniteAnimationSpec<Dp> = spring(
        dampingRatio = 0.82f,
        stiffness = 400f
    ),
    val springResponsive: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMedium
    ),
    val springGentle: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMediumLow
    )
)

val LocalSprintMotion = staticCompositionLocalOf { SprintMotion() }

/** One reduced-motion policy for native controls, Canvas progress and navigation. */
fun sprintMotion(reduced: Boolean): SprintMotion = if (!reduced) SprintMotion() else SprintMotion(
    animationsEnabled=false, durationPress=0, durationFast=0, durationMedium=0,
    durationStandard=0, durationLong=0, durationDialReveal=0,
    springIndicator=snap(), springIndicatorDp=snap(), springResponsive=snap(), springGentle=snap()
)
