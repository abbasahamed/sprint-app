package com.sprint.health.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.theme.SprintHaptic
import com.sprint.health.ui.theme.SprintTheme
import com.sprint.health.ui.theme.rememberSprintHaptic

/**
 * Sprint Athletic Spotlight Card (Specular Touch Glow & Non-Interfering Spring Press).
 *
 * Reimagines React Bits SpotlightCard & GlareCard in native Jetpack Compose:
 * - Dynamic radial specular highlight tracks touch position in real time.
 * - Non-interfering pointer pass: observes pointer position without consuming scroll gestures.
 * - Compose-native clickable interaction with scroll slop recognition: vertical scrolling
 *   is never blocked or stalled.
 * - Spring-driven 0.98f press scale feedback with tactile haptic tick.
 * - Clean accessibility: exposes Role.Button when onClick is provided.
 * - If onClick is null, touch consumption is disabled so children and scroll containers receive all gestures.
 * - Graceful fallback when reduced-motion is requested.
 */
@Composable
fun SprintSpotlightCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    interactive: Boolean = true,
    spotlightRadius: Dp = 160.dp,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = if (hero) 20.dp else 16.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = SprintTheme.colors
    val isDark = colors.isDark
    val motionEnabled = rememberIsMotionEnabled()
    val haptic = rememberSprintHaptic()

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    var touchOffset by remember { mutableStateOf<Offset?>(null) }
    val spotlightAlpha = remember { Animatable(0f) }
    val cardScale = remember { Animatable(1.0f) }

    val shape = remember(hero) { RoundedCornerShape(if (hero) 28.dp else 22.dp) }
    val spotlightColor = remember(isDark) {
        if (isDark) colors.brandAccent.copy(alpha = 0.16f)
        else colors.brandAccent.copy(alpha = 0.09f)
    }
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.35f) else Color(0x12352019)
    val borderColor = if (hero) {
        if (isDark) colors.brandAccent.copy(alpha = 0.35f) else colors.cardBorder
    } else {
        if (isDark) colors.divider else colors.cardBorder
    }

    // Drive spring press scale and spotlight fade smoothly from press state
    LaunchedEffect(isPressed, motionEnabled) {
        if (isPressed) {
            haptic(SprintHaptic.Selection)
            if (motionEnabled) {
                cardScale.animateTo(0.98f, SprintMotionCurves.SpringSnappy)
            }
            spotlightAlpha.animateTo(1.0f, tween(100, easing = SprintMotionCurves.EaseOut))
        } else {
            if (motionEnabled) {
                cardScale.animateTo(1.0f, SprintMotionCurves.SpringSnappy)
            }
            spotlightAlpha.animateTo(0.0f, tween(260, easing = SprintMotionCurves.EaseOut))
            touchOffset = null
        }
    }

    Box(
        modifier = modifier
            .scale(cardScale.value)
            .shadow(
                elevation = if (hero) 8.dp else 4.dp,
                shape = shape,
                spotColor = shadowColor,
                ambientColor = shadowColor
            )
            .clip(shape)
            .background(if (hero) colors.surfaceElevated else colors.surface)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = shape
            )
            .then(
                if (interactive && motionEnabled) {
                    // Non-consuming pointer tracking: observes pointer position in Initial pass
                    // without calling change.consume(), allowing scroll containers and child buttons
                    // to handle and scroll freely.
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val firstChange = event.changes.firstOrNull { it.pressed }
                                if (firstChange != null) {
                                    touchOffset = firstChange.position
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                }
            )
            .then(
                if (onClick != null) {
                    Modifier
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null, // Custom scale and specular glow replace default ripple
                            onClick = onClick
                        )
                        .semantics { this.role = Role.Button }
                } else {
                    Modifier
                }
            )
            .drawWithContent {
                drawContent()
                val offset = touchOffset
                if (offset != null && spotlightAlpha.value > 0f) {
                    val radiusPx = spotlightRadius.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                spotlightColor.copy(alpha = spotlightColor.alpha * spotlightAlpha.value),
                                Color.Transparent
                            ),
                            center = offset,
                            radius = radiusPx
                        ),
                        radius = radiusPx,
                        center = offset
                    )
                }
            }
            .padding(contentPadding),
        content = content
    )
}
