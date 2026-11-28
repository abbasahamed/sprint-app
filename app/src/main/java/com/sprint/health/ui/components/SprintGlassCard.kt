package com.sprint.health.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.motion.SprintMotionCurves
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Experience 3.0 — Floating Glass Card Surface.
 *
 * Implements the approved Atelier Minimalist Floating Glass surface:
 * - Subtle layered surface tone with controlled 1px hairline border highlights
 * - Restrained ambient shadow elevation lifting the surface off the deep canvas
 * - Responsive 0.985x spring touch feedback when interactive (Calm Premium Motion)
 * - Accessible contrast across Dark Obsidian (#101010) and Light Porcelain (#F5F4F0)
 * - Highly performant (zero expensive real-time GPU blur passes on scrolling lists)
 */
@Composable
fun SprintGlassCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    shape: Shape? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = SprintTheme.colors
    val isDark = colors.isDark
    val cardShape = shape ?: if (hero) SprintTheme.shapes.panelHero else SprintTheme.shapes.panelStandard
    val cardBackground = if (isDark) colors.surface else colors.surface
    val cardBorder = if (isDark) colors.divider else colors.cardBorder
    val shadowElevation = if (hero) 6.dp else 3.dp
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.35f) else Color(0x12352019)

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.985f else 1f,
        animationSpec = SprintMotionCurves.SpringPress,
        label = "GlassCardPress"
    )

    val baseModifier = modifier
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .shadow(
            elevation = shadowElevation,
            shape = cardShape,
            spotColor = shadowColor,
            ambientColor = shadowColor
        )
        .clip(cardShape)
        .background(cardBackground)
        .border(1.dp, cardBorder, cardShape)

    val clickableModifier = if (onClick != null) {
        baseModifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { role = Role.Button }
    } else {
        baseModifier
    }

    Box(
        modifier = clickableModifier.padding(SprintTheme.spacing.panelPadding),
        content = content
    )
}

