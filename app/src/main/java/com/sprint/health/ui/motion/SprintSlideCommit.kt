package com.sprint.health.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintHaptic
import com.sprint.health.ui.theme.SprintTheme
import com.sprint.health.ui.theme.rememberSprintHaptic
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Sprint Athletic Slide Commit (Physical Slide-to-Confirm Slider).
 *
 * Reimagines React Bits SlideCommit / SlideToUnlock in native Jetpack Compose:
 * - Prevents accidental workout completions or destructive discards.
 * - Draggable athletic thumb with physical spring resistance and snap-back physics.
 * - Dynamic progress fill and text fade as thumb slides horizontally.
 * - Threshold commit (0.82f): triggers Confirmation haptic pulse and invokes onCommit.
 * - Entire slider track accepts horizontal drags with touch slop detection.
 * - Accessibility: Exposes direct double-tap TalkBack action so motor/vision-impaired
 *   users can commit without continuous swipe gestures.
 * - Reduced-motion fallback: snaps back immediately without elastic oscillation.
 */
@Composable
fun SprintSlideCommit(
    label: String,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    commitThreshold: Float = 0.82f
) {
    val colors = SprintTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = rememberSprintHaptic()
    val motionEnabled = rememberIsMotionEnabled()

    val trackHeight = 56.dp
    val thumbSize = 48.dp
    val trackPadding = 4.dp
    val shape = RoundedCornerShape(28.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight)
            .clip(shape)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.cardBorder, shape)
            .semantics {
                this.role = Role.Button
                this.contentDescription = label
                this.onClick(label = label) {
                    if (enabled) {
                        haptic(SprintHaptic.Confirmation)
                        onCommit()
                        true
                    } else false
                }
            }
    ) {
        val maxDragPx = with(density) { (maxWidth - thumbSize - (trackPadding * 2)).toPx().coerceAtLeast(0f) }
        val dragOffset = remember { Animatable(0f) }

        val currentProgress = if (maxDragPx > 0f) (dragOffset.value / maxDragPx).coerceIn(0f, 1f) else 0f
        val textAlpha = (1f - (currentProgress * 1.6f)).coerceIn(0f, 1f)

        // Whole track handles horizontal drag gestures
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (enabled) {
                        Modifier.pointerInput(maxDragPx, motionEnabled) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    haptic(SprintHaptic.Selection)
                                },
                                onDragEnd = {
                                    scope.launch {
                                        val endProgress = if (maxDragPx > 0f) (dragOffset.value / maxDragPx).coerceIn(0f, 1f) else 0f
                                        if (endProgress >= commitThreshold) {
                                            // Commit threshold reached!
                                            dragOffset.animateTo(maxDragPx, SprintMotionCurves.SpringSnappy)
                                            haptic(SprintHaptic.Confirmation)
                                            onCommit()
                                            // Reset after commit
                                            dragOffset.animateTo(0f, SprintMotionCurves.SpringFluid)
                                        } else {
                                            // Cancelled: elastic snap-back
                                            if (motionEnabled) {
                                                dragOffset.animateTo(0f, SprintMotionCurves.SpringFluid)
                                            } else {
                                                dragOffset.snapTo(0f)
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        if (motionEnabled) {
                                            dragOffset.animateTo(0f, SprintMotionCurves.SpringFluid)
                                        } else {
                                            dragOffset.snapTo(0f)
                                        }
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    scope.launch {
                                        val newOffset = (dragOffset.value + dragAmount).coerceIn(0f, maxDragPx)
                                        dragOffset.snapTo(newOffset)
                                    }
                                }
                            )
                        }
                    } else Modifier
                )
        ) {
            // Dynamic progress fill behind the thumb
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(with(density) { (dragOffset.value + thumbSize.toPx() + trackPadding.toPx()).toDp() })
                    .background(colors.brandAccent.copy(alpha = 0.18f + (currentProgress * 0.40f)))
            )

            // Centered label (fades as slider moves)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = SprintTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary.copy(alpha = textAlpha),
                    maxLines = 1
                )
            }

            // Draggable Thumb
            Box(
                modifier = Modifier
                    .padding(start = trackPadding)
                    .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                    .size(thumbSize)
                    .align(Alignment.CenterStart)
                    .clip(CircleShape)
                    .background(colors.brandAccent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.sprint_chevron_end),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
