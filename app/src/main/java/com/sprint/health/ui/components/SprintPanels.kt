package com.sprint.health.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun SprintPanel(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    elevated: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = SprintTheme.colors
    val isDark = colors.isDark
    SprintSurface(
        modifier.fillMaxWidth(),
        shape = if (hero) SprintTheme.shapes.panelHero else SprintTheme.shapes.panelStandard,
        backgroundColor = if (elevated) colors.surfaceElevated else colors.surface,
        borderColor = if (isDark) null else colors.cardBorder,
        borderWidth = 1.dp,
        content = content
    )
}

/** A single navigation target. Place independent controls beside this panel, outside its click target. */
@Composable
fun SprintInteractivePanel(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SprintTheme.colors
    val isDark = colors.isDark
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = SprintTheme.spacing.minimumTouchTarget)
            .semantics { role = Role.Button },
        shape = SprintTheme.shapes.panelStandard,
        color = colors.surface,
        border = if (isDark) null else androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder),
        contentColor = if (enabled) colors.textPrimary else colors.disabledContent
    ) {
        Row(Modifier.padding(SprintTheme.spacing.panelPadding), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), content = content)
            Spacer(Modifier.width(SprintTheme.spacing.space8))
            SprintIcon(R.drawable.sprint_chevron_end, tint = colors.textSecondary)
        }
    }
}

/**
 * Sprint Experience 3.0 — Athletic Training Launcher Panel.
 *
 * Designed using Atelier Minimalist Floating Glass surface:
 * - Floating glass container with tactile 0.985x spring touch feedback
 * - Elevated 44dp circular icon container in brand accent
 * - Athletic typography hierarchy for title and description
 * - High-contrast 36dp circular play affordance
 */
@Composable
fun SprintTrainingPanel(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.sprint_start_workout),
    description: String = stringResource(R.string.sprint_workout_description)
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space.space16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Elevated 44dp circular training icon container
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_training,
                    tint = colors.brandAccent,
                    size = 22.dp
                )
            }

            // Training description
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(space.space4)
            ) {
                Text(
                    text = title,
                    style = SprintTheme.typography.sectionHeading,
                    color = colors.textPrimary
                )
                Text(
                    text = description,
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            }

            // High-contrast 36dp circular play button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.brandAccent),
                contentAlignment = Alignment.Center
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_play,
                    tint = Color.White,
                    size = 16.dp
                )
            }
        }
    }
}
