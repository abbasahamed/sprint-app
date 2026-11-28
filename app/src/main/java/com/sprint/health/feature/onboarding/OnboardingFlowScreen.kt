package com.sprint.health.feature.onboarding

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import kotlin.math.roundToInt

@Composable
fun OnboardingFlowScreen(
    viewModel: OnboardingViewModel,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val scrollState = rememberScrollState()

    // Handle system back button to navigate steps
    BackHandler(enabled = uiState.currentStep != OnboardingStep.PersonalDetails) {
        viewModel.previousStep()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // 1. Top Bar with Progress Bar & Step Counter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space12)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (uiState.currentStep != OnboardingStep.PersonalDetails) {
                    SprintTextAction(
                        label = stringResource(R.string.sprint_ui_back_b52b36),
                        onClick = { viewModel.previousStep() }
                    )
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }

                Text(
                    text = stringResource(R.string.sprint_onboarding_progress,uiState.stepNumber,uiState.totalSteps),
                    style = SprintTheme.typography.button,
                    color = colors.textActionAccent
                )

                if (uiState.currentStep == OnboardingStep.BodyMeasurements || uiState.currentStep == OnboardingStep.ActivitySource) {
                    SprintTextAction(
                        label = stringResource(R.string.sprint_ui_skip_3da474),
                        onClick = { viewModel.skipStep() }
                    )
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(spacing.space8))

            // Multi-segment progress indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (i in 1..uiState.totalSteps) {
                    val isActive = i <= uiState.stepNumber
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(SprintTheme.shapes.pill)
                            .background(if (isActive) colors.brandAccent else colors.surfaceElevated)
                    )
                }
            }
        }

        // 2. Step Content Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space8)
        ) {
            when (uiState.currentStep) {
                OnboardingStep.PersonalDetails -> {
                    PersonalDetailsStepContent(
                        uiState = uiState,
                        onDisplayNameChange = viewModel::updateDisplayName,
                        onBirthDateChange = viewModel::updateBirthDate
                    )
                }
                OnboardingStep.BodyMeasurements -> {
                    BodyMeasurementsStepContent(
                        uiState = uiState,
                        onUnitsChange = viewModel::updatePreferredUnits,
                        onHeightChange = viewModel::updateHeight,
                        onWeightChange = viewModel::updateWeight
                    )
                }
                OnboardingStep.FitnessGoals -> {
                    FitnessGoalsStepContent(
                        uiState = uiState,
                        onToggleGoal = viewModel::toggleGoal
                    )
                }
                OnboardingStep.Targets -> {
                    TargetsStepContent(
                        uiState = uiState,
                        onStepTargetChange = viewModel::updateStepTarget,
                        onHydrationTargetChange = viewModel::updateHydrationTarget,
                        onWorkoutTargetChange = viewModel::updateWeeklyWorkoutTarget
                    )
                }
                OnboardingStep.ActivitySource -> {
                    ActivitySourceStepContent(
                        uiState = uiState,
                        onSelectSource = viewModel::selectActivitySource
                    )
                }
                OnboardingStep.Review -> {
                    ReviewStepContent(
                        uiState = uiState,
                        onEditStep = { step -> viewModel.goToStep(step) }
                    )
                }
            }
        }

        // 3. Error Banner (if any)
        if (uiState.errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space4)
                    .background(colors.categoryRecovery.copy(alpha = 0.15f), shape = SprintTheme.shapes.controlSmall)
                    .padding(spacing.space12)
            ) {
                Text(
                    text = uiState.errorMessage ?: "",
                    style = SprintTheme.typography.caption,
                    color = colors.categoryRecovery,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 4. Bottom Action Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.space16)
        ) {
            if (uiState.currentStep != OnboardingStep.Review) {
                SprintPrimaryButton(
                    label = stringResource(R.string.sprint_ui_continue_2e0262),
                    onClick = { viewModel.nextStep() },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                SprintPrimaryButton(
                    label = if (uiState.isSaving) "Saving Profile..." else "Finish Setup & Get Started",
                    onClick = { viewModel.completeSetup(onComplete) },
                    enabled = !uiState.isSaving,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// ==============================================================================
// STEP 1: PERSONAL DETAILS
// ==============================================================================

@Composable
fun PersonalDetailsStepContent(
    uiState: OnboardingUiState,
    onDisplayNameChange: (String) -> Unit,
    onBirthDateChange: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sprint_ui_personal_details_58a927),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space8))

        Text(
            text = stringResource(R.string.sprint_ui_set_up_your_athlete_identity_your_date_o_84f786),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(spacing.space24))

        // Display Name
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Text(
                    text = stringResource(R.string.sprint_ui_display_name_8d6b34),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_how_sprint_greets_you_on_your_daily_dash_5d18e2),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.space12))

                OutlinedTextField(
                    value = uiState.displayName,
                    onValueChange = onDisplayNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.sprint_ui_e_g_alex_73ceb0), color = colors.textSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.focus,
                        unfocusedBorderColor = colors.surfaceElevated,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.focus
                    ),
                    shape = SprintTheme.shapes.controlSmall
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.space16))

        // Date of Birth
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Text(
                    text = stringResource(R.string.sprint_ui_date_of_birth_optional_68a5e2),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_enter_day_month_and_year_to_compute_athl_8b3a6c),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.space12))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    // Day
                    OutlinedTextField(
                        value = uiState.birthDay,
                        onValueChange = { onBirthDateChange(uiState.birthYear, uiState.birthMonth, it) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.sprint_ui_dd_6e946b), color = colors.textSecondary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.surfaceElevated,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.focus
                        ),
                        shape = SprintTheme.shapes.controlSmall
                    )

                    // Month
                    OutlinedTextField(
                        value = uiState.birthMonth,
                        onValueChange = { onBirthDateChange(uiState.birthYear, it, uiState.birthDay) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.sprint_ui_mm_4a3a89), color = colors.textSecondary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.surfaceElevated,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.focus
                        ),
                        shape = SprintTheme.shapes.controlSmall
                    )

                    // Year
                    OutlinedTextField(
                        value = uiState.birthYear,
                        onValueChange = { onBirthDateChange(it, uiState.birthMonth, uiState.birthDay) },
                        modifier = Modifier.weight(1.5f),
                        placeholder = { Text(stringResource(R.string.sprint_ui_yyyy_b7a43d), color = colors.textSecondary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.surfaceElevated,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.focus
                        ),
                        shape = SprintTheme.shapes.controlSmall
                    )
                }

                if (uiState.birthDateError != null) {
                    Spacer(modifier = Modifier.height(spacing.space8))
                    Text(
                        text = uiState.birthDateError,
                        style = SprintTheme.typography.caption,
                        color = colors.categoryRecovery
                    )
                } else if (uiState.calculatedAge != null) {
                    Spacer(modifier = Modifier.height(spacing.space8))
                    Text(
                        text = "Calculated athletic age: ${uiState.calculatedAge} years old",
                        style = SprintTheme.typography.caption,
                        color = colors.textActionAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ==============================================================================
// STEP 2: BODY MEASUREMENTS & UNITS
// ==============================================================================

@Composable
fun BodyMeasurementsStepContent(
    uiState: OnboardingUiState,
    onUnitsChange: (String) -> Unit,
    onHeightChange: (cm: String, ft: String, inches: String) -> Unit,
    onWeightChange: (kg: String, lbs: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val isMetric = uiState.preferredUnits == "METRIC"

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sprint_ui_body_measurements_1f5494),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space8))

        Text(
            text = stringResource(R.string.sprint_ui_optional_measurements_help_calibrate_wor_3d9e38),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(spacing.space20))

        // Use measured, adaptive segments so unit names remain readable at large font scales.
        SprintSegmentedControl(
            labels = listOf(
                stringResource(R.string.sprint_ui_metric_cm_kg_715d06),
                stringResource(R.string.sprint_ui_imperial_ft_in_lbs_b259fd)
            ),
            selectedIndex = if (isMetric) 0 else 1,
            onSelect = { onUnitsChange(if (it == 0) "METRIC" else "IMPERIAL") }
        )

        Spacer(modifier = Modifier.height(spacing.space20))

        // Height
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Text(
                    text = stringResource(R.string.sprint_ui_height_optional_6c7701),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space12))

                if (isMetric) {
                    OutlinedTextField(
                        value = uiState.heightCmInput,
                        onValueChange = { onHeightChange(it, "", "") },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.sprint_ui_178_25293f), color = colors.textSecondary) },
                        trailingIcon = { Text(stringResource(R.string.sprint_ui_cm_4724b3), color = colors.textSecondary, fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.surfaceElevated,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.focus
                        ),
                        shape = SprintTheme.shapes.controlSmall
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                    ) {
                        OutlinedTextField(
                            value = uiState.heightFtInput,
                            onValueChange = { onHeightChange("", it, uiState.heightInInput) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.sprint_ui_5_ac3478), color = colors.textSecondary) },
                            trailingIcon = { Text(stringResource(R.string.sprint_ui_ft_b6b5e9), color = colors.textSecondary, fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.focus,
                                unfocusedBorderColor = colors.surfaceElevated,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                cursorColor = colors.focus
                            ),
                            shape = SprintTheme.shapes.controlSmall
                        )

                        OutlinedTextField(
                            value = uiState.heightInInput,
                            onValueChange = { onHeightChange("", uiState.heightFtInput, it) },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.sprint_ui_10_b1d578), color = colors.textSecondary) },
                            trailingIcon = { Text(stringResource(R.string.sprint_ui_in_e13d41), color = colors.textSecondary, fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.focus,
                                unfocusedBorderColor = colors.surfaceElevated,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                cursorColor = colors.focus
                            ),
                            shape = SprintTheme.shapes.controlSmall
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space16))

        // Body Weight
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Text(
                    text = stringResource(R.string.sprint_ui_current_body_weight_optional_fc4083),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_saved_as_your_initial_weigh_in_record_in_d2ebc3),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.space12))

                if (isMetric) {
                    OutlinedTextField(
                        value = uiState.weightKgInput,
                        onValueChange = { onWeightChange(it, "") },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.sprint_ui_75_0_b0d6ff), color = colors.textSecondary) },
                        trailingIcon = { Text(stringResource(R.string.sprint_ui_kg_0ca560), color = colors.textSecondary, fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.surfaceElevated,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.focus
                        ),
                        shape = SprintTheme.shapes.controlSmall
                    )
                } else {
                    OutlinedTextField(
                        value = uiState.weightLbsInput,
                        onValueChange = { onWeightChange("", it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.sprint_ui_165_0_ab4263), color = colors.textSecondary) },
                        trailingIcon = { Text(stringResource(R.string.sprint_ui_lbs_e5a5a9), color = colors.textSecondary, fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.surfaceElevated,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            cursorColor = colors.focus
                        ),
                        shape = SprintTheme.shapes.controlSmall
                    )
                }
            }
        }

        if (uiState.measurementError != null) {
            Spacer(modifier = Modifier.height(spacing.space12))
            Text(
                text = uiState.measurementError,
                style = SprintTheme.typography.caption,
                color = colors.categoryRecovery
            )
        }
    }
}

