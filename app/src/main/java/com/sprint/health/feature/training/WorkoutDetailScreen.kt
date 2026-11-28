package com.sprint.health.feature.training

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.data.workout.WorkoutExercise
import com.sprint.health.data.workout.WorkoutSession
import com.sprint.health.data.workout.WorkoutSet
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun WorkoutDetailScreen(
    workoutId: String,
    viewModel: WorkoutHistoryViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(workoutId) {
        viewModel.selectWorkout(workoutId)
    }

    val state by viewModel.uiState.collectAsState()
    val workout = state.selectedWorkout
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val bottomClearance = rememberBottomBarClearance()

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEditNotesDialog by remember { mutableStateOf(false) }
    var showEditTitleDialog by remember { mutableStateOf(false) }
    var editingSetTarget by remember { mutableStateOf<Pair<WorkoutExercise, WorkoutSet>?>(null) }
    var setEditErrorMessage by remember { mutableStateOf<String?>(null) }

    if (workout == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(space.screenHorizontalCompact)
                .padding(top = space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space16)
        ) {
            SprintIconButton(R.drawable.sprint_chevron_start, "Back", onBack)
            Text(stringResource(R.string.sprint_ui_workout_details_2a7b12), style = SprintTheme.typography.screenTitle, color = colors.textPrimary)
        }
        return
    }

    val minutes = workout.elapsedSeconds / 60
    val seconds = workout.elapsedSeconds % 60
    val durationText = "${minutes}m ${seconds}s"

    val completedSets = workout.exercises.flatMap { it.sets }.filter { it.isCompleted }
    val totalVolumeKg = completedSets.sumOf { (it.weightGrams ?: 0).toLong() * (it.reps ?: 0) } / 1000.0

    val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
    val dateText = workout.localDate.format(dateFormatter)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space12),
                modifier = Modifier.weight(1f)
            ) {
                SprintIconButton(
                    icon = R.drawable.sprint_chevron_start,
                    label = stringResource(R.string.sprint_ui_back_b52b36),
                    onClick = onBack
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showEditTitleDialog = true }
                ) {
                    Text(
                        text = dateText,
                        style = SprintTheme.typography.caption,
                        color = colors.textActionAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(
                            text = workout.title,
                            modifier = Modifier.semantics { heading() },
                            style = SprintTheme.typography.screenTitle,
                            color = colors.textPrimary,
                            maxLines = 3
                        )
                        Text(
                            text = "✎",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                }
            }
            SprintIconButton(
                icon = R.drawable.sprint_trash,
                label = stringResource(R.string.sprint_ui_delete_workout_6aa765),
                onClick = { showDeleteDialog = true }
            )
        }

        if (workout.exercises.isEmpty()) {
            Text(stringResource(R.string.sprint_ui_workout_details_unavailable_this_record__e13e2b),
                style = SprintTheme.typography.body, color = colors.textSecondary)
        }

        // Summary Hero Panel
        SprintGlassCard(hero = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space16)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.sprint_ui_duration_137000), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(durationText, style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.sprint_ui_completed_sets_5094bc), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(if (workout.exercises.isEmpty()) "—" else "${completedSets.size}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                }

                SprintDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.sprint_ui_exercises_4dc503), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(if (workout.exercises.isEmpty()) "—" else "${workout.exercises.size}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.sprint_ui_estimated_volume_bc1b22), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            if (totalVolumeKg > 0) "${String.format(Locale.US, "%.1f", totalVolumeKg)} kg" else "—",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textActionAccent
                        )
                    }
                }
            }
        }

        // Notes Panel
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_workout_notes_e4574a),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    SprintTextAction(stringResource(R.string.sprint_ui_edit_530164), onClick = { showEditNotesDialog = true })
                }
                Text(
                    text = if (!workout.notes.isNullOrBlank()) workout.notes else "No notes recorded for this workout.",
                    style = SprintTheme.typography.body,
                    color = if (!workout.notes.isNullOrBlank()) colors.textPrimary else colors.textSecondary
                )
            }
        }

        // Exercise Breakdown
        SprintSectionHeader(stringResource(R.string.sprint_ui_exercises_breakdown_tap_set_to_edit_381856))

        workout.exercises.forEachIndexed { index, exercise ->
            WorkoutDetailExerciseCard(
                exercise = exercise,
                index = index + 1,
                onSetClick = { setItem ->
                    setEditErrorMessage = null
                    editingSetTarget = Pair(exercise, setItem)
                }
            )
        }
    }

    // Delete Confirmation Dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.sprint_ui_delete_workout_c488d1), color = colors.textPrimary) },
            text = { Text(stringResource(R.string.sprint_ui_this_will_permanently_remove_this_comple_2c23d9), color = colors.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteWorkout(workout.id) {
                            onBack()
                        }
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_delete_f6fdbe), color = colors.statusError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.sprint_ui_cancel_77dfd2), color = colors.textPrimary)
                }
            },
            containerColor = colors.surface
        )
    }

    // Edit Title Dialog
    if (showEditTitleDialog) {
        var editedTitle by remember { mutableStateOf(workout.title) }
        AlertDialog(
            onDismissRequest = { showEditTitleDialog = false },
            title = { Text(stringResource(R.string.sprint_ui_edit_workout_title_6f7115), color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it },
                    label = { Text(stringResource(R.string.sprint_ui_title_768e0c)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.focus,
                        unfocusedBorderColor = colors.controlBorder
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editedTitle.isNotBlank()) {
                            viewModel.updateTitle(workout.id, editedTitle.trim())
                        }
                        showEditTitleDialog = false
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_save_efc007), color = colors.textActionAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditTitleDialog = false }) {
                    Text(stringResource(R.string.sprint_ui_cancel_77dfd2), color = colors.textSecondary)
                }
            },
            containerColor = colors.surface
        )
    }

    // Edit Notes Dialog
    if (showEditNotesDialog) {
        var editedNotes by remember { mutableStateOf(workout.notes ?: "") }
        AlertDialog(
            onDismissRequest = { showEditNotesDialog = false },
            title = { Text(stringResource(R.string.sprint_ui_edit_workout_notes_c25d63), color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = editedNotes,
                    onValueChange = { editedNotes = it },
                    label = { Text(stringResource(R.string.sprint_ui_notes_704400)) },
                    maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.focus,
                        unfocusedBorderColor = colors.controlBorder
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateNotes(workout.id, editedNotes.trim().takeIf { it.isNotBlank() })
                        showEditNotesDialog = false
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_save_efc007), color = colors.textActionAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNotesDialog = false }) {
                    Text(stringResource(R.string.sprint_ui_cancel_77dfd2), color = colors.textSecondary)
                }
            },
            containerColor = colors.surface
        )
    }

    // Edit Historical Set Dialog
    editingSetTarget?.let { (exercise, targetSet) ->
        val initialWeightStr = targetSet.weightGrams?.let { String.format(Locale.US, "%.1f", it / 1000.0) } ?: ""
        var weightInput by remember { mutableStateOf(initialWeightStr) }
        var repsInput by remember { mutableStateOf(targetSet.reps?.toString() ?: "") }
        var durationInput by remember { mutableStateOf(targetSet.durationSeconds?.toString() ?: "") }

        AlertDialog(
            onDismissRequest = { editingSetTarget = null },
            title = {
                Text("Edit Set ${targetSet.setNumber}", color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(
                        text = exercise.exerciseNameSnapshot,
                        style = SprintTheme.typography.caption,
                        color = colors.textActionAccent,
                        fontWeight = FontWeight.Bold
                    )

                    setEditErrorMessage?.let { err ->
                        Text(text = err, style = SprintTheme.typography.caption, color = colors.statusError)
                    }

                    OutlinedTextField(
                        value = weightInput,
                        onValueChange = { weightInput = it },
                        label = { Text(stringResource(R.string.sprint_ui_weight_kg_d24983)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.controlBorder
                        )
                    )

                    OutlinedTextField(
                        value = repsInput,
                        onValueChange = { repsInput = it },
                        label = { Text(stringResource(R.string.sprint_ui_reps_702045)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.controlBorder
                        )
                    )

                    if (targetSet.durationSeconds != null) {
                        OutlinedTextField(
                            value = durationInput,
                            onValueChange = { durationInput = it },
                            label = { Text(stringResource(R.string.sprint_ui_duration_seconds_09b44e)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.focus,
                                unfocusedBorderColor = colors.controlBorder
                            )
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Invariant: If weight input string is unmodified, preserve exact canonical grams (e.g. 74550 g)!
                        val finalWeightGrams = if (weightInput == initialWeightStr) {
                            targetSet.weightGrams
                        } else {
                            val parsedKg = weightInput.toDoubleOrNull()
                            if (parsedKg != null && parsedKg >= 0) (parsedKg * 1000.0).toInt() else null
                        }
                        val finalReps = repsInput.toIntOrNull()?.coerceAtLeast(0)
                        val finalDuration = durationInput.toIntOrNull()?.coerceAtLeast(0)

                        viewModel.updateSet(
                            workoutId = workout.id,
                            setId = targetSet.id,
                            weightGrams = finalWeightGrams,
                            reps = finalReps,
                            durationSeconds = finalDuration,
                            distanceMeters = targetSet.distanceMeters
                        ) { res ->
                            if (res.isSuccess) {
                                editingSetTarget = null
                            } else {
                                setEditErrorMessage = res.exceptionOrNull()?.message ?: "Update failed"
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_save_efc007), color = colors.textActionAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            viewModel.deleteSet(workout.id, targetSet.id) { res ->
                                if (res.isSuccess) {
                                    editingSetTarget = null
                                } else {
                                    setEditErrorMessage = res.exceptionOrNull()?.message ?: "Cannot delete set"
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.sprint_ui_delete_set_ec2675), color = colors.statusError)
                    }
                    TextButton(onClick = { editingSetTarget = null }) {
                        Text(stringResource(R.string.sprint_ui_cancel_77dfd2), color = colors.textSecondary)
                    }
                }
            },
            containerColor = colors.surface
        )
    }
}

@Composable
private fun WorkoutDetailExerciseCard(
    exercise: WorkoutExercise,
    index: Int,
    onSetClick: (WorkoutSet) -> Unit = {}
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val completed = exercise.sets.filter { it.isCompleted }

    SprintGlassCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$index. ${exercise.exerciseNameSnapshot}",
                    style = SprintTheme.typography.sectionHeading,
                    color = colors.textPrimary
                )
                Text(
                    text = "${completed.size} sets",
                    style = SprintTheme.typography.caption,
                    color = colors.textActionAccent,
                    fontWeight = FontWeight.Bold
                )
            }

            SprintDivider()

            completed.forEach { setItem ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(SprintTheme.shapes.controlSmall)
                        .clickable { onSetClick(setItem) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        Text(
                            text = "Set ${setItem.setNumber}",
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "✎",
                            style = SprintTheme.typography.caption,
                            color = colors.textActionAccent
                        )
                    }

                    val weightText = setItem.weightGrams?.let { "${String.format(Locale.US, "%.1f", it / 1000.0)} kg" }
                        ?: stringResource(if (exercise.measurementType == com.sprint.health.data.workout.WorkoutMeasurementType.BODYWEIGHT_REPS)
                            R.string.sprint_bodyweight else R.string.sprint_weight_not_recorded)
                    val repsText = setItem.reps?.let { pluralStringResource(R.plurals.sprint_repetition_count, it, it) }
                        ?: stringResource(R.string.sprint_reps_not_recorded)

                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(space.space4)) {
                    Text(
                        text = "$weightText × $repsText",
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(space.space8)) {
                        setItem.durationSeconds?.let { seconds ->
                            Text(pluralStringResource(R.plurals.sprint_recorded_seconds, seconds, seconds),
                                style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }
                        setItem.distanceMeters?.let { meters ->
                            Text(stringResource(R.string.sprint_recorded_meters, meters),
                                style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }
                        setItem.rpe?.let { effort ->
                            Text(stringResource(R.string.sprint_effort, effort.toString()),
                                style = SprintTheme.typography.caption, color = colors.textSecondary)
                        }
                    }
                    }
                }
            }
        }
    }
}
