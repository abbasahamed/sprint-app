package com.sprint.health.feature.training

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRoutineScreen(
    viewModel: CustomRoutineViewModel,
    onBack: () -> Unit,
    onRoutineSaved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val bottomClearance = rememberBottomBarClearance()
    val haptic = com.sprint.health.ui.theme.rememberSprintHaptic()

    var showExercisePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                SprintIconButton(R.drawable.sprint_chevron_start, stringResource(R.string.sprint_ui_back_b52b36), onBack)
                Text(
                    text = stringResource(if (state.editingRoutineId != null) R.string.sprint_edit_routine else R.string.sprint_new_routine),
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = SprintTheme.typography.screenTitle, color = colors.textPrimary
                )
            }
            SprintPrimaryButton(
                label = stringResource(if (state.editingRoutineId != null) R.string.sprint_update_routine else R.string.sprint_save_routine),
                onClick = { viewModel.saveRoutine(onSuccess = onRoutineSaved) }, modifier = Modifier.fillMaxWidth()
            )
        }

        // Error Banner
        state.errorMessage?.let { err ->
            SprintGlassCard {
                Text(
                    text = err,
                    style = SprintTheme.typography.body,
                    color = colors.statusError,
                    modifier = Modifier.padding(vertical = space.space4)
                )
            }
        }

        // Routine Name Field
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_routine_name_aae86a),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::setName,
                    placeholder = { Text(stringResource(R.string.sprint_ui_e_g_upper_body_strength_legs_core_4817bc)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.focus,
                        unfocusedBorderColor = colors.controlBorder,
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface
                    )
                )

                Text(
                    text = stringResource(R.string.sprint_ui_description_optional_388de6),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = state.description,
                    onValueChange = viewModel::setDescription,
                    placeholder = { Text(stringResource(R.string.sprint_ui_e_g_focus_on_progressive_overload_and_st_2e47b3)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.focus,
                        unfocusedBorderColor = colors.controlBorder,
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface
                    )
                )
            }
        }

        // Target Muscles
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    text = stringResource(R.string.sprint_ui_target_muscle_groups_50089d),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    MuscleGroup.entries.filterNot { it == MuscleGroup.All }.forEach { muscle ->
                        val isSelected = state.targetMuscles.contains(muscle)
                        Surface(
                            shape = SprintTheme.shapes.pill,
                            color = if (isSelected) colors.selectedSurface else colors.surfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) colors.brandAccent else Color.Transparent),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clickable { viewModel.toggleMuscle(muscle) }
                        ) {
                            Box(Modifier.padding(horizontal = space.space12, vertical = space.space4)) {
                                Text(
                                    muscle.displayName,
                                    style = SprintTheme.typography.caption,
                                    color = if (isSelected) colors.textActionAccent else colors.textSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }

        // Exercises Section
        SprintSectionHeader("Exercises (${state.exercises.size})")

        if (state.exercises.isEmpty()) {
            SprintGlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = space.space16),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        stringResource(R.string.sprint_ui_no_exercises_added_yet_0356a3),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_add_exercises_to_structure_your_custom_t_1b3543),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            state.exercises.forEachIndexed { index, draftExercise ->
                key(draftExercise.editorKey) {
                DraftExerciseCard(
                    draft = draftExercise,
                    index = index,
                    onUpdate = { sets, reps, rest ->
                        viewModel.updateExercise(index, sets, reps, rest)
                    },
                    onRemove = { viewModel.removeExercise(index) },
                    canMoveUp = index > 0,
                    canMoveDown = index < state.exercises.lastIndex,
                    onMove = { delta ->
                        viewModel.moveExercise(index, index + delta)
                        haptic(com.sprint.health.ui.theme.SprintHaptic.Selection)
                    }
                )
                }
            }
        }

        // Add Exercise CTA
        SprintSecondaryButton(
            label = stringResource(R.string.sprint_ui_add_exercise_3ca502),
            icon = R.drawable.sprint_plus,
            onClick = { showExercisePicker = true },
            modifier = Modifier.fillMaxWidth()
        )
    }

    // Exercise Picker Sheet
    if (showExercisePicker) {
        RoutineExercisePickerBottomSheet(
            onDismiss = { showExercisePicker = false },
            onSelectExercise = { exercise ->
                viewModel.addExercise(exercise)
                showExercisePicker = false
            }
        )
    }
}

