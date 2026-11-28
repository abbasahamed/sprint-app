package com.sprint.health.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Athletic Shiny Text (Event-Driven Bounded Specular Light Sweep).
 *
 * Reimagines React Bits ShinyText for native Jetpack Compose:
 * - Event-driven or bounded: runs exactly [cycles] specular passes (default 1) when triggered,
 *   then cleanly rests at static text color to avoid perpetual battery/GPU drain.
 * - Engineered for milestone achievements, goal streaks, and personal records (PRs).
 * - Zero layout shifts during animation.
 * - Instantly falls back to static text when reduced-motion is active or when idle.
 */
@Composable
fun SprintShinyText(
    text: String,
    modifier: Modifier = Modifier,
    trigger: Any? = null,
    cycles: Int = 1,
    durationMs: Int = 1800,
    style: TextStyle = SprintTheme.typography.button,
    baseColor: Color = SprintTheme.colors.textPrimary,
    shineColor: Color = SprintTheme.colors.brandAccent,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    textAlign: TextAlign? = null
) {
    val motionEnabled = rememberIsMotionEnabled()
    var isShimmering by remember { mutableFloatStateOf(-1f) }

    LaunchedEffect(trigger, motionEnabled) {
        if (trigger != null && motionEnabled && cycles > 0) {
            val animatable = Animatable(-1f)
            for (i in 0 until cycles) {
                animatable.snapTo(-1f)
                animatable.animateTo(
                    targetValue = 2f,
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                ) {
                    isShimmering = value
                }
            }
            isShimmering = -1f // Rest at idle
        } else {
            isShimmering = -1f
        }
    }

    if (motionEnabled && isShimmering in -0.99f..2.0f) {
        val offsetRatio = isShimmering
        val brush = Brush.linearGradient(
            colors = listOf(
                baseColor,
                shineColor,
                baseColor
            ),
            start = Offset(x = offsetRatio * 320f, y = 0f),
            end = Offset(x = (offsetRatio + 0.8f) * 320f, y = 100f),
            tileMode = TileMode.Clamp
        )

        Text(
            text = text,
            modifier = modifier,
            style = style.copy(brush = brush),
            maxLines = maxLines,
            overflow = overflow,
            textAlign = textAlign
        )
    } else {
        // Idle resting state: standard high-contrast text with zero GPU shader overhead
        Text(
            text = text,
            modifier = modifier,
            style = style,
            color = baseColor,
            maxLines = maxLines,
            overflow = overflow,
            textAlign = textAlign
        )
    }
}
