package com.sprint.health.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.motion.SprintRollingText
import com.sprint.health.ui.theme.SprintTheme
import java.math.BigInteger
import java.text.NumberFormat

/**
 * Sprint Experience 3.0 — 360° Circular Activity Ring.
 *
 * Visual centerpiece of the Today Dashboard:
 * - 360-degree complete circular progress track starting at 12 o'clock (-90°)
 * - Smooth clockwise Sprint Orange progress arc with rounded caps
 * - Pure neutral background circle with zero gaps or open apertures
 * - Tabular numeral central step count (Inter Black / ExtraBold)
 * - Muted goal reference and prominent Sprint Orange percentage (Inter Bold)
 * - Honest missing ("—") and permission states with zero synthetic fabrication
 * - Adaptive chord reflow for accessibility font scaling
 */
@Composable
fun SprintDial(
    state: SprintMetricDisplay,
    steps: Long?,
    goal: Long?,
    modifier: Modifier = Modifier,
    animateUpdates: Boolean = true
) {
    val reading = state as? SprintMetricDisplay.Reading
    val recorded = steps?.takeIf { reading != null && it >= 0 }
    val progress = recorded?.let { dialProgress(it, goal) }
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val count = recorded?.let(number::format)
    val goalText = goal?.takeIf { it > 0 }?.let(number::format)
    val percent = progress?.percentage?.let(number::format)
    val status = when {
        recorded == null && reading != null -> stringResource(R.string.sprint_metric_error)
        state is SprintMetricDisplay.Unavailable -> stringResource(state.label)
        reading?.freshness == SprintMetricDisplay.Freshness.Refreshing -> stringResource(R.string.sprint_refreshing)
        reading?.freshness == SprintMetricDisplay.Freshness.Stale -> stringResource(R.string.sprint_stale)
        reading?.freshness == SprintMetricDisplay.Freshness.SyncFailed -> stringResource(R.string.sprint_sync_failed)
        else -> null
    }

    val description = buildString {
        if (count != null) {
            append(stringResource(R.string.sprint_dial_steps, count))
            if (goalText != null && percent != null) {
                append(" "); append(stringResource(R.string.sprint_dial_goal_description, goalText, percent))
                if (progress!!.percentage > BigInteger.valueOf(100)) { append(" "); append(stringResource(R.string.sprint_dial_exceeded)) }
                else if (progress.percentage == BigInteger.valueOf(100)) { append(" "); append(stringResource(R.string.sprint_dial_achieved)) }
            } else { append(" "); append(stringResource(R.string.sprint_dial_goal_missing)) }
            if (status != null) append(" $status.")
        } else append(stringResource(R.string.sprint_dial_unavailable, status ?: stringResource(R.string.sprint_no_records)))
    }

    val colors = SprintTheme.colors
    val typography = SprintTheme.typography
    val motion = SprintTheme.motion
    val enabled = animateUpdates && motion.animationsEnabled && ValueAnimator.areAnimatorsEnabled()
    val target = progress?.visual ?: 0f
    val animated = remember { Animatable(target) }

    LaunchedEffect(target, enabled) {
        if (enabled && progress != null) animated.animateTo(target, tween(motion.durationDialReveal, easing = motion.easingStandard))
        else animated.snapTo(target)
    }

    val density = LocalDensity.current
    val fontScale = density.fontScale
    val textMeasurer = rememberTextMeasurer()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = description
                if (progress != null) progressBarRangeInfo = ProgressBarRangeInfo(progress.visual, 0f..1f)
            }
    ) {
        val diameter = maxWidth.coerceAtMost(264.dp).coerceAtLeast(0.dp)
        val strokeWidthDp = 16.dp
        val safeApertureWidth = (diameter - strokeWidthDp * 2 - 16.dp).coerceAtLeast(0.dp)
        val textWidthDp = remember(count, typography.heroActivityNumber, density) {
            if (count != null) {
                val measuredPx = textMeasurer.measure(
                    text = count,
                    style = typography.heroActivityNumber,
                    maxLines = 1
                ).size.width
                with(density) { measuredPx.toDp() }
            } else 0.dp
        }
        val outside = fontScale >= 1.3f || maxWidth < 264.dp || (count != null && textWidthDp > safeApertureWidth)

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(diameter),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val strokeWidth = strokeWidthDp.toPx()
                    val diameterPx = size.minDimension
                    val radius = (diameterPx - strokeWidth) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)

                    // 1. Continuous 360° Neutral Background Track (No gaps, no open aperture)
                    drawCircle(
                        color = colors.progressTrack,
                        radius = radius,
                        center = center,
                        style = Stroke(width = strokeWidth)
                    )

                    // 2. Clockwise Sprint Orange Progress Ring (Starts at 12 o'clock: -90°)
                    val visualFraction = if (progress != null) animated.value.coerceIn(0f, 1f) else 0f
                    if (visualFraction > 0f) {
                        if (visualFraction >= 1f) {
                            // Seamless 360° completed circle
                            drawCircle(
                                color = colors.progressAccent,
                                radius = radius,
                                center = center,
                                style = Stroke(width = strokeWidth)
                            )
                        } else {
                            // Clockwise arc from 12 o'clock (-90°) with rounded caps
                            drawArc(
                                color = colors.progressAccent,
                                startAngle = -90f,
                                sweepAngle = visualFraction * 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // Central Typography vertically centered inside the circle
                if (!outside) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // "Steps" - small muted Inter Medium
                        Text(
                            text = stringResource(R.string.sprint_ui_steps_cdde4f),
                            style = typography.caption.copy(fontWeight = FontWeight.Medium),
                            color = colors.textSecondary
                        )

                        Spacer(Modifier.height(2.dp))

                        // Step count - large Inter Black/ExtraBold, heroActivityNumber
                        if (count != null) {
                            Text(
                                text = count,
                                style = typography.heroActivityNumber,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.sprint_no_value),
                                style = typography.heroActivityNumber,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                        }

                        // Goal - compact muted Inter Medium
                        if (goalText != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.sprint_dial_goal, goalText),
                                style = typography.supportingLabel,
                                color = colors.textSecondary
                            )
                        }

                        // Percentage - Sprint Orange, Inter Bold (direct text, no floating badge)
                        if (percent != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$percent%",
                                style = typography.button.copy(fontWeight = FontWeight.Bold),
                                color = colors.brandAccent
                            )
                        }

                        // Status message for missing/permission states
                        if (count == null && status != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = status,
                                style = typography.supportingLabel,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Outside reflow for accessibility font scaling >= 1.3x
            if (outside) {
                Spacer(Modifier.height(SprintTheme.spacing.space12))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_steps_cdde4f),
                        style = typography.caption.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary
                    )
                    if (count != null) {
                        SprintRollingText(
                            text = count,
                            style = typography.heroActivityNumber,
                            color = colors.textPrimary
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.sprint_no_value),
                            style = typography.heroActivityNumber,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (goalText != null) {
                        Text(
                            text = stringResource(R.string.sprint_dial_goal, goalText),
                            style = typography.supportingLabel,
                            color = colors.textSecondary
                        )
                    }
                    if (percent != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$percent%",
                            style = typography.button.copy(fontWeight = FontWeight.Bold),
                            color = colors.brandAccent
                        )
                    }
                    if (count == null && status != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = status,
                            style = typography.supportingLabel,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (status != null && count != null && outside) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = status,
                    style = typography.supportingLabel,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
            if (count != null && goalText == null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.sprint_ui_goal_unavailable_c59473),
                    style = typography.supportingLabel,
                    color = colors.textSecondary
                )
            }
        }
    }
}

internal data class DialProgress(val visual: Float, val percentage: BigInteger, val remaining: Long)

/** Percentage floors positive fractions, so an incomplete reading never says 100%. */
internal fun dialProgress(steps: Long, goal: Long?): DialProgress? {
    if (steps < 0L) return null
    val target = goal?.takeIf { it > 0L } ?: return null
    val remaining = (target - steps).coerceAtLeast(0L)
    val percentage = BigInteger.valueOf(steps)
        .multiply(BigInteger.valueOf(100))
        .divide(BigInteger.valueOf(target))
    val visual = (steps.toDouble() / target.toDouble()).toFloat().coerceIn(0f, 1f)
    return DialProgress(visual, percentage, remaining)
}
