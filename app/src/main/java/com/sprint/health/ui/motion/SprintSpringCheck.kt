package com.sprint.health.ui.motion

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintHaptic
import com.sprint.health.ui.theme.SprintTheme
import com.sprint.health.ui.theme.rememberSprintHaptic

/**
 * Sprint Athletic Spring Check (Subtle Confirmation Checkbox for Workout Set Logging).
 *
 * Implements Apple Studio Editorial motion restraint:
 * - Subtle confirmation micro-scale (~1.04x) with no exaggerated elastic wobble or bounce.
 * - Gentle micro-depression (~0.985x) and immediate release on undo / uncheck.
 * - Crisp tactile haptic feedback: Confirmation vibration on check, Selection tick on undo.
 * - High-contrast athletic visuals: Sprint Orange (#FF5938) fill in active state,
 *   subtle Floating Glass hairline border in incomplete state.
 * - Guarantees minimum 48dp touch target for athletic fingertips with sweaty hands.
 * - Instant snap fallback when reduced-motion is requested.
 * - Full TalkBack compliance with Role.Checkbox and dynamic stateDescription.
 */
@Composable
fun SprintSpringCheck(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 28.dp,
    label: String? = null
) {
    val colors = SprintTheme.colors
    val motionEnabled = rememberIsMotionEnabled()
    val haptic = rememberSprintHaptic()

    val scaleAnim = remember { Animatable(1.0f) }

    LaunchedEffect(checked) {
        if (motionEnabled) {
            if (checked) {
                haptic(SprintHaptic.Confirmation)
                // Restrained confirmation: brief rise to ~1.04x followed by calm return to 1.0f
                scaleAnim.animateTo(
                    targetValue = 1.04f,
                    animationSpec = tween(durationMillis = 80, easing = SprintMotionCurves.EaseOut)
                )
                scaleAnim.animateTo(
                    targetValue = 1.0f,
                    animationSpec = SprintMotionCurves.SpringPress
                )
            } else {
                haptic(SprintHaptic.Selection)
                // Subtle micro-depression on undo
                scaleAnim.animateTo(
                    targetValue = 0.985f,
                    animationSpec = tween(durationMillis = 60, easing = SprintMotionCurves.EaseOut)
                )
                scaleAnim.animateTo(
                    targetValue = 1.0f,
                    animationSpec = SprintMotionCurves.SpringPress
                )
            }
        } else {
            scaleAnim.snapTo(1.0f)
        }
    }

    val backgroundColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surface.copy(alpha = 0.4f)
            checked -> colors.brandAccent
            else -> colors.surfaceElevated.copy(alpha = 0.6f)
        },
        animationSpec = if (motionEnabled) tween(160, easing = SprintMotionCurves.EaseOut) else snap(),
        label = "SpringCheckBg"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.divider.copy(alpha = 0.3f)
            checked -> colors.brandAccent
            else -> colors.cardBorder
        },
        animationSpec = if (motionEnabled) tween(160, easing = SprintMotionCurves.EaseOut) else snap(),
        label = "SpringCheckBorder"
    )

    val checkIconScale by animateFloatAsState(
        targetValue = if (checked) 1.0f else 0.7f,
        animationSpec = if (motionEnabled) SprintMotionCurves.SpringPress else snap(),
        label = "SpringCheckIconScale"
    )

    val checkIconAlpha by animateFloatAsState(
        targetValue = if (checked) 1.0f else 0.0f,
        animationSpec = if (motionEnabled) tween(120) else snap(),
        label = "SpringCheckIconAlpha"
    )

    val shape = remember { RoundedCornerShape(8.dp) }
    val accessibleDesc = label ?: if (checked) "Set completed" else "Complete set"
    val accessibleState = if (checked) "Completed" else "Incomplete"

    // Outer touch target box (at least 48dp x 48dp for accessibility)
    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange
            )
            .semantics {
                this.contentDescription = accessibleDesc
                this.stateDescription = accessibleState
            },
        contentAlignment = Alignment.Center
    ) {
        // Visual indicator box (size Dp, default 28dp)
        Box(
            modifier = Modifier
                .size(size)
                .scale(scaleAnim.value)
                .clip(shape)
                .background(backgroundColor)
                .border(width = 1.5.dp, color = borderColor, shape = shape),
            contentAlignment = Alignment.Center
        ) {
            if (checkIconAlpha > 0.01f) {
                Icon(
                    painter = painterResource(R.drawable.sprint_check),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = checkIconAlpha),
                    modifier = Modifier
                        .size(size * 0.58f)
                        .scale(checkIconScale)
                )
            }
        }
    }
}
