package com.sprint.health.feature.health

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.ui.components.SprintMetricDisplay
import androidx.compose.ui.res.stringResource
import java.text.NumberFormat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.components.SprintGlassCard
import com.sprint.health.ui.components.SprintIcon
import com.sprint.health.ui.components.SprintSectionHeader
import com.sprint.health.ui.components.SquircleShape
import com.sprint.health.ui.components.rememberBottomBarClearance
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Experience 3.0 — Health Hub Screen.
 *
 * Implements the Apple Studio Editorial design system:
 * - Editorial screen title and profile avatar button
 * - Floating Glass metric cards with 32dp elevated category plates
 * - Precision metric numerals (Inter Bold tabular figures) with baseline-aligned units
 * - Visual fluid progress track for Hydration
 * - Honest missing ("—") and permission states with zero synthetic fabrication
 */
@Composable
fun HealthScreen(
    onNavigate: (String) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDevelopment: Boolean = false,
    state: TodayUiState
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val scrollState = rememberScrollState()
    val locale = LocalConfiguration.current.locales[0]
    val number = NumberFormat.getIntegerInstance(locale)
    val current = state.measurements
    val steps = current.steps
    val stepStatus = when (val display = current.stepState) {
        is SprintMetricDisplay.Unavailable -> stringResource(display.label)
        is SprintMetricDisplay.Reading -> when (display.freshness) {
            SprintMetricDisplay.Freshness.Current -> if (isDevelopment) current.goal?.let { "Daily goal ${number.format(it)}" } ?: "Daily goal unavailable" else "Today · Health Connect"
            SprintMetricDisplay.Freshness.Refreshing -> "Refreshing steps"
            SprintMetricDisplay.Freshness.Stale, SprintMetricDisplay.Freshness.SyncFailed -> "Previous Health Connect reading"
        }
    }
    val recordedDays = state.weekSteps.values.filterNotNull()
    val active = recordedDays.takeIf { it.isNotEmpty() }?.count { it > 0 }
    val missing = stringResource(R.string.sprint_no_records)
    val bottomClearance = rememberBottomBarClearance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space16, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space20)
    ) {
        // 1. Editorial Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_your_health_3171a7),
                        style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary
                    )
                    if (isDevelopment) {
                        Box(
                            modifier = Modifier
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.divider, SprintTheme.shapes.pill)
                                .padding(horizontal = space.space8, vertical = 2.dp)
                        ) {
                            Text(
                                stringResource(R.string.sprint_ui_demo_e52c85),
                                style = SprintTheme.typography.badge,
                                color = colors.textActionAccent
                            )
                        }
                    }
                }
                Spacer(Modifier.height(space.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_health_3703cd),
                    modifier = Modifier.semantics { heading() },
                    style = SprintTheme.typography.screenTitle,
                    color = colors.textPrimary
                )
            }
            // 40dp Circular Floating Glass Profile Button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.divider, CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.sprint_ui_profile_and_settings_9b3d12),
                        onClick = onProfileClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_profile,
                    tint = colors.textPrimary,
                    size = 20.dp
                )
            }
        }

        // 2. Section A: Movement
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            SprintSectionHeader(stringResource(R.string.sprint_ui_movement_dc8127))

            HealthCategoryCard(
                title = "Steps",
                metric = steps?.let(number::format) ?: "—",
                unit = if (steps != null) "steps" else "",
                status = stepStatus,
                icon = R.drawable.sprint_steps,
                accent = colors.categoryActivity,
                containerColor = colors.categoryActivityContainer,
                onClick = { onNavigate("Steps") }
            )

            HealthCategoryCard(
                title = "Distance",
                metric = metricValue(current.distance),
                unit = "km",
                status = if (current.distance is SprintMetricDisplay.Reading) "Today · Recorded ground travel" else missing,
                icon = R.drawable.sprint_distance,
                accent = colors.categoryActivity,
                containerColor = colors.categoryActivityContainer,
                onClick = { onNavigate("Distance") }
            )

            HealthCategoryCard(
                title = "Active energy",
                metric = metricValue(current.energy),
                unit = "kcal",
                status = if (current.energy is SprintMetricDisplay.Reading) "Today · Movement energy" else missing,
                icon = R.drawable.sprint_energy,
                accent = colors.categoryActivity,
                containerColor = colors.categoryActivityContainer,
                onClick = { onNavigate("ActiveEnergy") }
            )

            HealthCategoryCard(
                title = "Active time",
                metric = metricValue(current.activeTime),
                unit = "min",
                status = if (current.activeTime is SprintMetricDisplay.Reading) "Today · Active movement" else missing,
                icon = R.drawable.sprint_time,
                accent = colors.categoryActivity,
                containerColor = colors.categoryActivityContainer,
                onClick = { onNavigate("ActiveTime") }
            )

            HealthCategoryCard(
                title = "Active days",
                metric = active?.let(number::format) ?: "—",
                unit = if (active != null) "days" else "",
                status = if (active != null) "This week · ${recordedDays.size} recorded days" else stepStatus.takeIf { steps == null } ?: missing,
                icon = R.drawable.sprint_activity_consistency,
                accent = colors.categoryRecovery,
                containerColor = colors.categoryActivityConsistencyContainer,
                onClick = { onNavigate("ActiveDays") }
            )
        }

        // 3. Section B: Daily wellness
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            SprintSectionHeader(stringResource(R.string.sprint_ui_daily_wellness_462715))

            HealthCategoryCard(
                title = "Sleep",
                metric = metricValue(current.sleep),
                unit = "",
                status = if (current.sleep is SprintMetricDisplay.Reading) "Time asleep · Last night" else missing,
                icon = R.drawable.sprint_sleep,
                accent = colors.categorySleep,
                containerColor = colors.categorySleepContainer,
                onClick = { onNavigate("Sleep") }
            )

            val hydrationFraction = current.hydrationMl?.let {
                (it.toFloat() / current.hydrationGoalMl.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            }
            val formattedLiters = current.hydrationMl?.let {
                val l = it / 1000.0
                if (l % 1.0 == 0.0) "${l.toInt()}" else String.format(locale, "%.2f", l).trimEnd('0').trimEnd('.')
            }

            HealthCategoryCard(
                title = "Hydration",
                metric = formattedLiters ?: "—",
                unit = if (current.hydrationMl != null) "L" else "",
                status = if (current.hydrationMl != null) "Daily target ${current.hydrationGoalMl / 1000.0} L" else missing,
                icon = R.drawable.sprint_hydration,
                accent = colors.categoryHydration,
                containerColor = colors.categoryHydrationContainer,
                progressFraction = hydrationFraction,
                progressColor = colors.categoryHydration,
                onClick = { onNavigate("Hydration") }
            )

            HealthCategoryCard(
                title = "Weight",
                metric = metricValue(current.weightState),
                unit = if (current.weightState is SprintMetricDisplay.Reading) current.weightUnit.symbol else "",
                status = if (current.weightState is SprintMetricDisplay.Reading) "Latest recorded weight" else missing,
                icon = R.drawable.sprint_weight,
                accent = colors.categoryRecovery,
                containerColor = colors.categoryRecoveryContainer,
                onClick = { onNavigate("Weight") }
            )
        }
    }
}

