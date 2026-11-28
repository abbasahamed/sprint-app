package com.sprint.health.feature.training

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.data.workout.CustomWorkoutRoutine
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Experience 3.0 — Training Hub Screen.
 *
 * Implements the Apple Studio Editorial design system:
 * - Editorial header with circular floating glass navigation buttons (History and Profile)
 * - Elevated weekly training target card with category recovery pill
 * - Active session banner with live workout timer in Barlow Condensed
 * - Floating Glass workout routine carousel (Curated & Custom)
 * - Seamless search field and muscle group category filter strip
 * - Floating Glass exercise catalog cards with elevated circular training glyphs
 */
@Composable
fun TrainingScreen(
    viewModel: TrainingViewModel,
    onNavigateToExercise: (String) -> Unit,
    onNavigateToRoutine: (String) -> Unit,
    onStartWorkout: (WorkoutRoutine) -> Unit,
    onProfileClick: () -> Unit,
    onNavigateToHistory: () -> Unit = {},
    onCreateRoutine: () -> Unit = {},
    onEditCustomRoutine: (CustomWorkoutRoutine) -> Unit = {},
    onStartEmptyWorkout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val focusManager = LocalFocusManager.current
    val bottomClearance = rememberBottomBarClearance()

    var selectedRoutineTab by remember { mutableIntStateOf(0) } // 0 = Curated, 1 = My Routines

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = space.screenHorizontalCompact),
        contentPadding = PaddingValues(top = space.space16, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space20)
    ) {
        // 1. Editorial Header with History and Profile icons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sprint_ui_your_training_a1e9b4),
                        style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary
                    )
                    Spacer(Modifier.height(space.space4))
                    Text(
                        text = stringResource(R.string.sprint_ui_training_b6fe7f),
                        modifier = Modifier.semantics { heading() },
                        style = SprintTheme.typography.screenTitle,
                        color = colors.textPrimary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    // Circular Floating Glass Workout History Button
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(1.dp, colors.divider, CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.sprint_ui_workout_history_4c8473),
                                onClick = onNavigateToHistory
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(
                            icon = R.drawable.sprint_time,
                            tint = colors.textPrimary,
                            size = 20.dp
                        )
                    }

                    // Circular Floating Glass Profile Button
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
            }
        }

        // Active session banner if running (persistent or legacy)
        val activePersistent = state.activeWorkoutSession
        val activeLegacy = state.activeSession

        if (activePersistent != null) {
            item {
                SprintGlassCard(
                    onClick = { onStartEmptyWorkout() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(space.space16),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(space.space16)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.brandAccent.copy(alpha = 0.15f))
                                .border(1.dp, colors.brandAccent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SprintIcon(
                                icon = R.drawable.sprint_play,
                                tint = colors.brandAccent,
                                size = 20.dp
                            )
                        }

                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.sprint_ui_active_workout_in_progress_d92382),
                                style = SprintTheme.typography.badge,
                                color = colors.brandAccent
                            )
                            Text(
                                activePersistent.title,
                                style = SprintTheme.typography.cardTitle,
                                color = colors.textPrimary
                            )
                            val completedCount = activePersistent.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
                            Text(
                                "${activePersistent.elapsedSeconds / 60}m ${activePersistent.elapsedSeconds % 60}s · ${pluralStringResource(R.plurals.sprint_exercises, activePersistent.exercises.size, activePersistent.exercises.size)} · ${pluralStringResource(R.plurals.sprint_completed_sets, completedCount, completedCount)}",
                                style = SprintTheme.typography.body,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        } else if (activeLegacy != null) {
            item {
                SprintGlassCard(
                    onClick = { onStartWorkout(activeLegacy.routine) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(space.space16),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(space.space16)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.brandAccent.copy(alpha = 0.15f))
                                .border(1.dp, colors.brandAccent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SprintIcon(
                                icon = R.drawable.sprint_play,
                                tint = colors.brandAccent,
                                size = 20.dp
                            )
                        }

                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.sprint_ui_active_workout_in_progress_d92382),
                                style = SprintTheme.typography.badge,
                                color = colors.brandAccent
                            )
                            Text(
                                activeLegacy.routine.name,
                                style = SprintTheme.typography.cardTitle,
                                color = colors.textPrimary
                            )
                            Text(
                                "${activeLegacy.elapsedSeconds / 60}m ${activeLegacy.elapsedSeconds % 60}s · Exercise ${activeLegacy.currentExerciseIndex + 1}/${activeLegacy.routine.exercises.size}",
                                style = SprintTheme.typography.body,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // Weekly Workout Goal Target Card
        if (state.weeklyGoalSummary != null) {
            item {
                SprintGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sprint_ui_weekly_training_target_c9c0f4),
                                style = SprintTheme.typography.badge,
                                color = colors.textActionAccent
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = state.weeklyGoalSummary ?: "",
                                style = SprintTheme.typography.componentTitle,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }

                        val target = state.weeklyWorkoutTarget ?: 1
                        val completed = state.weeklyCompletedWorkouts
                        val isAchieved = completed >= target
                        Box(
                            modifier = Modifier
                                .clip(SprintTheme.shapes.pill)
                                .background(if (isAchieved) colors.categoryRecovery.copy(alpha = 0.2f) else colors.surfaceElevated)
                                .border(1.dp, if (isAchieved) colors.categoryRecovery.copy(alpha = 0.4f) else colors.divider, SprintTheme.shapes.pill)
                                .padding(horizontal = space.space12, vertical = space.space4)
                        ) {
                            Text(
                                text = if (isAchieved) "TARGET MET" else "$completed / $target",
                                style = SprintTheme.typography.badge,
                                color = if (isAchieved) colors.categoryRecovery else colors.textPrimary
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions Row (Start Quick Workout & Create Routine)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                SprintSecondaryButton(
                    label = stringResource(R.string.sprint_ui_quick_workout_5d6314),
                    icon = R.drawable.sprint_play,
                    onClick = {
                        viewModel.startEmptyWorkout("Quick Workout")
                        onStartEmptyWorkout()
                    },
                    modifier = Modifier.weight(1f)
                )
                SprintSecondaryButton(
                    label = stringResource(R.string.sprint_ui_create_routine_338b31),
                    icon = R.drawable.sprint_plus,
                    onClick = onCreateRoutine,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 2. Workout Routines Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                SprintSectionHeader(stringResource(R.string.sprint_ui_workout_routines_deff51))

                SprintSegmentedControl(
                    labels = listOf(stringResource(R.string.sprint_curated), stringResource(R.string.sprint_my_routines, state.customRoutines.size)),
                    selectedIndex = selectedRoutineTab,
                    onSelect = { selectedRoutineTab = it }
                )

                if (selectedRoutineTab == 0) {
                    // Curated Routines Carousel
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(space.space12),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(state.routines) { routine ->
                            RoutineCard(
                                routine = routine,
                                onClick = { onNavigateToRoutine(routine.id) }
                            )
                        }
                    }
                } else {
                    // Custom Routines
                    if (state.customRoutines.isEmpty()) {
                        SprintGlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = space.space20, horizontal = space.space16),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(space.space8)
                            ) {
                                Text(
                                    stringResource(R.string.sprint_ui_no_custom_routines_yet_64116e),
                                    style = SprintTheme.typography.cardTitle,
                                    color = colors.textPrimary
                                )
                                Text(
                                    stringResource(R.string.sprint_ui_build_your_own_structured_routines_with__584364),
                                    style = SprintTheme.typography.body,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(space.space4))
                                SprintSecondaryButton(stringResource(R.string.sprint_ui_create_routine_338b31), onCreateRoutine)
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(space.space12),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(state.customRoutines) { customRoutine ->
                                CustomRoutineCard(
                                    routine = customRoutine,
                                    onClick = {
                                        viewModel.startCustomRoutineWorkout(customRoutine)
                                        onStartEmptyWorkout()
                                    },
                                    onEdit = {
                                        onEditCustomRoutine(customRoutine)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Exercise Library Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                SprintSectionHeader(stringResource(R.string.sprint_ui_exercise_library_753d3f))

                // Modern Search Field with Hairline Glass Styling
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            stringResource(R.string.sprint_ui_search_exercises_19b5cc),
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary
                        )
                    },
                    singleLine = true,
                    leadingIcon = {
                        SprintIcon(
                            icon = R.drawable.sprint_search,
                            tint = colors.textSecondary,
                            size = 18.dp
                        )
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = viewModel::clearSearch) {
                                SprintIcon(
                                    icon = R.drawable.sprint_close,
                                    tint = colors.textSecondary,
                                    size = 18.dp
                                )
                            }
                        }
                    },
                    shape = SprintTheme.shapes.button,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.brandAccent,
                        unfocusedBorderColor = colors.divider,
                        cursorColor = colors.brandAccent,
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface
                    )
                )

                // Horizontally Scrollable Muscle-Group Category Filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    MuscleGroup.entries.forEach { group ->
                        val selected = group == state.selectedMuscle
                        val background = if (selected) colors.selectedSurface else colors.surface
                        val textColor = if (selected) colors.textActionAccent else colors.textSecondary
                        val borderColor = if (selected) colors.brandAccent.copy(alpha = 0.5f) else colors.divider

                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(SprintTheme.shapes.pill)
                                .background(background)
                                .border(1.dp, borderColor, SprintTheme.shapes.pill)
                                .clickable { viewModel.selectMuscle(group) }
                                .padding(horizontal = space.space16, vertical = space.space8),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = group.displayName,
                                style = SprintTheme.typography.button,
                                color = textColor,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 4. Filtered Exercise Cards List
        if (state.filteredExercises.isEmpty()) {
            item {
                SprintGlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = space.space32, horizontal = space.space16),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        Text(
                            text = stringResource(R.string.sprint_ui_no_matching_exercises_8ba56d),
                            style = SprintTheme.typography.cardTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_try_a_different_search_term_or_muscle_gr_382420),
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(state.filteredExercises) { exercise ->
                ExerciseRowCard(
                    exercise = exercise,
                    onClick = { onNavigateToExercise(exercise.id) }
                )
            }
        }
    }
}

/**
 * Floating Glass Workout Routine Card in the horizontal carousel.
 */
@Composable
private fun RoutineCard(
    routine: WorkoutRoutine,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(
        onClick = onClick,
        modifier = modifier.width(if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 300.dp else 230.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalArrangement = Arrangement.spacedBy(space.space4)
            ) {
                Box(
                    modifier = Modifier
                        .clip(SprintTheme.shapes.pill)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.divider, SprintTheme.shapes.pill)
                        .padding(horizontal = space.space8, vertical = 2.dp)
                ) {
                    Text(
                        text = "${routine.estimatedMinutes} min",
                        style = SprintTheme.typography.badge,
                        color = colors.textActionAccent
                    )
                }
                Text(
                    text = pluralStringResource(R.plurals.sprint_exercises, routine.exercises.size, routine.exercises.size),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }

            Text(
                text = routine.name,
                style = SprintTheme.typography.cardTitle,
                color = colors.textPrimary,
                maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = routine.targetMuscles.joinToString { it.displayName },
                style = SprintTheme.typography.caption,
                color = colors.textSecondary,
                maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Floating Glass Custom Routine Card.
 */
@Composable
private fun CustomRoutineCard(
    routine: CustomWorkoutRoutine,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(
        onClick = onClick,
        modifier = modifier.width(if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 300.dp else 230.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .clip(SprintTheme.shapes.pill)
                        .background(colors.selectedSurface)
                        .border(1.dp, colors.brandAccent.copy(alpha = 0.5f), SprintTheme.shapes.pill)
                        .padding(horizontal = space.space8, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_custom_081ae3),
                        style = SprintTheme.typography.badge,
                        color = colors.textActionAccent
                    )
                }
                SprintTextAction(stringResource(R.string.sprint_ui_edit_530164), onClick = onEdit)
            }

            Text(
                text = routine.name,
                style = SprintTheme.typography.cardTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (routine.targetMuscles.isNotEmpty()) routine.targetMuscles.joinToString { it.displayName } else "Custom training",
                style = SprintTheme.typography.caption,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Floating Glass Exercise Row Card with elevated circular container.
 */
@Composable
private fun ExerciseRowCard(
    exercise: Exercise,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                // Elevated circular training icon container
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.divider, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SprintIcon(
                        icon = R.drawable.sprint_training,
                        tint = colors.brandAccent,
                        size = 18.dp
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(space.space4),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = exercise.primaryMuscle.displayName,
                            style = SprintTheme.typography.badge,
                            color = colors.textActionAccent
                        )
                        Text(
                            text = "·",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                        Text(
                            text = exercise.difficulty.displayName,
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = exercise.name,
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = exercise.equipment,
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }
            SprintIcon(
                icon = R.drawable.sprint_chevron_end,
                tint = colors.textSecondary,
                size = 16.dp
            )
        }
    }
}
