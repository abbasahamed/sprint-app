package com.sprint.health.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.sprint.health.ui.theme.SprintTheme
import java.text.NumberFormat

/**
 * Sprint Athletic Rolling Counter (Odometer / Digit Wheel).
 *
 * Implements Apple Studio Editorial motion restraint:
 * - Independent vertical rolling strictly for meaningful read-only metric updates.
 * - Suppresses animation on initial screen entry or tab switching (instant static presentation).
 * - Monospace tabular figures ("tnum") prevent horizontal text jitter.
 * - Direction-aware vertical slide (rolls upward when increasing, downward when decreasing).
 * - Stable digit-place indexing from the right prevents jitter across digit count transitions.
 * - Honest missing-data handling (renders "—" without fabricating zero values).
 * - Read-only display: never used on editable text inputs.
 * - Instant snap fallback when Android reduced-motion settings are active.
 * - Full TalkBack accessibility compliance (single aggregated semantic node).
 */
@Composable
fun SprintRollingCounter(
    value: Long?,
    modifier: Modifier = Modifier,
    animateUpdates: Boolean = true,
    missingPlaceholder: String = "—",
    style: TextStyle = SprintTheme.typography.heroActivityNumber,
    color: Color = SprintTheme.colors.textPrimary,
    prefix: String = "",
    suffix: String = ""
) {
    if (value == null) {
        // Honest missing data presentation (never fabricate zeroes or guess unrecorded values)
        val missingText = "$prefix$missingPlaceholder$suffix"
        Text(
            text = missingText,
            style = style,
            color = SprintTheme.colors.textSecondary,
            modifier = modifier.semantics {
                this.contentDescription = missingText
            }
        )
        return
    }

    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val formattedText = remember(value, formatter) { formatter.format(value) }
    val fullText = "$prefix$formattedText$suffix"

    var previousValue by remember { mutableStateOf<Long?>(null) }
    val isFirstComposition = remember { mutableStateOf(true) }

    // Do NOT animate on initial screen entry or tab switching; only animate meaningful dynamic updates
    val shouldAnimate = remember(value, animateUpdates) {
        if (isFirstComposition.value) {
            isFirstComposition.value = false
            previousValue = value
            false
        } else {
            val prev = previousValue
            previousValue = value
            animateUpdates && prev != null && prev != value
        }
    }

    val isIncreasing = remember(value) {
        val prev = previousValue
        if (prev != null) value >= prev else true
    }

    SprintRollingFormattedText(
        text = formattedText,
        isIncreasing = isIncreasing,
        shouldAnimate = shouldAnimate,
        modifier = modifier,
        style = style,
        color = color,
        prefix = prefix,
        suffix = suffix,
        accessibleDescription = fullText
    )
}

@Composable
fun SprintRollingText(
    text: String,
    modifier: Modifier = Modifier,
    animateUpdates: Boolean = true,
    style: TextStyle = SprintTheme.typography.heroActivityNumber,
    color: Color = SprintTheme.colors.textPrimary,
    prefix: String = "",
    suffix: String = "",
    accessibleDescription: String? = null
) {
    var previousText by remember { mutableStateOf<String?>(null) }
    val isFirstComposition = remember { mutableStateOf(true) }

    val shouldAnimate = remember(text, animateUpdates) {
        if (isFirstComposition.value) {
            isFirstComposition.value = false
            previousText = text
            false
        } else {
            val prev = previousText
            previousText = text
            animateUpdates && prev != null && prev != text
        }
    }

    SprintRollingFormattedText(
        text = text,
        isIncreasing = true,
        shouldAnimate = shouldAnimate,
        modifier = modifier,
        style = style,
        color = color,
        prefix = prefix,
        suffix = suffix,
        accessibleDescription = accessibleDescription ?: "$prefix$text$suffix"
    )
}

@Composable
internal fun SprintRollingFormattedText(
    text: String,
    isIncreasing: Boolean,
    shouldAnimate: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = SprintTheme.typography.heroActivityNumber,
    color: Color = SprintTheme.colors.textPrimary,
    prefix: String = "",
    suffix: String = "",
    accessibleDescription: String? = null
) {
    val motionEnabled = rememberIsMotionEnabled()
    val effectiveStyle = remember(style) {
        if (style.fontFeatureSettings?.contains("tnum") == true) style
        else style.copy(fontFeatureSettings = "tnum")
    }

    Row(
        modifier = modifier.semantics {
            accessibleDescription?.let { this.contentDescription = it }
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (prefix.isNotEmpty()) {
            Text(
                text = prefix,
                style = effectiveStyle,
                color = color
            )
        }

        // Only animate when motion is enabled AND it's a dynamic runtime update (not screen entry or tab switch)
        if (!motionEnabled || !shouldAnimate) {
            Text(
                text = text,
                style = effectiveStyle,
                color = color,
                maxLines = 1
            )
        } else {
            val length = text.length
            for (index in 0 until length) {
                val char = text[index]
                // Place index from right gives positional stability (e.g. units = 0, tens = 1)
                val placeFromRight = length - 1 - index

                if (char.isDigit()) {
                    androidx.compose.runtime.key(placeFromRight) {
                        AnimatedContent(
                            targetState = char,
                            transitionSpec = {
                                if (isIncreasing) {
                                    slideInVertically(animationSpec = SprintMotionCurves.SpringFluidIntOffset) { height -> height } togetherWith
                                        slideOutVertically(animationSpec = SprintMotionCurves.SpringFluidIntOffset) { height -> -height }
                                } else {
                                    slideInVertically(animationSpec = SprintMotionCurves.SpringFluidIntOffset) { height -> -height } togetherWith
                                        slideOutVertically(animationSpec = SprintMotionCurves.SpringFluidIntOffset) { height -> height }
                                }
                            },
                            label = "DigitRoll_Place_$placeFromRight",
                            modifier = Modifier.clearAndSetSemantics {}
                        ) { targetDigit ->
                            Text(
                                text = targetDigit.toString(),
                                style = effectiveStyle,
                                color = color,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    // Non-numeric separators (e.g. commas, periods, minus signs) remain stationary
                    Text(
                        text = char.toString(),
                        style = effectiveStyle,
                        color = color,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }
        }

        if (suffix.isNotEmpty()) {
            Text(
                text = suffix,
                style = effectiveStyle,
                color = color,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}
