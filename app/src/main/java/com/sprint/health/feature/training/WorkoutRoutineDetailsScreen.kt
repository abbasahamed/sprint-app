package com.sprint.health.feature.training

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun WorkoutRoutineDetailsScreen(
    routineId: String,
    onBack: () -> Unit,
    onStartWorkout: (WorkoutRoutine) -> Unit,
    onSelectExercise: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val routine = WorkoutRoutines.getById(routineId)
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val scrollState = rememberScrollState()

    if (routine == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(space.screenHorizontalCompact)
                .padding(top = space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space16)
        ) {
            SprintIconButton(R.drawable.sprint_chevron_start, "Back", onBack)
            Text(stringResource(R.string.sprint_ui_routine_not_found_c7bfc6), style = SprintTheme.typography.screenTitle, color = colors.textPrimary)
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
                text = routine.name,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = SprintTheme.typography.screenTitle,
                color = colors.textPrimary,
                maxLines = 2
            )
        }

        // Summary tags
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(SprintTheme.shapes.pill)
                    .background(colors.surfaceElevated)
                    .padding(horizontal = space.space12, vertical = space.space4)
            ) {
                Text(
                    text = "${routine.estimatedMinutes} min",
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
                    text = routine.difficulty.displayName,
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
                    text = "${routine.exercises.size} exercises",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }

        // Overview panel
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_routine_overview_c6e40c),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = routine.description,
                    style = SprintTheme.typography.body,
                    color = colors.textPrimary
                )
                SprintDivider()
                Text(
                    text = "Equipment: ${routine.equipment}",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Text(
                    text = "Muscles: ${routine.targetMuscles.joinToString { it.displayName }}",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }
        }

        // Exercises ordered list
        SprintSectionHeader("Exercises in this routine (${routine.exercises.size})")
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            routine.exercises.forEachIndexed { index, config ->
                val exercise = ExerciseCatalog.getById(config.exerciseId)
                if (exercise != null) {
                    SprintGlassCard(
                        onClick = { onSelectExercise(exercise.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(space.space12)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(SprintTheme.shapes.pill)
                                    .background(colors.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textActionAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.space4)) {
                                Text(
                                    text = exercise.name,
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${config.targetSets} sets × ${config.targetRepsOrDuration} · ${config.restSeconds}s rest",
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                            }
                            SprintIcon(
                                icon = R.drawable.sprint_chevron_end,
                                tint = colors.textSecondary,
                                size = 18.dp
                            )
                        }
                    }
                }
            }
        }

        // Primary Action
        SprintPrimaryButton(
            label = stringResource(R.string.sprint_ui_start_workout_d1072d),
            onClick = { onStartWorkout(routine) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
