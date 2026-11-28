package com.sprint.health.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sprint Kinetic Chronometer Hero Component.
 *
 * Distinctive athletic visual hero for Sprint Experience 3.0:
 * - 140dp precision circular instrument
 * - High-precision quadrant and radial telemetry ticks (30° intervals)
 * - Athletic 270° progress sweep in Sprint Orange with subtle breathing pulse
 * - Elevated center aperture plate housing the athletic sprint vector glyph
 */
@Composable
fun SprintKineticChronometer(
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val motion = SprintTheme.motion

    // Subtle, calm breathing pulse (240° -> 285° sweep) respecting reduced motion
    val infiniteTransition = rememberInfiniteTransition(label = "ChronometerSweep")
    val animatedSweep by if (motion.animationsEnabled) {
        infiniteTransition.animateFloat(
            initialValue = 245f,
            targetValue = 285f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "SweepArc"
        )
    } else {
        remember { mutableFloatStateOf(270f) }
    }

    Box(
        modifier = modifier.size(140.dp),
        contentAlignment = Alignment.Center
    ) {
        // 1. Telemetry Gauges & Circular Arc Track
        Canvas(modifier = Modifier.size(140.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val trackRadius = (size.width / 2f) - 16.dp.toPx()
            val trackStroke = 4.5.dp.toPx()

            // Inactive base circular track
            drawCircle(
                color = colors.progressTrack,
                radius = trackRadius,
                center = center,
                style = Stroke(width = trackStroke)
            )

            // Active Sprint Orange progress arc starting at 12 o'clock (-90°)
            val arcTopLeft = Offset(center.x - trackRadius, center.y - trackRadius)
            val arcSize = Size(trackRadius * 2f, trackRadius * 2f)
            drawArc(
                color = colors.brandAccent,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = trackStroke, cap = StrokeCap.Round)
            )

            // Outer radial chronometer ticks at 30° increments
            val outerRadius = trackRadius + 12.dp.toPx()
            val majorTickLength = 6.dp.toPx()
            val minorTickLength = 3.5.dp.toPx()

            for (angleDeg in 0 until 360 step 30) {
                val angleRad = Math.toRadians((angleDeg - 90).toDouble()).toFloat()
                val isQuadrant = angleDeg % 90 == 0
                val tickLength = if (isQuadrant) majorTickLength else minorTickLength
                val strokeWidth = if (isQuadrant) 2.dp.toPx() else 1.dp.toPx()
                val tickColor = if (isQuadrant) {
                    colors.brandAccent.copy(alpha = 0.85f)
                } else {
                    colors.divider.copy(alpha = 0.6f)
                }

                val startX = center.x + (outerRadius - tickLength) * cos(angleRad)
                val startY = center.y + (outerRadius - tickLength) * sin(angleRad)
                val endX = center.x + outerRadius * cos(angleRad)
                val endY = center.y + outerRadius * sin(angleRad)

                drawLine(
                    color = tickColor,
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }
        }

        // 2. Center Elevated Aperture Plate with Athletic Sprint Glyph
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(1.dp, colors.divider, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SprintIcon(
                icon = R.drawable.sprint_running,
                tint = colors.brandAccent,
                size = 32.dp
            )
        }
    }
}
