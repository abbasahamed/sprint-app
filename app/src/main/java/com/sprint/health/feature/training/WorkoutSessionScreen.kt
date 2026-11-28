package com.sprint.health.feature.training

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import com.sprint.health.ui.theme.rememberSprintHaptic
import com.sprint.health.ui.theme.SprintHaptic
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import java.util.Locale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.workout.PreviousSetPerformance
import com.sprint.health.data.workout.WeightUnitConverter
import com.sprint.health.data.workout.WorkoutExercise
import com.sprint.health.data.workout.WorkoutMeasurementType
import com.sprint.health.data.workout.WorkoutSession
import com.sprint.health.data.workout.WorkoutSet
import com.sprint.health.data.workout.WorkoutStatus
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutSessionScreen(
    viewModel: TrainingViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val persistentSession = state.activeWorkoutSession
    val legacySession = state.activeSession
    val summary = state.lastSummary
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    var showDiscardDialog by remember { mutableStateOf(false) }
    var showFinishWarningDialog by remember { mutableStateOf(false) }
    var showAddExerciseSheet by remember { mutableStateOf(false) }
    var finishErrorMessage by remember { mutableStateOf<String?>(null) }

    // Summary View
    if (summary != null) {
        WorkoutSummaryView(
            summary = summary,
            weightUnit = state.weightUnit,
            notesText = state.summaryNotesDraft,
            onSaveNotes = viewModel::editSummaryNotes,
            onDone = {
                viewModel.dismissSummary()
                onBack()
            }
        )
        return
    }

    // No active workout state
    if (persistentSession == null && legacySession == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(space.screenHorizontalCompact)
                .padding(top = space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space16)
        ) {
            SprintIconButton(R.drawable.sprint_chevron_start, "Back", onBack)
            Text(stringResource(R.string.sprint_ui_no_active_workout_ceb618), style = SprintTheme.typography.screenTitle, color = colors.textPrimary)
            SprintSecondaryButton(stringResource(R.string.sprint_ui_back_to_training_2f277a), onBack)
        }
        return
    }

    // If persistent session is available, use modern persistent HUD
    if (persistentSession != null) {
        val isPaused = persistentSession.status == WorkoutStatus.PAUSED
        val currentElapsed = persistentSession.liveElapsedSeconds(System.currentTimeMillis())
        val elapsedMinutes = currentElapsed / 60
        val elapsedSecondsRemainder = currentElapsed % 60
        val timerFormatted = String.format(Locale.US, "%02d:%02d", elapsedMinutes, elapsedSecondsRemainder)
        val bottomClearance = rememberBottomBarClearance()

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.screenHorizontalCompact)
                .padding(top = space.space12, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(space.space16)
        ) {
            // 1. Top HUD Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SprintIconButton(
                    icon = R.drawable.sprint_close,
                    label = stringResource(R.string.sprint_ui_discard_workout_76e5bc),
                    onClick = { showDiscardDialog = true }
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { viewModel.editWorkoutTitleDraft(persistentSession.title) }
                        .padding(horizontal = space.space8)
                ) {
                    Text(
                        text = persistentSession.title,
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.sprint_ui_tap_to_rename_22d199),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
                SprintSecondaryButton(
                    label = if (isPaused) "Resume" else "Pause",
                    icon = if (isPaused) R.drawable.sprint_play else R.drawable.sprint_pause,
                    onClick = viewModel::togglePause
                )
            }

            // 2. Stopwatch Panel
            SprintGlassCard(hero = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space4)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(SprintTheme.shapes.pill)
                            .background(if (isPaused) colors.statusWarning.copy(alpha = 0.15f) else colors.brandAccent.copy(alpha = 0.15f))
                            .border(1.dp, if (isPaused) colors.statusWarning.copy(alpha = 0.4f) else colors.brandAccent.copy(alpha = 0.4f), SprintTheme.shapes.pill)
                            .padding(horizontal = space.space12, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isPaused) "Paused" else "Active session",
                            style = SprintTheme.typography.badge,
                            color = if (isPaused) colors.statusWarning else colors.brandAccent
                        )
                    }
                    Spacer(Modifier.height(space.space4))
                    Text(
                        text = timerFormatted,
                        style = SprintTheme.typography.workoutTimer,
                        color = if (isPaused) colors.statusWarning else colors.brandAccent
                    )
                    Text(
                        text = stringResource(R.string.sprint_ui_elapsed_time_5c5017),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 3. Rest Timer Banner (if active)
            state.restTimerRemainingSeconds?.let { restSecs ->
                SprintGlassCard {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val stacked = restBannerStacked(maxWidth, androidx.compose.ui.platform.LocalDensity.current.fontScale)
                        val countdown: @Composable (Modifier) -> Unit = { countdownModifier ->
                            Row(
                                modifier = countdownModifier.semantics(mergeDescendants = true) {
                                    contentDescription = "Rest interval, $restSecs seconds remaining"
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(space.space12)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.brandAccent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SprintIcon(R.drawable.sprint_time, tint = colors.brandAccent, size = 20.dp)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.sprint_ui_rest_interval_27693e),
                                        style = SprintTheme.typography.badge,
                                        color = colors.textActionAccent
                                    )
                                    // One text run so "remaining" wraps as a whole word, never mid-word.
                                    val metric = SprintTheme.typography.secondaryMetric
                                    val support = SprintTheme.typography.supportingLabel
                                    Text(
                                        text = androidx.compose.ui.text.buildAnnotatedString {
                                            withStyle(metric.toSpanStyle().copy(color = colors.textPrimary)) { append("${restSecs}s") }
                                            withStyle(support.toSpanStyle().copy(color = colors.textSecondary)) { append(" remaining") }
                                        },
                                        style = metric
                                    )
                                }
                            }
                        }
                        if (stacked) {
                            Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                                countdown(Modifier.fillMaxWidth())
                                SprintSecondaryButton(
                                    stringResource(R.string.sprint_ui_skip_3da474),
                                    viewModel::skipRestTimer,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(space.space12)
                            ) {
                                // The countdown yields width first; Skip always keeps its full label.
                                countdown(Modifier.weight(1f))
                                SprintSecondaryButton(
                                    stringResource(R.string.sprint_ui_skip_3da474),
                                    viewModel::skipRestTimer,
                                    modifier = Modifier.widthIn(min = 72.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Error message banner if finish attempted without sets
            finishErrorMessage?.let { err ->
                SprintGlassCard {
                    Text(
                        text = err,
                        style = SprintTheme.typography.body,
                        color = colors.statusError,
                        modifier = Modifier.padding(vertical = space.space4)
                    )
                }
            }

            // 4. Exercises List
            if (persistentSession.exercises.isEmpty()) {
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
                            stringResource(R.string.sprint_ui_tap_add_exercise_below_to_add_exercises__00c7eb),
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                persistentSession.exercises.forEachIndexed { exIndex, exerciseItem ->
                    val perfs = state.previousPerformances[exerciseItem.exerciseCatalogId] ?: emptyList()
                    ExerciseSetLoggerCard(
                        exercise = exerciseItem,
                        exerciseIndex = exIndex,
                        totalExercises = persistentSession.exercises.size,
                        previousPerformances = perfs,
                        weightUnit = state.weightUnit,
                        onAddSet = { viewModel.addSet(exerciseItem.id) },
                        onRemoveSet = { setId -> viewModel.removeSet(setId) },
                        onUpdateSet = { set -> viewModel.updateSet(set) },
                        onToggleComplete = { set, completed ->
                            viewModel.toggleSetComplete(set, completed)
                        },
                        onRemoveExercise = { viewModel.removeExercise(exerciseItem.id) }
                    )
                }
            }

            // 5. Add Exercise Action
            SprintSecondaryButton(
                label = stringResource(R.string.sprint_ui_add_exercise_3ca502),
                icon = R.drawable.sprint_plus,
                onClick = { showAddExerciseSheet = true },
                modifier = Modifier.fillMaxWidth()
            )

            // 6. Finish / Discard Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = space.space12),
                horizontalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                SprintSecondaryButton(
                    label = stringResource(R.string.sprint_ui_discard_36fff6),
                    onClick = { showDiscardDialog = true },
                    modifier = Modifier.weight(1f)
                )
                SprintPrimaryButton(
                    label = stringResource(R.string.sprint_ui_finish_workout_d6664e),
                    icon = R.drawable.sprint_check,
                    onClick = {
                        val completedCount = persistentSession.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
                        val incompleteCount = persistentSession.exercises.sumOf { ex -> ex.sets.count { !it.isCompleted } }

                        if (completedCount == 0) {
                            finishErrorMessage = "Complete at least one set before finishing the workout."
                        } else if (incompleteCount > 0) {
                            showFinishWarningDialog = true
                        } else {
                            viewModel.finishWorkout { success, err ->
                                if (!success) finishErrorMessage = err
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        // Fallback for legacy in-memory session (if any)
        LegacyWorkoutSessionContent(
            session = legacySession!!,
            viewModel = viewModel,
            onBack = onBack,
            onDiscard = { showDiscardDialog = true }
        )
    }

    // Discard Dialog
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.sprint_ui_discard_workout_5701d8), color = colors.textPrimary) },
            text = { Text(stringResource(R.string.sprint_ui_are_you_sure_you_want_to_discard_this_wo_621c45), color = colors.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        viewModel.discardWorkout()
                        onBack()
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_discard_36fff6), color = colors.statusError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.sprint_ui_keep_training_125222), color = colors.textPrimary)
                }
            },
            containerColor = colors.surface
        )
    }

    // Finish Warning Dialog (incomplete sets)
    if (showFinishWarningDialog) {
        AlertDialog(
            onDismissRequest = { showFinishWarningDialog = false },
            title = { Text(stringResource(R.string.sprint_ui_uncompleted_sets_6d4110), color = colors.textPrimary) },
            text = { Text(stringResource(R.string.sprint_ui_you_still_have_uncompleted_sets_in_this__c4d1e7), color = colors.textSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFinishWarningDialog = false
                        viewModel.finishWorkout { success, err ->
                            if (!success) finishErrorMessage = err
                        }
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_finish_anyway_b3ab64), color = colors.textActionAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFinishWarningDialog = false }) {
                    Text(stringResource(R.string.sprint_ui_resume_b3bd0b), color = colors.textPrimary)
                }
            },
            containerColor = colors.surface
        )
    }

    // Rename Workout Dialog
    val newTitle = state.workoutTitleDraft
    if (newTitle != null && persistentSession != null) {
        AlertDialog(
            onDismissRequest = { viewModel.editWorkoutTitleDraft(null) },
            title = { Text(stringResource(R.string.sprint_ui_rename_workout_8d1de5), color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = viewModel::editWorkoutTitleDraft,
                    label = { Text(stringResource(R.string.sprint_ui_workout_title_6a3ba9)) },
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
                        if (newTitle.isNotBlank()) {
                            viewModel.updateSessionTitle(newTitle.trim())
                        }
                        viewModel.editWorkoutTitleDraft(null)
                    }
                ) {
                    Text(stringResource(R.string.sprint_ui_save_efc007), color = colors.textActionAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.editWorkoutTitleDraft(null) }) {
                    Text(stringResource(R.string.sprint_ui_cancel_77dfd2), color = colors.textSecondary)
                }
            },
            containerColor = colors.surface
        )
    }

    // Add Exercise Bottom Sheet
    if (showAddExerciseSheet) {
        AddExerciseBottomSheet(
            onDismiss = { showAddExerciseSheet = false },
            onSelectExercise = { exercise ->
                viewModel.addExerciseToActiveWorkout(exercise)
                showAddExerciseSheet = false
            }
        )
    }
}