private fun metricValue(state: SprintMetricDisplay) = (state as? SprintMetricDisplay.Reading)?.value ?: "—"

/**
 * Floating Glass Health Metric Card with elevated circular plate and optional progress indicator.
 */
@Composable
private fun HealthCategoryCard(
    title: String,
    metric: String,
    unit: String,
    status: String,
    icon: Int,
    accent: Color,
    containerColor: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    progressColor: Color? = null
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = space.space4),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            // Category tag and navigation chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(SquircleShape())
                            .background(containerColor ?: accent.copy(alpha = 0.15f))
                            .border(1.dp, colors.divider, SquircleShape()),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(
                            icon = icon,
                            tint = accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                SprintIcon(
                    icon = R.drawable.sprint_chevron_end,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Metric Value Row (Secondary Metric 26sp Bold Inter with tabular figures)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(space.space4)
            ) {
                Text(
                    text = metric,
                    style = SprintTheme.typography.secondaryMetric,
                    modifier = Modifier.alignByBaseline(),
                    color = colors.textPrimary
                )
                if (metric != "—" && unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = SprintTheme.typography.supportingLabel,
                        modifier = Modifier.alignByBaseline(),
                        color = colors.textSecondary
                    )
                }
            }

            // Optional Linear Progress Track (e.g. for Hydration)
            if (progressFraction != null && progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(SprintTheme.shapes.pill)
                        .background(colors.progressTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .fillMaxHeight()
                            .clip(SprintTheme.shapes.pill)
                            .background(progressColor ?: colors.brandAccent)
                    )
                }
            }

            // Status Context Description
            Text(
                text = status,
                style = SprintTheme.typography.caption,
                color = colors.textSecondary
            )
        }
    }
}
