package com.sprint.health.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun SprintPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes icon: Int? = null,
    trailingIcon: Boolean = false,
    shape: Shape? = null
) = SprintButton(label, onClick, modifier, enabled, loading, icon, trailingIcon, primary = true, customShape = shape)

@Composable
fun SprintSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    shape: Shape? = null
) = SprintButton(label, onClick, modifier, enabled, false, icon, false, primary = false, customShape = shape)

@Composable
fun SprintSecondaryCardButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = com.sprint.health.ui.motion.SprintMotionCurves.SpringPress,
        label = "CardButtonPress"
    )

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .heightIn(min = 48.dp)
            .clip(SprintTheme.shapes.controlSmall)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.divider, SprintTheme.shapes.controlSmall)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick
            )
            .padding(horizontal = spacing.space12, vertical = spacing.space12),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.space8)
        ) {
            if (icon != null) {
                SprintIcon(
                    icon = icon,
                    tint = if (enabled) colors.textPrimary else colors.disabledContent,
                    size = 18.dp
                )
            }
            // Wraps by word as a last resort instead of silently clipping the label.
            Text(
                text = label,
                style = SprintTheme.typography.button,
                color = if (enabled) colors.textPrimary else colors.disabledContent,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}

@Composable
private fun SprintButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    loading: Boolean,
    @DrawableRes icon: Int?,
    trailingIcon: Boolean,
    primary: Boolean,
    customShape: Shape? = null
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val fill = if (primary) colors.actionFill else colors.surfaceElevated
    val foreground = if (primary) colors.onAction else colors.textPrimary
    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = com.sprint.health.ui.motion.SprintMotionCurves.SpringPress,
        label = "Button press"
    )
    val loadingLabel = stringResource(R.string.sprint_loading)
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        interactionSource = interaction,
        modifier = modifier.graphicsLayer { scaleX=scale; scaleY=scale }.sizeIn(minWidth = spacing.minimumTouchTarget, minHeight = spacing.minimumTouchTarget)
            .semantics { if (loading) stateDescription = loadingLabel },
        shape = customShape ?: SprintTheme.shapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = fill,
            contentColor = foreground,
            disabledContainerColor = if (loading) fill else colors.surfaceElevated,
            disabledContentColor = if (loading) foreground else colors.disabledContent
        ),
        contentPadding = PaddingValues(horizontal = spacing.space16, vertical = spacing.space8)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.alpha(if (loading) 0f else 1f),
                horizontalArrangement = Arrangement.spacedBy(spacing.space8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (icon != null && !trailingIcon) SprintIcon(icon, size = 18.dp)
                Text(label, Modifier.weight(1f, fill = false), style = SprintTheme.typography.button)
                if (icon != null && trailingIcon) SprintIcon(icon, size = 18.dp)
            }
            if (loading) {
                // A static busy glyph stays legible when system animations are off.
                SprintIcon(R.drawable.sprint_time, tint = foreground, size = 20.dp)
            }
        }
    }
}

@Composable
fun SprintTextAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.sizeIn(minWidth = SprintTheme.spacing.minimumTouchTarget, minHeight = SprintTheme.spacing.minimumTouchTarget),
        shape = SprintTheme.shapes.controlSmall,
        contentPadding = PaddingValues(horizontal = SprintTheme.spacing.space8),
        colors = ButtonDefaults.textButtonColors(
            contentColor = SprintTheme.colors.textActionAccent,
            disabledContentColor = SprintTheme.colors.disabledContent
        )
    ) { Text(label, style = SprintTheme.typography.button) }
}

@Composable
fun SprintIconButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(SprintTheme.spacing.minimumTouchTarget),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Transparent,
            contentColor = SprintTheme.colors.textPrimary,
            disabledContentColor = SprintTheme.colors.disabledContent
        )
    ) {
        if (filled) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(SprintTheme.shapes.pill)
                    .background(SprintTheme.colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = label,
                    modifier = Modifier.size(20.dp),
                    tint = if (enabled) SprintTheme.colors.textPrimary else SprintTheme.colors.disabledContent
                )
            }
        } else {
            Icon(
                painterResource(icon),
                contentDescription = label,
                modifier = Modifier.size(20.dp),
                tint = if (enabled) SprintTheme.colors.textPrimary else SprintTheme.colors.disabledContent
            )
        }
    }
}
