package com.sprint.health.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintTheme

/** Display projection of authorized metric state. Callers remove readings when access is lost. */
@Immutable
sealed interface SprintMetricDisplay {
    data class Reading(val value: String, val freshness: Freshness = Freshness.Current) : SprintMetricDisplay
    enum class Freshness { Current, Refreshing, Stale, SyncFailed }

    enum class Unavailable(@StringRes internal val label: Int) : SprintMetricDisplay {
        Missing(R.string.sprint_no_records),
        Loading(R.string.sprint_loading),
        PermissionRequired(R.string.sprint_permission_required),
        PermissionRevoked(R.string.sprint_permission_revoked),
        Unsupported(R.string.sprint_unsupported),
        LimitedHistory(R.string.sprint_limited_history),
        Error(R.string.sprint_metric_error)
    }
}

@Composable
fun SprintMetric(
    label: String,
    state: SprintMetricDisplay,
    modifier: Modifier = Modifier,
    unit: String? = null,
    context: String? = null,
    accent: Color = SprintTheme.colors.textSecondary,
    @DrawableRes icon: Int? = null,
    iconContainerColor: Color? = null,
    accessibilityLabel: String = label,
    minLabelHeight: Dp = Dp.Unspecified
) {
    val colors = SprintTheme.colors
    val type = SprintTheme.typography
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
        Row(
            modifier = if (minLabelHeight != Dp.Unspecified) {
                Modifier.fillMaxWidth().heightIn(min = minLabelHeight)
            } else {
                Modifier.fillMaxWidth()
            },
            horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                if (iconContainerColor != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(iconContainerColor),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(icon, tint = accent, size = 18.dp)
                    }
                } else {
                    SprintIcon(icon, tint = accent, size = 18.dp)
                }
            }
            Text(
                label,
                style = type.componentTitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics {
                    if (accessibilityLabel != label) contentDescription = accessibilityLabel
                }
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4),
            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)
        ) {
            Text(
                (state as? SprintMetricDisplay.Reading)?.value ?: stringResource(R.string.sprint_no_value),
                style = type.secondaryMetric,
                color = colors.textPrimary,
                modifier = Modifier.alignByBaseline()
            )
            if (state is SprintMetricDisplay.Reading && unit != null) {
                Text(
                    unit,
                    modifier = Modifier.alignByBaseline(),
                    style = type.supportingLabel,
                    color = colors.textSecondary
                )
            }
        }
        val status = when (state) {
            is SprintMetricDisplay.Unavailable -> stringResource(state.label)
            is SprintMetricDisplay.Reading -> when (state.freshness) {
                SprintMetricDisplay.Freshness.Current -> null
                SprintMetricDisplay.Freshness.Refreshing -> stringResource(R.string.sprint_refreshing)
                SprintMetricDisplay.Freshness.Stale -> stringResource(R.string.sprint_stale)
                SprintMetricDisplay.Freshness.SyncFailed -> stringResource(R.string.sprint_sync_failed)
            }
        }
        if (status != null) {
            Text(status, style = type.supportingLabel, color = when (state) {
                SprintMetricDisplay.Unavailable.Error -> colors.statusError
                SprintMetricDisplay.Unavailable.PermissionRequired,
                SprintMetricDisplay.Unavailable.PermissionRevoked -> colors.statusWarning
                else -> colors.textSecondary
            })
        }
        if (context != null) Text(context, style = type.supportingLabel, color = colors.textSecondary)
    }
}