// ==============================================================================
// STEP 3: FITNESS GOALS
// ==============================================================================

@Composable
fun FitnessGoalsStepContent(
    uiState: OnboardingUiState,
    onToggleGoal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sprint_ui_fitness_goals_6419d3),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space8))

        Text(
            text = stringResource(R.string.sprint_ui_select_what_you_want_to_achieve_with_spr_9047be),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(spacing.space20))

        Column(verticalArrangement = Arrangement.spacedBy(spacing.space12)) {
            FitnessGoalIds.ALL.forEach { goal ->
                val isSelected = uiState.selectedGoals.contains(goal.id)
                SprintGoalCard(
                    goal = goal,
                    isSelected = isSelected,
                    onClick = { onToggleGoal(goal.id) }
                )
            }
        }
    }
}

@Composable
fun SprintGoalCard(
    goal: com.sprint.health.data.auth.FitnessGoal,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SprintTheme.shapes.controlSmall)
            .background(colors.surface)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.brandAccent else colors.surfaceElevated,
                shape = SprintTheme.shapes.controlSmall
            )
            .clickable(onClick = onClick)
            .padding(spacing.space16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = goal.title,
                style = SprintTheme.typography.sectionHeading,
                color = if (isSelected) colors.textPrimary else colors.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = goal.subtitle,
                style = SprintTheme.typography.caption,
                color = colors.textSecondary
            )
        }

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (isSelected) colors.brandAccent else colors.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                SprintIcon(
                    icon = R.drawable.sprint_check,
                    tint = colors.background,
                    size = 16.dp
                )
            }
        }
    }
}

