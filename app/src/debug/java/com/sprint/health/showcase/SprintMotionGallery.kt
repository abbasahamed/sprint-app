package com.sprint.health.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.motion.*
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Athletic Motion Lab & Developer Gallery.
 *
 * Dedicated debug-only screen for interactively inspecting and validating
 * Sprint's native motion components:
 * 1. SprintRollingCounter: Rapid updates, negative values, large numbers, changing digit counts, missing data.
 * 2. SprintSpotlightCard: Specular touch glow, non-interfering scroll, child button clicks.
 * 3. SprintShinyText: Bounded event-driven specular sheen without perpetual background loop.
 * 4. SprintSpringCheck: Elastic pop workout set completion with haptic tick and undo.
 * 5. SprintSlideCommit: Isolated slide-to-confirm interaction preview.
 */
@Composable
fun SprintMotionGallery(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    var counterValue by rememberSaveable { mutableStateOf<Long?>(8432L) }
    var shimmerTrigger by remember { mutableStateOf<Int?>(null) }
    var set1Completed by rememberSaveable { mutableStateOf(true) }
    var set2Completed by rememberSaveable { mutableStateOf(false) }
    var set3Completed by rememberSaveable { mutableStateOf(false) }
    var slideCommitMessage by rememberSaveable { mutableStateOf("") }
    var cardClickCount by rememberSaveable { mutableIntStateOf(0) }
    var childButtonClickCount by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Gallery Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = space.screenHorizontalCompact, vertical = space.space12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "MOTION LAB",
                    style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandAccent
                )
                Text(
                    text = "Developer Gallery",
                    style = SprintTheme.typography.sectionHeading,
                    color = colors.textPrimary
                )
            }
            if (onBack != null) {
                SprintTextAction(label = "Back", onClick = onBack)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.screenHorizontalCompact, vertical = space.space8)
                .padding(bottom = rememberBottomBarClearance()),
            verticalArrangement = Arrangement.spacedBy(space.space16)
        ) {
            // -------------------------------------------------------------
            // SECTION 1: SPRINT ROLLING COUNTER BENCH
            // -------------------------------------------------------------
            SprintSectionHeader("1. SprintRollingCounter")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = "Digit wheel with tabular numbers (tnum), direction-aware rolling, and honest missing data.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "ACTIVE VALUE",
                                style = SprintTheme.typography.supportingLabel,
                                color = colors.textSecondary
                            )
                            SprintRollingCounter(
                                value = counterValue,
                                style = SprintTheme.typography.heroActivityNumber,
                                suffix = if (counterValue != null) " STEPS" else ""
                            )
                        }
                    }

                    // Interactive controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        SprintSecondaryButton(
                            label = "+ 1,000",
                            onClick = { counterValue = (counterValue ?: 0L) + 1000L },
                            modifier = Modifier.weight(1f)
                        )
                        SprintSecondaryButton(
                            label = "− 500",
                            onClick = { counterValue = (counterValue ?: 0L) - 500L },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        SprintSecondaryButton(
                            label = "999 → 1,000",
                            onClick = {
                                counterValue = if (counterValue == 999L) 1000L else 999L
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SprintSecondaryButton(
                            label = if (counterValue == null) "Restore Value" else "Set Missing (—)",
                            onClick = {
                                counterValue = if (counterValue == null) 8432L else null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        SprintSecondaryButton(
                            label = "Large (128,490)",
                            onClick = { counterValue = 128490L },
                            modifier = Modifier.weight(1f)
                        )
                        SprintSecondaryButton(
                            label = "Negative (−500)",
                            onClick = { counterValue = -500L },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // -------------------------------------------------------------
            // SECTION 2: SPRINT SHINY TEXT (EVENT-DRIVEN)
            // -------------------------------------------------------------
            SprintSectionHeader("2. SprintShinyText (Event-Driven)")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = "Specular light sweep is event-driven (1-2 sweeps) and rests at static color to preserve battery.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SprintShinyText(
                            text = "★ NEW ALL-TIME PERSONAL RECORD",
                            trigger = shimmerTrigger,
                            cycles = 2,
                            style = SprintTheme.typography.sectionHeading,
                            baseColor = colors.brandAccent,
                            shineColor = colors.textPrimary
                        )
                    }

                    SprintPrimaryButton(
                        label = "Trigger Specular Sheen (2 cycles)",
                        onClick = { shimmerTrigger = (shimmerTrigger ?: 0) + 1 },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // -------------------------------------------------------------
            // SECTION 3: SPRINT GLASS CARD & SHARED PRESS SCALE (0.985x)
            // -------------------------------------------------------------
            SprintSectionHeader("3. SprintGlassCard & Shared Press Scale (0.985x)")
            SprintGlassCard(
                hero = true,
                onClick = { cardClickCount++ }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    Text(
                        text = "FLOATING GLASS TACTILE PRESS",
                        style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                        color = colors.brandAccent
                    )
                    Text(
                        text = "Card clicks: $cardClickCount · Child clicks: $childButtonClickCount",
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Subtle 0.985x press depression with smooth spring release. Touch and drag vertically to verify smooth scrolling without gesture lock.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                    SprintSecondaryButton(
                        label = "Child Button Action",
                        onClick = { childButtonClickCount++ }
                    )
                }
            }

            // -------------------------------------------------------------
            // SECTION 4: SPRINT SPRING CHECK (WORKOUT SET LOGGER)
            // -------------------------------------------------------------
            SprintSectionHeader("4. SprintSpringCheck (Subtle Confirmation)")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                    Text(
                        text = "Subtle confirmation micro-scale (~1.04x) with Confirmation haptic on complete, gentle micro-depression on undo.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    // Set 1 Row
                    WorkoutSetRow(
                        setIndex = 1,
                        previous = "100 kg × 10",
                        weight = "100 kg",
                        reps = "10 reps",
                        completed = set1Completed,
                        onToggle = { set1Completed = it }
                    )

                    // Set 2 Row
                    WorkoutSetRow(
                        setIndex = 2,
                        previous = "100 kg × 8",
                        weight = "100 kg",
                        reps = "8 reps",
                        completed = set2Completed,
                        onToggle = { set2Completed = it }
                    )

                    // Set 3 Row
                    WorkoutSetRow(
                        setIndex = 3,
                        previous = "100 kg × 8",
                        weight = "102.5 kg",
                        reps = "6 reps",
                        completed = set3Completed,
                        onToggle = { set3Completed = it }
                    )
                }
            }

            // -------------------------------------------------------------
            // SECTION 5: SPRINT SLIDE COMMIT (ISOLATED PREVIEW)
            // -------------------------------------------------------------
            SprintSectionHeader("5. SprintSlideCommit (Isolated Preview)")
            SprintGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = "Draggable spring slider with commit threshold (0.82f). Isolated preview; production Finish Workout action is preserved.",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    SprintSlideCommit(
                        label = "Slide to Finish Workout",
                        onCommit = {
                            slideCommitMessage = "Workout finished at ${java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))}!"
                        }
                    )

                    if (slideCommitMessage.isNotEmpty()) {
                        Text(
                            text = "✓ $slideCommitMessage",
                            style = SprintTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                            color = colors.brandAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutSetRow(
    setIndex: Int,
    previous: String,
    weight: String,
    reps: String,
    completed: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = space.space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            Text(
                text = "SET $setIndex",
                style = SprintTheme.typography.supportingLabel,
                color = colors.textSecondary,
                modifier = Modifier.width(48.dp)
            )
            Column {
                Text(
                    text = "$weight · $reps",
                    style = SprintTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = if (completed) colors.textSecondary else colors.textPrimary
                )
                Text(
                    text = "Prev: $previous",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }

        SprintSpringCheck(
            checked = completed,
            onCheckedChange = onToggle,
            label = "Set $setIndex completion"
        )
    }
}
