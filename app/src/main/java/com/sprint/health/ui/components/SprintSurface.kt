package com.sprint.health.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Athletic Surface Primitive.
 *
 * Theme-aware container with soft borderless surfaces, calibrated corner radii,
 * and optional hairline borders for secondary elevation.
 */
@Composable
fun SprintSurface(
    modifier: Modifier = Modifier,
    shape: Shape = SprintTheme.shapes.panelStandard,
    backgroundColor: Color = SprintTheme.colors.surface,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    contentPadding: Dp = SprintTheme.spacing.panelPadding,
    content: @Composable BoxScope.() -> Unit
) {
    val styledModifier = modifier
        .clip(shape)
        .background(backgroundColor, shape)
        .let { base ->
            if (borderColor != null) {
                base.border(BorderStroke(borderWidth, borderColor), shape)
            } else {
                base
            }
        }
        .padding(contentPadding)

    Box(
        modifier = styledModifier,
        content = content
    )
}