// ==============================================================================
// STEP 4: DAILY & WEEKLY TARGETS
// ==============================================================================

@Composable
fun TargetsStepContent(
    uiState: OnboardingUiState,
    onStepTargetChange: (Long) -> Unit,
    onHydrationTargetChange: (Int) -> Unit,
    onWorkoutTargetChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sprint_ui_daily_weekly_targets_2d326f),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space8))

        Text(
            text = stringResource(R.string.sprint_ui_set_your_personal_benchmarks_these_targe_807157),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(spacing.space20))

        // Daily Step Target
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.sprint_ui_daily_step_target_29c354),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_default_10_000_steps_139c1e),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }

                    Text(
                        text = "%,d".format(java.util.Locale.US, uiState.stepTarget),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textActionAccent
                    )
                }

                Spacer(modifier = Modifier.height(spacing.space12))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    listOf(6_000L, 8_000L, 10_000L, 12_000L, 15_000L).forEach { steps ->
                        val isSelected = uiState.stepTarget == steps
                        SprintChip(
                            label = "${steps / 1000}k",
                            isSelected = isSelected,
                            onClick = { onStepTargetChange(steps) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space16))

        // Daily Hydration Target
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.sprint_ui_daily_hydration_target_93762a),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_default_2_500_ml_4f5a45),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }

                    Text(
                        text = "%,d mL".format(java.util.Locale.US, uiState.hydrationTargetMl),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textActionAccent
                    )
                }

                Spacer(modifier = Modifier.height(spacing.space12))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    listOf(2_000, 2_500, 3_000, 3_500).forEach { ml ->
                        val isSelected = uiState.hydrationTargetMl == ml
                        SprintChip(
                            label = "${ml / 1000}.${(ml % 1000) / 100}L",
                            isSelected = isSelected,
                            onClick = { onHydrationTargetChange(ml) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space16))

        // Weekly Workout Target
        SprintPanel {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.sprint_ui_weekly_workout_target_001c51),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sprint_ui_completed_sessions_per_week_0c227a),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }

                    Text(
                        text = if (uiState.weeklyWorkoutTarget > 0) "${uiState.weeklyWorkoutTarget}/wk" else "None",
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textActionAccent
                    )
                }

                Spacer(modifier = Modifier.height(spacing.space12))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    listOf(0 to "None", 2 to "2", 3 to "3", 4 to "4", 5 to "5").forEach { (count, label) ->
                        val isSelected = uiState.weeklyWorkoutTarget == count
                        SprintChip(
                            label = label,
                            isSelected = isSelected,
                            onClick = { onWorkoutTargetChange(count) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SprintChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Box(
        modifier = modifier
            .clip(SprintTheme.shapes.pill)
            .background(if (isSelected) colors.brandAccent else colors.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(vertical = spacing.space8),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SprintTheme.typography.componentTitle,
            color = if (isSelected) colors.background else colors.textPrimary
        )
    }
}

// ==============================================================================
// STEP 5: ACTIVITY SOURCE (OPTIONAL)
// ==============================================================================

@Composable
fun ActivitySourceStepContent(
    uiState: OnboardingUiState,
    onSelectSource: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sprint_ui_activity_data_source_9491b9),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space8))

        Text(
            text = stringResource(R.string.sprint_ui_choose_your_preferred_activity_source_se_5aa863),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(spacing.space20))

        Column(verticalArrangement = Arrangement.spacedBy(spacing.space12)) {
            // Health Connect Card
            SprintSourceOptionCard(
                title = "Health Connect",
                subtitle = stringResource(R.string.sprint_connect_later),
                badge = stringResource(R.string.sprint_recommended),
                isSelected = uiState.selectedSource == "HEALTH_CONNECT",
                onClick = { onSelectSource("HEALTH_CONNECT") }
            )

            // Phone Sensor Card
            SprintSourceOptionCard(
                title = "Sprint Phone Recording",
                subtitle = stringResource(R.string.sprint_record_later),
                badge = stringResource(R.string.sprint_on_device),
                isSelected = uiState.selectedSource == "PHONE_RECORDING",
                onClick = { onSelectSource("PHONE_RECORDING") }
            )

            // Set up later Card
            SprintSourceOptionCard(
                title = "Set Up Later",
                subtitle = "Proceed with default settings. Manage health sources and permissions anytime in Profile > Data sources.",
                badge = "SKIP FOR NOW",
                isSelected = uiState.selectedSource == "LATER",
                onClick = { onSelectSource("LATER") }
            )

            // Privacy and Ownership Disclosure
            SprintPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = spacing.space8)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.space16),
                    verticalArrangement = Arrangement.spacedBy(spacing.space4)
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_privacy_account_isolation_a6dc88),
                        style = SprintTheme.typography.button,
                        color = colors.textActionAccent
                    )
                    Text(
                        text = stringResource(R.string.sprint_ui_android_health_permissions_apply_across__de123a),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun SprintSourceOptionCard(
    title: String,
    subtitle: String,
    badge: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SprintTheme.shapes.controlSmall)
            .background(colors.surface)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.brandAccent else colors.surfaceElevated,
                shape = SprintTheme.shapes.controlSmall
            )
            .clickable(onClick = onClick)
            .padding(spacing.space16),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.space8)
            ) {
                Text(
                    text = title,
                    style = SprintTheme.typography.sectionHeading,
                    color = colors.textPrimary
                )
                Box(
                    modifier = Modifier
                        .clip(SprintTheme.shapes.pill)
                        .background(colors.surfaceElevated)
                        .padding(horizontal = spacing.space8, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        style = SprintTheme.typography.caption,
                        color = colors.textActionAccent
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = SprintTheme.typography.caption,
                color = colors.textSecondary
            )
        }

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (isSelected) colors.brandAccent else colors.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                SprintIcon(
                    icon = R.drawable.sprint_check,
                    tint = colors.background,
                    size = 16.dp
                )
            }
        }
    }
}

