package com.sprint.health.feature.training

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.sprint.health.R
import com.sprint.health.data.workout.ExerciseHistoryRecord
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun ExerciseDetailsScreen(
    exerciseId: String,
    onBack: () -> Unit,
    onStartExercise: (Exercise) -> Unit,
    progressionViewModel: ExerciseProgressionViewModel? = null,
    modifier: Modifier = Modifier
) {
    val exercise = ExerciseCatalog.getById(exerciseId)
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val scrollState = rememberScrollState()

    if (progressionViewModel != null && exercise != null) {
        LaunchedEffect(exerciseId) {
            progressionViewModel.loadProgression(exercise.id, exercise.name)
        }
    }
    val progressionState = progressionViewModel?.uiState?.collectAsState()?.value

    if (exercise == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(space.screenHorizontalCompact)
                .padding(top = space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space16)
        ) {
            SprintIconButton(R.drawable.sprint_chevron_start, "Back", onBack)
            Text(stringResource(R.string.sprint_ui_exercise_not_found_b6ff1b), style = SprintTheme.typography.screenTitle, color = colors.textPrimary)
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = com.sprint.health.ui.components.rememberBottomBarClearance()),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        // Back navigation & Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_back_b52b36),
                onClick = onBack
            )
            Text(
                text = exercise.name,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = SprintTheme.typography.screenTitle,
                color = colors.textPrimary,
                maxLines = 2
            )
        }

        // Tags wrap as whole pills instead of squeezing the final label.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            Box(
                modifier = Modifier
                    .clip(SprintTheme.shapes.pill)
                    .background(colors.surfaceElevated)
                    .padding(horizontal = space.space12, vertical = space.space4)
            ) {
                Text(
                    text = exercise.primaryMuscle.displayName,
                    style = SprintTheme.typography.caption,
                    color = colors.textActionAccent,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .clip(SprintTheme.shapes.pill)
                    .background(colors.surfaceElevated)
                    .padding(horizontal = space.space12, vertical = space.space4)
            ) {
                Text(
                    text = exercise.difficulty.displayName,
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(SprintTheme.shapes.pill)
                    .background(colors.surfaceElevated)
                    .padding(horizontal = space.space12, vertical = space.space4)
            ) {
                Text(
                    text = exercise.category.displayName,
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }

        // Description Card
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_equipment_focus_863bf4),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Equipment: ${exercise.equipment}",
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
                if (exercise.secondaryMuscles.isNotEmpty()) {
                    Text(
                        text = "Secondary: ${exercise.secondaryMuscles.joinToString { it.displayName }}",
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
                SprintDivider()
                Text(
                    text = exercise.description,
                    style = SprintTheme.typography.body,
                    color = colors.textPrimary
                )
            }
        }

        // Personal Records & Progression Card
        val progression = progressionState?.progression
        if (progression != null) {
            SprintGlassCard(hero = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_personal_records_progression_8a285e),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.sprint_ui_heaviest_4bc8aa), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            val maxWt = progression.heaviestWeightGrams?.let { "${String.format(Locale.US, "%.1f", it / 1000.0)} kg" } ?: "—"
                            Text(maxWt, style = SprintTheme.typography.secondaryMetric, color = colors.textActionAccent)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.sprint_ui_max_reps_95460e), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            val maxReps = progression.maxReps?.let { "$it reps" } ?: "—"
                            Text(maxReps, style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.sprint_ui_est_1rm_389b63), style = SprintTheme.typography.caption, color = colors.textSecondary)
                            val est1RM = progressionState.estimated1RMKg?.let { "${String.format(Locale.US, "%.1f", it)} kg" } ?: "—"
                            Text(est1RM, style = SprintTheme.typography.secondaryMetric, color = colors.textActionAccent)
                        }
                    }

                    if (progression.totalCompletedSets > 0) {
                        SprintDivider()
                        Text(
                            text = "${progression.totalCompletedSets} total logged sets across ${progression.history.size} workout sessions",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Progression Chart
            if (progression.history.isNotEmpty()) {
                SprintGlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        Text(
                            text = stringResource(R.string.sprint_ui_strength_progression_3af0bf),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_heaviest_weight_logged_per_session_46de6f),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                        ExerciseProgressionChart(history = progression.history)
                    }
                }

                // Recent Workout History Feed
                SprintGlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        Text(
                            text = stringResource(R.string.sprint_ui_recent_workout_history_c86418),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        SprintDivider()
                        progression.history.take(5).forEach { record ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = space.space4),
                                verticalArrangement = Arrangement.spacedBy(space.space4)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = record.workoutTitle,
                                        style = SprintTheme.typography.body,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    val dateFmt = record.date.format(DateTimeFormatter.ofPattern("MMM d"))
                                    Text(
                                        text = dateFmt,
                                        style = SprintTheme.typography.caption,
                                        color = colors.textActionAccent
                                    )
                                }
                                val setsSummary = record.sets.joinToString("  •  ") { s ->
                                    val w = s.weightGrams?.let { "${String.format(Locale.US, "%.1f", it / 1000.0)}kg" } ?: "BW"
                                    "$w × ${s.reps ?: 0}"
                                }
                                Text(
                                    text = setsSummary,
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                SprintGlassCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(
                            text = stringResource(R.string.sprint_ui_workout_history_7f1574),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_no_workouts_logged_yet_with_this_exercis_f6a14f),
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        // Setup Card
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_setup_cdd7bb),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = exercise.setup,
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            }
        }

        // Step-by-Step Execution
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_step_by_step_execution_5248b6),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                exercise.executionSteps.forEachIndexed { index, step ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(space.space12),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = SprintTheme.typography.caption,
                                color = colors.textActionAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = step,
                            style = SprintTheme.typography.body,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Technique Cues
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_key_technique_cues_16140d),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                exercise.techniqueCues.forEach { cue ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(space.space8),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(stringResource(R.string.sprint_ui__ecf727), color = colors.textActionAccent, fontWeight = FontWeight.Bold)
                        Text(cue, style = SprintTheme.typography.body, color = colors.textSecondary)
                    }
                }
            }
        }

        // Common Mistakes
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_common_mistakes_to_avoid_920466),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.statusError,
                    fontWeight = FontWeight.SemiBold
                )
                exercise.commonMistakes.forEach { mistake ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(space.space8),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(stringResource(R.string.sprint_ui__67fba2), color = colors.statusError, fontWeight = FontWeight.Bold)
                        Text(mistake, style = SprintTheme.typography.body, color = colors.textSecondary)
                    }
                }
            }
        }

        // Precautions
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_safety_precautions_71a6c3),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                exercise.precautions.forEach { precaution ->
                    Text(precaution, style = SprintTheme.typography.body, color = colors.textSecondary)
                }
            }
        }

        // Starter Programming Guidance
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_suggested_programming_6db1f0),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${exercise.defaultSets} sets of ${exercise.defaultRepsOrDuration} (${exercise.defaultRestSeconds}s rest)",
                    style = SprintTheme.typography.body,
                    color = colors.textActionAccent,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.sprint_ui_general_recommendation_adjust_volume_and_0271b8),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }

        // Start Exercise Action
        SprintPrimaryButton(
            label = stringResource(R.string.sprint_ui_start_exercise_b0816f),
            onClick = { onStartExercise(exercise) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ExerciseProgressionChart(
    history: List<ExerciseHistoryRecord>,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    // Take up to 7 most recent records in chronological order (left to right)
    val records = history.take(7).reversed()
    val maxWeightGrams = records.mapNotNull { it.maxWeightGrams }.maxOrNull()?.coerceAtLeast(1000) ?: 1000
    val maxWeightKg = maxWeightGrams / 1000.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = space.space8)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barWidth = 28.dp.toPx()
                val totalBars = records.size
                if (totalBars == 0) return@Canvas

                val availableWidth = size.width
                val spacing = if (totalBars > 1) {
                    (availableWidth - (barWidth * totalBars)) / (totalBars - 1)
                } else {
                    0f
                }
                val chartHeight = size.height

                records.forEachIndexed { index, record ->
                    val x = if (totalBars > 1) {
                        index * (barWidth + spacing)
                    } else {
                        (availableWidth - barWidth) / 2f
                    }

                    // Background track
                    drawRoundRect(
                        color = colors.surfaceElevated,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )

                    // Data bar
                    val weightKg = (record.maxWeightGrams ?: 0) / 1000.0
                    val fraction = if (maxWeightKg > 0.0) (weightKg / maxWeightKg).toFloat().coerceIn(0.08f, 1f) else 0.08f
                    val filledHeight = chartHeight * fraction
                    val barTop = chartHeight - filledHeight

                    drawRoundRect(
                        color = colors.brandAccent,
                        topLeft = Offset(x, barTop),
                        size = Size(barWidth, filledHeight),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
            }
        }

        // Date labels row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = space.space4),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            records.forEach { record ->
                val dateStr = record.date.format(DateTimeFormatter.ofPattern("M/d"))
                Text(
                    text = dateStr,
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }
    }
}
