package com.sprint.health.ui.motion

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.sprint.health.ui.theme.rememberSprintMotionEnabled

/**
 * Sprint Athletic Motion Curves & Physics Specifications.
 *
 * Implements Apple Studio Editorial minimalism & calm premium motion:
 * - Subtle, tactile, responsive interaction (no exaggerated wobble or dramatic bounce).
 * - Custom punchy ease-out curves (cubic-bezier(0.23, 1, 0.32, 1)).
 * - Damped physical springs for restrained press feedback (~0.985x) with smooth release.
 * - Immediate degradation when system reduced motion or animators are disabled.
 */
object SprintMotionCurves {
    /**
     * Emil Kowalski custom ease-out: starts fast, feels responsive (cubic-bezier(0.23, 1, 0.32, 1)).
     */
    val EaseOut = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)

    /**
     * Emil Kowalski custom ease-in-out: natural acceleration/deceleration (cubic-bezier(0.77, 0, 0.175, 1)).
     */
    val EaseInOut = CubicBezierEasing(0.77f, 0.0f, 0.175f, 1.0f)

    /**
     * Restrained press spring: 0.85f damping ratio and 450f stiffness.
     * Yields a calm, tactile depression without bouncy oscillation.
     */
    val SpringPress: SpringSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 450f
    )

    /**
     * Snappy spring for micro-toggles and tactile controls.
     */
    val SpringSnappy: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /**
     * Fluid spring for rolling counters and sliding pills.
     */
    val SpringFluid: SpringSpec<Float> = spring(
        dampingRatio = 0.8f,
        stiffness = 380f
    )

    /**
     * IntOffset spring for slideInVertically / slideOutVertically.
     */
    val SpringFluidIntOffset: SpringSpec<androidx.compose.ui.unit.IntOffset> = spring(
        dampingRatio = 0.8f,
        stiffness = 380f
    )

    /**
     * Gentle spring for settling and ambient motion.
     */
    val SpringGentle: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )
}

/**
 * Shared restrained press animation for genuinely clickable buttons and cards.
 * Scales down subtly to approximately 0.985x on press with smooth spring release.
 * Honors Android reduced-motion settings (scales stay 1.0f when disabled).
 */
@Composable
fun Modifier.sprintPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.985f
): Modifier {
    val motionEnabled = rememberIsMotionEnabled()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && motionEnabled && isPressed) pressedScale else 1.0f,
        animationSpec = SprintMotionCurves.SpringPress,
        label = "SprintPressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Checks whether animations should run based on app preferences and Android system settings.
 */
@Composable
fun rememberIsMotionEnabled(): Boolean {
    val enabled = rememberSprintMotionEnabled()
    return remember(enabled) { enabled && ValueAnimator.areAnimatorsEnabled() }
}