@Composable
fun SprintHealthHighlight(
    label: String,
    state: SprintMetricDisplay,
    accent: Color,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    unit: String? = null,
    context: String? = null,
    iconContainerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    visualization: (@Composable () -> Unit)? = null
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val type = SprintTheme.typography

    SprintGlassCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            // 1. Top row: Category icon on left, Chevron on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(SquircleShape())
                        .background(iconContainerColor ?: colors.surfaceElevated)
                        .border(1.dp, colors.divider, SquircleShape()),
                    contentAlignment = Alignment.Center
                ) {
                    SprintIcon(icon = icon, tint = accent, size = 18.dp)
                }

                if (onClick != null) {
                    SprintIcon(
                        icon = R.drawable.sprint_chevron_end,
                        tint = colors.textSecondary,
                        size = 14.dp
                    )
                }
            }

            // 2. Category title on its own line
            Text(
                text = label,
                style = type.supportingLabel,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // 3. Main measurement
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalArrangement = Arrangement.spacedBy(space.space4)
            ) {
                val valueText = (state as? SprintMetricDisplay.Reading)?.value
                    ?: stringResource(R.string.sprint_no_value)
                Text(
                    text = valueText,
                    style = type.secondaryMetric,
                    modifier = Modifier.alignByBaseline(),
                    color = colors.textPrimary
                )
                if (state is SprintMetricDisplay.Reading && unit != null) {
                    Text(
                        text = unit,
                        style = type.supportingLabel,
                        color = colors.textSecondary,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }

            // 4. Supporting context
            val statusText = when (state) {
                is SprintMetricDisplay.Unavailable -> stringResource(state.label)
                is SprintMetricDisplay.Reading -> context
            }
            if (statusText != null) {
                Text(
                    text = statusText,
                    style = type.caption,
                    color = if (state is SprintMetricDisplay.Unavailable) colors.statusWarning else colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (state is SprintMetricDisplay.Reading) {
                visualization?.invoke()
            }
        }
    }
}

internal fun sprintProgress(fraction: Float?): Float? =
    fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)

@Composable
fun SprintLinearProgress(
    fraction: Float?,
    modifier: Modifier = Modifier,
    color: Color = SprintTheme.colors.progressAccent
) {
    val progress = sprintProgress(fraction)
    val track = SprintTheme.colors.progressTrack
    val motion = SprintTheme.motion
    val displayed by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = tween(motion.durationFast, easing = motion.easingStandard),
        label = "Sprint progress"
    )
    Canvas(
        modifier.fillMaxWidth().height(SprintTheme.spacing.space8).semantics {
            if (progress != null) progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
        }
    ) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = corner)
        if (progress != null && progress > 0f && displayed > 0f) {
            drawRoundRect(color, size = Size(size.width * displayed, size.height), cornerRadius = corner)
        }
    }
}

@Composable
fun SprintHydrationPanel(
    amount: Int?,
    goal: Int,
    unit: String,
    quickAddLabel: String,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    unavailable: SprintMetricDisplay.Unavailable = SprintMetricDisplay.Unavailable.Missing
) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val numberFormat = remember(locale) {
        java.text.NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
    }
    val recorded = amount?.takeIf { it >= 0 }
    val canAdd = recorded != null || unavailable == SprintMetricDisplay.Unavailable.Missing

    // Format milliliters into liters for concise, coherent display (e.g. "1.75 L / 2.5 L")
    val currentL = if (recorded != null) numberFormat.format(recorded / 1000.0) else null
    val goalL = numberFormat.format(goal / 1000.0)
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.categoryHydrationContainer),
                    contentAlignment = Alignment.Center
                ) {
                    SprintIcon(
                        R.drawable.sprint_hydration,
                        tint = colors.categoryHydration,
                        size = 20.dp
                    )
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(space.space4)
                ) {
                    Text(
                        stringResource(R.string.sprint_hydration),
                        style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary
                    )
                    if (recorded != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(space.space4),
                            verticalArrangement = Arrangement.spacedBy(space.space4)
                        ) {
                            Text(
                                "${currentL} L",
                                style = SprintTheme.typography.secondaryMetric,
                                modifier = Modifier.alignByBaseline(),
                                color = colors.textPrimary
                            )
                            Text(
                                "/ ${goalL} L",
                                style = SprintTheme.typography.supportingLabel,
                                color = colors.textSecondary,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                    } else {
                        Text(
                            stringResource(R.string.sprint_no_value),
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textSecondary
                        )
                    }
                }
                SprintSecondaryButton(
                    quickAddLabel,
                    onQuickAdd,
                    modifier = Modifier.semantics {
                        contentDescription = "Add 250 milliliters of water"
                    },
                    enabled = enabled && canAdd
                )
            }
            SprintLinearProgress(
                if (recorded != null && goal > 0) recorded.toFloat() / goal else null,
                color = colors.categoryHydration
            )
        }
    }
}