@Composable
private fun ExerciseSetLoggerCard(
    exercise: WorkoutExercise,
    exerciseIndex: Int,
    totalExercises: Int,
    previousPerformances: List<PreviousSetPerformance>,
    weightUnit: WeightUnit,
    onAddSet: () -> Unit,
    onRemoveSet: (String) -> Unit,
    onUpdateSet: (WorkoutSet) -> Unit,
    onToggleComplete: (WorkoutSet, Boolean) -> Unit,
    onRemoveExercise: () -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    SprintGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            // Exercise Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.divider, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${exerciseIndex + 1}",
                            style = SprintTheme.typography.badge,
                            color = colors.brandAccent
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = exercise.exerciseNameSnapshot,
                            style = SprintTheme.typography.sectionHeading,
                            color = colors.textPrimary,
                            maxLines = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 3 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.sprint_exercise_position, exerciseIndex + 1, totalExercises),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                }
                SprintIconButton(
                    icon = R.drawable.sprint_trash,
                    label = stringResource(R.string.sprint_ui_remove_exercise_4c5229),
                    onClick = onRemoveExercise
                )
            }

            SprintDivider()

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val layout = setTableLayout(maxWidth, androidx.compose.ui.platform.LocalDensity.current.fontScale)
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    if (layout == SetTableLayout.Table) {
                        // Visual column header; each field carries its own accessible label.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = space.space4)
                                .clearAndSetSemantics { },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SetHeaderLabel("Set", Modifier.width(36.dp), TextAlign.Center)
                            SetHeaderLabel("Previous", Modifier.weight(1f).padding(horizontal = space.space8))
                            SetHeaderLabel(weightUnit.symbol, Modifier.width(SetWeightFieldWidth), TextAlign.Center)
                            Spacer(Modifier.width(space.space8))
                            SetHeaderLabel("Reps", Modifier.width(SetRepsFieldWidth), TextAlign.Center)
                            Spacer(Modifier.width(space.space8))
                            Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                                SprintIcon(icon = R.drawable.sprint_check, tint = colors.textSecondary, size = 14.dp)
                            }
                        }
                    }

                    // Sets Rows
                    exercise.sets.forEachIndexed { index, setItem ->
                        val prev = previousPerformances.find { it.setNumber == setItem.setNumber }
                        val resources = androidx.compose.ui.platform.LocalResources.current
                        val prevFormatted = previousPerformanceLabel(prev, weightUnit) { count ->
                            resources.getQuantityString(R.plurals.sprint_repetition_count, count, count)
                        }

                        SetTableRow(
                            set = setItem,
                            setIndex = index + 1,
                            previousFormatted = prevFormatted,
                            weightUnit = weightUnit,
                            onUpdate = onUpdateSet,
                            onToggleComplete = onToggleComplete,
                            onDelete = { onRemoveSet(setItem.id) },
                            layout = layout
                        )
                    }
                }
            }

            // Add Set Button
            SprintSecondaryButton(
                label = stringResource(R.string.sprint_ui_add_set_395e7c),
                icon = R.drawable.sprint_plus,
                onClick = onAddSet,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

internal val SetWeightFieldWidth = 68.dp
internal val SetRepsFieldWidth = 56.dp

@Composable
private fun SetHeaderLabel(text: String, modifier: Modifier, textAlign: TextAlign? = null) {
    Text(
        text = text,
        style = SprintTheme.typography.badge,
        color = SprintTheme.colors.textSecondary,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetTableRow(
    set: WorkoutSet,
    setIndex: Int,
    previousFormatted: String,
    weightUnit: WeightUnit,
    onUpdate: (WorkoutSet) -> Unit,
    onToggleComplete: (WorkoutSet, Boolean) -> Unit,
    onDelete: () -> Unit,
    layout: SetTableLayout = SetTableLayout.Table
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    var weightInput by remember(set.weightGrams, weightUnit) {
        val displayVal = if (set.weightGrams != null) WeightUnitConverter.gramsToDisplay(set.weightGrams, weightUnit) else null
        mutableStateOf(if (displayVal != null && displayVal > 0) String.format(Locale.US, "%.1f", displayVal) else "")
    }

    var repsInput by remember(set.reps) {
        mutableStateOf(set.reps?.toString() ?: "")
    }

    val focus = LocalFocusManager.current
    val haptic = rememberSprintHaptic()
    val motion = SprintTheme.motion
    var showEffort by remember(set.id) { mutableStateOf(false) }
    var effortInput by remember(set.rpe) { mutableStateOf(set.rpe?.toString() ?: "") }
    val isDone = set.isCompleted
    val stacked = layout == SetTableLayout.Stacked
    val rowBackground by animateColorAsState(
        if (isDone) colors.selectedSurface else colors.surfaceElevated.copy(alpha = 0.5f),
        tween(motion.durationFast), label = "Set completion"
    )
    val completeLabel = stringResource(
        if (isDone) R.string.sprint_set_incomplete else R.string.sprint_set_complete, setIndex
    )
    val previous = previousFormatted.ifBlank { "—" }

    val setBadge: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .widthIn(min = 36.dp)
                .heightIn(min = 28.dp)
                .clip(SprintTheme.shapes.pill)
                .background(if (isDone) colors.brandAccent.copy(alpha = 0.2f) else colors.surfaceElevated)
                .border(1.dp, if (isDone) colors.brandAccent.copy(alpha = 0.5f) else colors.divider, SprintTheme.shapes.pill)
                .semantics { contentDescription = "Set $setIndex" },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$setIndex",
                style = SprintTheme.typography.badge,
                color = if (isDone) colors.brandAccent else colors.textSecondary
            )
        }
    }

    val weightField: @Composable (Modifier) -> Unit = { fieldModifier ->
        BasicTextField(
            value = weightInput,
            onValueChange = { input ->
                weightInput = input
                onUpdate(set.copy(weightGrams = WeightUnitConverter.parseInputToGrams(input, weightUnit)))
            },
            modifier = fieldModifier.semantics { contentDescription = "Weight, ${weightUnit.symbol}, set $setIndex" },
            singleLine = true,
            textStyle = SprintTheme.typography.body.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focus.moveFocus(FocusDirection.Right) }
            ),
            cursorBrush = SolidColor(colors.brandAccent),
            decorationBox = { innerTextField ->
                SetFieldFrame {
                    if (weightInput.isEmpty()) {
                        Text(
                            if (stacked) weightUnit.symbol else "—",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                    innerTextField()
                }
            }
        )
    }

    val repsField: @Composable (Modifier) -> Unit = { fieldModifier ->
        BasicTextField(
            value = repsInput,
            onValueChange = { input ->
                repsInput = input.filter(Char::isDigit).take(4)
                onUpdate(set.copy(reps = repsInput.toIntOrNull()))
            },
            modifier = fieldModifier.semantics {
                text = AnnotatedString("Reps")
            },
            singleLine = true,
            textStyle = SprintTheme.typography.body.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { focus.clearFocus() }
            ),
            cursorBrush = SolidColor(colors.brandAccent),
            decorationBox = { innerTextField ->
                SetFieldFrame {
                    if (repsInput.isEmpty()) {
                        Text("Reps", style = SprintTheme.typography.caption, color = colors.textSecondary, maxLines = 1)
                    }
                    innerTextField()
                }
            }
        )
    }

    val completion: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(SprintTheme.shapes.controlSmall)
                .background(if (isDone) colors.brandAccent else colors.surfaceElevated)
                .border(1.dp, if (isDone) colors.brandAccent else colors.divider, SprintTheme.shapes.controlSmall)
                .semantics { contentDescription = completeLabel }
                .toggleable(
                    value = isDone,
                    role = Role.Checkbox,
                    onValueChange = { checked ->
                        onToggleComplete(set, checked)
                        if (checked) haptic(SprintHaptic.Confirmation)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            SprintIcon(
                icon = R.drawable.sprint_check,
                tint = if (isDone) colors.onBrandAccent else colors.textSecondary,
                size = 18.dp
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SprintTheme.shapes.controlSmall)
            .background(rowBackground)
            .border(1.dp, if (isDone) colors.brandAccent.copy(alpha = 0.35f) else colors.divider, SprintTheme.shapes.controlSmall)
            .padding(horizontal = space.space4, vertical = space.space8),
        verticalArrangement = Arrangement.spacedBy(space.space4)
    ) {
        if (stacked) {
            // Line 1: set number and the full previous reading, free to wrap by word.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = space.space4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                setBadge()
                Text(
                    text = "Previous $previous",
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
            }
            // Line 2: inputs share the width; completion keeps a 48dp target.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                weightField(Modifier.weight(1f))
                repsField(Modifier.weight(1f))
                completion()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                setBadge()
                Text(
                    text = previous,
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = space.space8)
                        .semantics { contentDescription = "Previous $previous" }
                )
                weightField(Modifier.width(SetWeightFieldWidth))
                Spacer(Modifier.width(space.space8))
                repsField(Modifier.width(SetRepsFieldWidth))
                Spacer(Modifier.width(space.space8))
                completion()
            }
        }

        // Quick adjustments wrap at large text; delete keeps its own 48dp target.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = space.space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space.space4)
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalArrangement = Arrangement.Center
            ) {
                val step = if (weightUnit == WeightUnit.LBS) 5.0 else 2.5
                QuickWeightChip(
                    label = "-$step",
                    accessibilityLabel = "Decrease weight by $step ${weightUnit.symbol}",
                    onClick = {
                        val currentDisplay = weightInput.toDoubleOrNull() ?: 0.0
                        val newDisplay = maxOf(0.0, currentDisplay - step)
                        weightInput = String.format(Locale.US, "%.1f", newDisplay)
                        onUpdate(set.copy(weightGrams = WeightUnitConverter.parseInputToGrams(weightInput, weightUnit)))
                    }
                )
                QuickWeightChip(
                    label = "+$step",
                    accessibilityLabel = "Increase weight by $step ${weightUnit.symbol}",
                    onClick = {
                        val currentDisplay = weightInput.toDoubleOrNull() ?: 0.0
                        val newDisplay = currentDisplay + step
                        weightInput = String.format(Locale.US, "%.1f", newDisplay)
                        onUpdate(set.copy(weightGrams = WeightUnitConverter.parseInputToGrams(weightInput, weightUnit)))
                    }
                )
                QuickWeightChip(
                    label = if (set.rpe == null) "RPE" else "RPE ${set.rpe}",
                    accessibilityLabel = null,
                    highlighted = set.rpe != null,
                    onClick = { showEffort = true }
                )
            }

            SprintIconButton(
                icon = R.drawable.sprint_trash,
                label = "Delete set $setIndex",
                onClick = onDelete
            )
        }
    }
    if (showEffort) {
        val valid = effortInput.isBlank() || effortInput.toDoubleOrNull()?.let { it.isFinite() && it in 0.0..10.0 } == true
        AlertDialog(
            onDismissRequest = { showEffort = false },
            title = { Text(stringResource(R.string.sprint_effort_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                    Text(stringResource(R.string.sprint_effort_explanation))
                    OutlinedTextField(
                        value = effortInput, onValueChange = { effortInput = it },
                        label = { Text(stringResource(R.string.sprint_effort_input)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        singleLine = true, isError = !valid,
                        supportingText = { if (!valid) Text(stringResource(R.string.sprint_effort_error)) }
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    onUpdate(set.copy(rpe = effortInput.toDoubleOrNull()))
                    focus.clearFocus(); showEffort = false
                }) { Text(stringResource(R.string.sprint_ui_save_efc007)) }
            },
            dismissButton = {
                TextButton(onClick = { showEffort = false }) { Text(stringResource(R.string.sprint_ui_cancel_77dfd2)) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddExerciseBottomSheet(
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
            Text(
                stringResource(R.string.sprint_ui_add_exercise_0ca102),
                style = SprintTheme.typography.sectionHeading,
                color = colors.textPrimary
            )

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.sprint_ui_search_catalog_d12871)) },
                singleLine = true,
                leadingIcon = {
                    SprintIcon(R.drawable.sprint_search, tint = colors.textSecondary, size = 18.dp)
                },
                shape = SprintTheme.shapes.button,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.focus,
                    unfocusedBorderColor = colors.controlBorder
                )
            )

            // Muscle filter chips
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

            // Exercise List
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
                                Text(
                                    exercise.name,
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "${exercise.primaryMuscle.displayName} · ${exercise.equipment}",
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                            }
                            SprintIcon(R.drawable.sprint_plus, tint = colors.brandAccent, size = 20.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutSummaryView(
    summary: WorkoutSummary,
    weightUnit: WeightUnit,
    notesText: String,
    onSaveNotes: (String) -> Unit,
    onDone: () -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val minutes = summary.totalDurationSeconds / 60
    val seconds = summary.totalDurationSeconds % 60

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(space.screenHorizontalCompact)
            .padding(top = space.space32, bottom = space.space32),
        verticalArrangement = Arrangement.spacedBy(space.space20),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.brandAccent),
            contentAlignment = Alignment.Center
        ) {
            SprintIcon(
                icon = R.drawable.sprint_check,
                tint = colors.onBrandAccent,
                size = 32.dp
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space.space4)
        ) {
            Text(
                text = stringResource(R.string.sprint_ui_workout_complete_f75ec4),
                style = SprintTheme.typography.screenTitle,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = summary.routineName,
                style = SprintTheme.typography.sectionHeading,
                color = colors.textActionAccent,
                textAlign = TextAlign.Center
            )
        }

        SprintGlassCard(hero = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space16)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sprint_ui_duration_137000), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text("${minutes}m ${seconds}s", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.sprint_ui_sets_completed_23bc15), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text("${summary.totalSetsCompleted}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                }

                SprintDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sprint_ui_total_repetitions_d67cc9), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text("${summary.totalReps}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.sprint_ui_exercises_4dc503), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text("${summary.exerciseCount}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                    }
                }

                if (summary.totalVolumeKg > 0) {
                    SprintDivider()
                    val displayVol = if (weightUnit == WeightUnit.LBS) summary.totalVolumeKg * 2.20462 else summary.totalVolumeKg
                    Column {
                        Text(stringResource(R.string.sprint_ui_estimated_tonnage_volume_41e5d8), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        Text(
                            "${String.format(Locale.US, "%.1f", displayVol)} ${weightUnit.symbol}",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.textActionAccent
                        )
                    }
                }
            }
        }

        // Workout notes input
        OutlinedTextField(
            value = notesText,
            onValueChange = onSaveNotes,
            label = { Text(stringResource(R.string.sprint_ui_workout_notes_optional_0d6d82)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_how_did_this_session_feel_energy_recover_005f24)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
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
            text = stringResource(R.string.sprint_ui_saved_securely_to_offline_database_ff64af),
            style = SprintTheme.typography.caption,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(space.space16))

        SprintPrimaryButton(
            label = stringResource(R.string.sprint_ui_done_e9b450),
            onClick = onDone,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LegacyWorkoutSessionContent(
    session: ActiveWorkoutSession,
    viewModel: TrainingViewModel,
    onBack: () -> Unit,
    onDiscard: () -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    val currentConfig = session.routine.exercises.getOrNull(session.currentExerciseIndex)
    val exercise = currentConfig?.let { ExerciseCatalog.getById(it.exerciseId) }

    var repsText by remember(session.currentExerciseIndex, session.currentSetNumber) { mutableStateOf("10") }
    var weightText by remember(session.currentExerciseIndex, session.currentSetNumber) { mutableStateOf("") }

    val elapsedMinutes = session.elapsedSeconds / 60
    val elapsedSecondsRemainder = session.elapsedSeconds % 60
    val timerFormatted = String.format(Locale.US, "%02d:%02d", elapsedMinutes, elapsedSecondsRemainder)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SprintIconButton(icon = R.drawable.sprint_close, label = stringResource(R.string.sprint_ui_discard_workout_76e5bc), onClick = onDiscard)
            Text(text = session.routine.name, style = SprintTheme.typography.componentTitle, color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
            SprintSecondaryButton(label = if (session.isPaused) "Resume" else "Pause", onClick = viewModel::togglePause)
        }

        SprintGlassCard(hero = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(space.space4)
            ) {
                Text(text = stringResource(R.string.sprint_ui_elapsed_time_5c5017), style = SprintTheme.typography.caption, color = colors.textSecondary, fontWeight = FontWeight.Bold)
                Text(text = timerFormatted, style = SprintTheme.typography.workoutTimer, color = if (session.isPaused) colors.statusWarning else colors.brandAccent)
            }
        }

        SprintGlassCard {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space.space16)) {
                Text(text = "Set ${session.currentSetNumber} of ${session.totalSetsForCurrentExercise}", style = SprintTheme.typography.componentTitle, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space.space12)) {
                    OutlinedTextField(value = repsText, onValueChange = { repsText = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.sprint_ui_reps_702045)) }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = weightText, onValueChange = { weightText = it }, label = { Text(stringResource(R.string.sprint_ui_weight_kg_d24983)) }, modifier = Modifier.weight(1f))
                }
                SprintPrimaryButton(label = stringResource(R.string.sprint_ui_complete_set_ff79aa), onClick = {
                    val reps = repsText.toIntOrNull() ?: 10
                    val weight = weightText.toDoubleOrNull()
                    viewModel.completeSet(reps, weight)
                }, modifier = Modifier.fillMaxWidth())
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(space.space12)) {
            SprintSecondaryButton(label = stringResource(R.string.sprint_ui_discard_36fff6), onClick = onDiscard, modifier = Modifier.weight(1f))
            SprintSecondaryButton(label = stringResource(R.string.sprint_ui_finish_session_915a54), onClick = { viewModel.finishWorkout() }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuickWeightChip(
    label: String,
    onClick: () -> Unit,
    accessibilityLabel: String? = null,
    highlighted: Boolean = false
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    // The visual chip stays compact; the interactive bounds expand to the 48dp minimum.
    Box(
        modifier = Modifier
            .sizeIn(minWidth = SprintTheme.spacing.minimumTouchTarget, minHeight = SprintTheme.spacing.minimumTouchTarget)
            .clip(SprintTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (accessibilityLabel != null) Modifier.semantics { contentDescription = accessibilityLabel } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(SprintTheme.shapes.pill)
                .background(if (highlighted) colors.surface else colors.surfaceElevated)
                .border(1.dp, colors.divider, SprintTheme.shapes.pill)
                .padding(horizontal = space.space8, vertical = space.space4),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = SprintTheme.typography.badge,
                color = if (highlighted) colors.textActionAccent else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SetFieldFrame(content: @Composable BoxScope.() -> Unit) {
    val colors = SprintTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(SprintTheme.shapes.controlSmall)
            .background(colors.surface)
            .border(1.dp, colors.divider, SprintTheme.shapes.controlSmall)
            .padding(horizontal = SprintTheme.spacing.space4, vertical = SprintTheme.spacing.space4),
        contentAlignment = Alignment.Center,
        content = content
    )
}