@Composable
private fun DraftExerciseCard(
    draft: DraftExerciseItem,
    index: Int,
    onUpdate: (Int, String, Int) -> Unit,
    onRemove: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    val fieldMinimumWidth = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 220.dp else 120.dp
    var setsText by remember(draft.targetSets) { mutableStateOf(draft.targetSets.toString()) }
    var repsText by remember(draft.targetReps) { mutableStateOf(draft.targetReps) }
    var restText by remember(draft.restSeconds) { mutableStateOf(draft.restSeconds.toString()) }

    SprintGlassCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${index + 1}. ${draft.exercise.name}",
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${draft.exercise.primaryMuscle.displayName} · ${draft.exercise.equipment}",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
                SprintIconButton(
                    icon = R.drawable.sprint_trash,
                    label = stringResource(R.string.sprint_ui_remove_e96390),
                    onClick = onRemove
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SprintTextAction(stringResource(R.string.sprint_move_up), { onMove(-1) }, enabled = canMoveUp)
                SprintTextAction(stringResource(R.string.sprint_move_down), { onMove(1) }, enabled = canMoveDown)
            }

            SprintDivider()

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                OutlinedTextField(
                    value = setsText,
                    onValueChange = { newVal ->
                        val digits = newVal.filter(Char::isDigit)
                        setsText = digits
                        val sets = digits.toIntOrNull() ?: draft.targetSets
                        onUpdate(sets, repsText, draft.restSeconds)
                    },
                    label = { Text(stringResource(R.string.sprint_ui_sets_2ab262)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.widthIn(min = fieldMinimumWidth).weight(1f)
                )

                OutlinedTextField(
                    value = repsText,
                    onValueChange = { newVal ->
                        repsText = newVal
                        onUpdate(draft.targetSets, newVal, draft.restSeconds)
                    },
                    label = { Text(stringResource(R.string.sprint_ui_target_reps_b17328)) },
                    singleLine = true,
                    modifier = Modifier.widthIn(min = fieldMinimumWidth).weight(1f)
                )

                OutlinedTextField(
                    value = restText,
                    onValueChange = { newVal ->
                        val digits = newVal.filter(Char::isDigit)
                        restText = digits
                        val rest = digits.toIntOrNull() ?: draft.restSeconds
                        onUpdate(draft.targetSets, repsText, rest)
                    },
                    label = { Text(stringResource(R.string.sprint_ui_rest_s_94e22e)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.2f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineExercisePickerBottomSheet(
    onDismiss: () -> Unit,
    onSelectExercise: (Exercise) -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    var query by remember { mutableStateOf("") }
    var selectedMuscle by remember { mutableStateOf(MuscleGroup.All) }

    val filtered = remember(query, selectedMuscle) {
        ExerciseCatalog.filter(selectedMuscle, query)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.divider) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = space.screenHorizontalCompact)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            Text(stringResource(R.string.sprint_ui_select_exercise_cd75a4), style = SprintTheme.typography.sectionHeading, color = colors.textPrimary)

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.sprint_ui_search_catalog_d12871)) },
                singleLine = true,
                leadingIcon = {
                    SprintIcon(R.drawable.sprint_search, tint = colors.textSecondary, size = 18.dp)
                },
                shape = SprintTheme.shapes.button
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                MuscleGroup.entries.forEach { muscle ->
                    val isSel = muscle == selectedMuscle
                    Surface(
                        shape = SprintTheme.shapes.pill,
                        color = if (isSel) colors.selectedSurface else colors.surfaceElevated,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) colors.brandAccent else Color.Transparent),
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .clickable { selectedMuscle = muscle }
                    ) {
                        Box(Modifier.padding(horizontal = space.space12, vertical = space.space4)) {
                            Text(
                                muscle.displayName,
                                style = SprintTheme.typography.caption,
                                color = if (isSel) colors.textActionAccent else colors.textSecondary,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                items(filtered) { exercise ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SprintTheme.shapes.controlSmall)
                            .clickable { onSelectExercise(exercise) },
                        color = colors.surfaceElevated
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(space.space12),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                                Text("${exercise.primaryMuscle.displayName} · ${exercise.equipment}", style = SprintTheme.typography.caption, color = colors.textSecondary)
                            }
                            SprintIcon(R.drawable.sprint_plus, tint = colors.brandAccent, size = 20.dp)
                        }
                    }
                }
            }
        }
    }
}