// ==============================================================================
// STEP 6: REVIEW & COMPLETION
// ==============================================================================

@Composable
fun ReviewStepContent(
    uiState: OnboardingUiState,
    onEditStep: (OnboardingStep) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.sprint_ui_review_complete_6ffced),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space8))

        Text(
            text = stringResource(R.string.sprint_ui_review_your_profile_settings_before_fina_89049d),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(spacing.space20))

        // Summary Card 1: Athlete Details
        SprintReviewPanel(
            title = "ATHLETE IDENTITY",
            onEdit = { onEditStep(OnboardingStep.PersonalDetails) }
        ) {
            ReviewRow(label = "Display Name", value = uiState.displayName)
            val dob = uiState.calculatedDateOfBirth
            val age = uiState.calculatedAge
            val dobText = if (dob != null && age != null) "$dob ($age yrs)" else "Not specified"
            ReviewRow(label = "Date of Birth", value = dobText)
        }

        Spacer(modifier = Modifier.height(spacing.space12))

        // Summary Card 2: Body Measurements
        SprintReviewPanel(
            title = "BODY MEASUREMENTS",
            onEdit = { onEditStep(OnboardingStep.BodyMeasurements) }
        ) {
            ReviewRow(label = "Units", value = uiState.preferredUnits)
            val heightText = uiState.canonicalHeightMm?.let {
                if (uiState.preferredUnits == "METRIC") "%.1f cm".format(it / 10.0)
                else "${(it / 25.4 / 12).toInt()} ft ${(it / 25.4 % 12).roundToInt()} in"
            } ?: "Not specified"
            ReviewRow(label = "Height", value = heightText)

            val weightText = uiState.canonicalWeightGrams?.let {
                if (uiState.preferredUnits == "METRIC") "%.1f kg".format(it / 1000.0)
                else "%.1f lbs".format(it / 453.59237)
            } ?: "Not specified"
            ReviewRow(label = "Initial Weight", value = weightText)
        }

        Spacer(modifier = Modifier.height(spacing.space12))

        // Summary Card 3: Goals & Targets
        SprintReviewPanel(
            title = "TARGETS & GOALS",
            onEdit = { onEditStep(OnboardingStep.Targets) }
        ) {
            val goalsSummary = uiState.selectedGoals.mapNotNull { id ->
                FitnessGoalIds.ALL.firstOrNull { it.id == id }?.title
            }.joinToString(", ")
            ReviewRow(label = "Fitness Goals", value = goalsSummary.ifBlank { "Stay Active" })
            ReviewRow(label = "Daily Steps", value = "%,d steps".format(uiState.stepTarget))
            ReviewRow(label = "Daily Hydration", value = "%,d mL".format(uiState.hydrationTargetMl))
            val workoutText = if (uiState.weeklyWorkoutTarget > 0) "${uiState.weeklyWorkoutTarget} sessions/wk" else "No target"
            ReviewRow(label = "Weekly Workouts", value = workoutText)
        }

        Spacer(modifier = Modifier.height(spacing.space12))

        // Summary Card 4: Activity Source
        SprintReviewPanel(
            title = "DATA SOURCE",
            onEdit = { onEditStep(OnboardingStep.ActivitySource) }
        ) {
            val sourceText = when (uiState.selectedSource) {
                "HEALTH_CONNECT" -> "Health Connect"
                "PHONE_RECORDING" -> "Sprint Phone Recording"
                else -> "Set up later in Data sources"
            }
            ReviewRow(label = "Selected Source", value = sourceText)
        }
    }
}

@Composable
fun SprintReviewPanel(
    title: String,
    onEdit: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    SprintPanel {
        Column(modifier = Modifier.padding(spacing.panelPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textActionAccent
                )
                Text(
                    text = stringResource(R.string.sprint_ui_edit_530164),
                    style = SprintTheme.typography.button,
                    color = colors.textActionAccent,
                    modifier = Modifier.clickable(onClick = onEdit)
                )
            }
            Spacer(modifier = Modifier.height(spacing.space8))
            content()
        }
    }
}

@Composable
fun ReviewRow(label: String, value: String) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = SprintTheme.typography.caption,
            color = colors.textSecondary
        )
        Text(
            text = value,
            style = SprintTheme.typography.caption,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
    }
}
