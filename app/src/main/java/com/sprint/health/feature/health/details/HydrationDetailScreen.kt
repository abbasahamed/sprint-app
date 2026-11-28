package com.sprint.health.feature.health.details

import com.sprint.health.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sprint.health.data.repository.MAX_HYDRATION_ENTRY_ML
import com.sprint.health.data.repository.MAX_HYDRATION_GOAL_ML
import com.sprint.health.data.repository.MIN_HYDRATION_ENTRY_ML
import com.sprint.health.data.repository.MIN_HYDRATION_GOAL_ML
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HydrationDetailScreen(
    viewModel: HydrationViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onShowSnackbar: (suspend (message: String, actionLabel: String?) -> Boolean)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val locale = LocalConfiguration.current.locales[0]
    val colors = SprintTheme.colors
    val haptic = com.sprint.health.ui.theme.rememberSprintHaptic()
    val context = androidx.compose.ui.platform.LocalContext.current
    val space = SprintTheme.spacing

    val numberFormat = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
    }
    val dateFormat = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val timeFormat = remember(locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    }

    var showCustomIntakeDialog by remember { mutableStateOf(false) }
    var showGoalSheet by remember { mutableStateOf(false) }

    fun handleAdd(amount: Int) {
        val entryId = viewModel.addIntake(amount)
        if (entryId != null) haptic(com.sprint.health.ui.theme.SprintHaptic.Confirmation)
        if (entryId != null && onShowSnackbar != null) {
            scope.launch {
                val undone = onShowSnackbar(context.getString(R.string.sprint_water_added, amount), context.getString(R.string.sprint_undo))
                if (undone) viewModel.undoAdd(entryId)
            }
        }
    }

    fun handleDelete(id: String, amount: Int) {
        val deleted = uiState.entries.find { it.id == id }
        viewModel.deleteIntake(id)
        if (deleted != null && onShowSnackbar != null) {
            scope.launch {
                val undone = onShowSnackbar(context.getString(R.string.sprint_water_removed, amount), context.getString(R.string.sprint_undo))
                if (undone) viewModel.undoDelete(deleted)
            }
        }
    }

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_hydration_bdfb04),
        category = "Daily wellness",
        onBack = onBack,
        isDevelopment = uiState.isDevelopment,
        modifier = modifier
    ) {
        // 1. Compact Date Navigation
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SprintIconButton(
                icon = SprintIcons.Back,
                label = stringResource(R.string.sprint_ui_previous_day_e2b6b0),
                onClick = { viewModel.selectDate(uiState.selectedDate.minusDays(1)) }
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (uiState.selectedDate == uiState.today) "Today" else uiState.selectedDate.format(dateFormat),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (uiState.selectedDate != uiState.today) {
                    Text(
                        text = stringResource(R.string.sprint_ui_tap_to_return_to_today_6f5a4e),
                        style = SprintTheme.typography.caption,
                        color = colors.textActionAccent,
                        modifier = Modifier.clickable(role = Role.Button) { viewModel.selectDate(uiState.today) }
                    )
                }
            }

            SprintIconButton(
                icon = SprintIcons.ChevronEnd,
                label = stringResource(R.string.sprint_ui_next_day_38f859),
                onClick = { viewModel.selectDate(uiState.selectedDate.plusDays(1)) },
                enabled = uiState.selectedDate < uiState.today
            )
        }

        // 2. Hero Intake Panel
        val currentMl = uiState.totalIntakeMl
        val goalMl = uiState.goalMl
        val goalL = numberFormat.format(goalMl / 1000.0)

        SprintGlassCard(hero = true) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val label: @Composable (Modifier) -> Unit = { labelModifier ->
                        Row(labelModifier, verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(space.space8)) {
                            Box(Modifier.size(32.dp).clip(CircleShape).background(colors.categoryHydrationContainer),
                                contentAlignment = Alignment.Center) {
                                SprintIcon(SprintIcons.Hydration, tint = colors.categoryHydration, size = 18.dp)
                            }
                            Text(
                                if (uiState.selectedDate == uiState.today) "Today's water intake" else "Water intake",
                                modifier = Modifier.weight(1f),
                                style = SprintTheme.typography.componentTitle, color = colors.textSecondary
                            )
                        }
                    }
                    val edit: @Composable () -> Unit = {
                        SprintTextAction(stringResource(R.string.sprint_ui_edit_goal_2a9e72), { showGoalSheet = true })
                    }
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f || maxWidth < 300.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                            label(Modifier.fillMaxWidth())
                            edit()
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(space.space8)) {
                            label(Modifier.weight(1f))
                            edit()
                        }
                    }
                }

                if (currentMl != null) {
                    val currentL = numberFormat.format(currentMl / 1000.0)
                    val progressPercent = ((currentMl.toFloat() / goalMl.toFloat()) * 100).toInt().coerceAtLeast(0)

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(
                            text = currentL,
                            modifier = Modifier.alignByBaseline(),
                            style = SprintTheme.typography.heroActivityNumber,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "L / $goalL L",
                            style = SprintTheme.typography.metricUnit,
                            color = colors.textSecondary,
                            modifier = Modifier.alignByBaseline()
                        )
                    }

                    Spacer(Modifier.height(space.space8))
                    SprintLinearProgress(
                        fraction = (currentMl.toFloat() / goalMl.toFloat()),
                        color = colors.categoryHydration
                    )
                    Spacer(Modifier.height(space.space8))

                    Text(
                        text = stringResource(R.string.sprint_daily_progress, progressPercent),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(
                            text = "—",
                            modifier = Modifier.alignByBaseline(),
                            style = SprintTheme.typography.heroActivityNumber,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "L / $goalL L",
                            style = SprintTheme.typography.metricUnit,
                            color = colors.textSecondary,
                            modifier = Modifier.alignByBaseline()
                        )
                    }

                    Spacer(Modifier.height(space.space8))
                    SprintLinearProgress(
                        fraction = null,
                        color = colors.categoryHydration
                    )
                    Spacer(Modifier.height(space.space8))

                    Text(
                        text = stringResource(R.string.sprint_ui_no_hydration_recorded_for_this_date_dcf6d2),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }

                SprintDivider()

                // Two columns leave enough room for complete labels at normal and large fonts.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                    verticalArrangement = Arrangement.spacedBy(space.space8),
                    maxItemsInEachRow = 2
                ) {
                    Box(Modifier.weight(1f)) {
                        SprintSecondaryButton(
                            label = stringResource(R.string.sprint_ui_150_ml_b146b0),
                            onClick = { handleAdd(150) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        SprintSecondaryButton(
                            label = stringResource(R.string.sprint_ui_250_ml_3331ae),
                            onClick = { handleAdd(250) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        SprintSecondaryButton(
                            label = stringResource(R.string.sprint_ui_500_ml_9452ec),
                            onClick = { handleAdd(500) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        SprintSecondaryButton(
                            label = stringResource(R.string.sprint_ui_custom_081ae3),
                            onClick = { showCustomIntakeDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // 3. Logged Entries Section
        SprintSectionHeader(if (uiState.selectedDate == uiState.today) "Today's log" else "Daily log")
        if (uiState.entries.isEmpty()) {
            SprintGlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = space.space24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    SprintIcon(SprintIcons.Hydration, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_hydration_records_e8d808),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_hydration_logs_will_appear_as_water_inta_1330c7),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    uiState.entries.forEachIndexed { index, entry ->
                        if (index > 0) SprintDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = space.space4),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "${entry.amountMl} mL",
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = entry.consumedAt.atZone(ZoneId.systemDefault()).format(timeFormat),
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                            }

                            SprintIconButton(
                                icon = SprintIcons.Trash,
                                label = "Delete ${entry.amountMl} mL entry",
                                onClick = { handleDelete(entry.id, entry.amountMl) }
                            )
                        }
                    }
                }
            }
        }

        // 4. About Hydration
        SprintSectionHeader(stringResource(R.string.sprint_ui_about_hydration_6253e4))
        SprintGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.space8)
            ) {
                Text(
                    stringResource(R.string.sprint_ui_daily_fluid_balance_b65d15),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.sprint_ui_maintaining_optimal_hydration_supports_m_cc049f),
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            }
        }
    }

    if (showCustomIntakeDialog) {
        CustomHydrationSheet(
            onDismiss = { showCustomIntakeDialog = false },
            onAdd = { amount ->
                showCustomIntakeDialog = false
                handleAdd(amount)
            }
        )
    }

    if (showGoalSheet) {
        HydrationGoalSheet(
            currentGoalMl = uiState.goalMl,
            onDismiss = { showGoalSheet = false },
            onSave = { targetMl ->
                if (viewModel.setGoal(targetMl)) {
                    showGoalSheet = false
                }
            }
        )
    }
}

/** Legacy signature for backwards compatibility. */
@Composable
fun HydrationDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onAddHydration: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val m = state.measurements
    val locale = LocalConfiguration.current.locales[0]
    val numberFormat = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 2
        }
    }

    val currentMl = m.hydrationMl
    val goalMl = m.hydrationGoalMl

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_hydration_bdfb04),
        category = "Daily wellness",
        onBack = onBack,
        isDevelopment = isDevelopment,
        modifier = modifier
    ) {
        if (currentMl != null) {
            val currentL = numberFormat.format(currentMl / 1000.0)
            val goalL = numberFormat.format(goalMl / 1000.0)
            val progressPercent = ((currentMl.toFloat() / goalMl.toFloat()) * 100).toInt().coerceAtLeast(0)

            SprintGlassCard(hero = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                    if (fontScale >= 1.3f) {
                        Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(space.space8)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(colors.categoryHydrationContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SprintIcon(SprintIcons.Hydration, tint = colors.categoryHydration, size = 18.dp)
                                }
                                Text(
                                    text = stringResource(R.string.sprint_ui_today_s_water_intake_9ec713),
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textSecondary
                                )
                            }
                            SprintSecondaryButton(
                                label = stringResource(R.string.sprint_ui_250_ml_3331ae),
                                onClick = onAddHydration
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(space.space8)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(colors.categoryHydrationContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SprintIcon(SprintIcons.Hydration, tint = colors.categoryHydration, size = 18.dp)
                                }
                                Text(
                                    text = stringResource(R.string.sprint_ui_today_s_water_intake_9ec713),
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textSecondary
                                )
                            }

                            SprintSecondaryButton(
                                label = stringResource(R.string.sprint_ui_250_ml_3331ae),
                                onClick = onAddHydration
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(
                            text = currentL,
                            modifier = Modifier.alignByBaseline(),
                            style = SprintTheme.typography.heroActivityNumber,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "L / $goalL L",
                            style = SprintTheme.typography.metricUnit,
                            color = colors.textSecondary,
                            modifier = Modifier.alignByBaseline()
                        )
                    }

                    Spacer(Modifier.height(space.space8))
                    SprintLinearProgress(
                        fraction = (currentMl.toFloat() / goalMl.toFloat()),
                        color = colors.categoryHydration
                    )
                    Spacer(Modifier.height(space.space8))

                    Text(
                        text = stringResource(R.string.sprint_daily_progress, progressPercent),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }

            SprintSectionHeader(stringResource(R.string.sprint_ui_today_s_log_de4f5a))
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    val baseEntries = mutableListOf(
                        Pair("8:30 AM", "250 ml · Morning hydration"),
                        Pair("11:15 AM", "500 ml · Water bottle"),
                        Pair("2:00 PM", "500 ml · Post-lunch water"),
                        Pair("4:45 PM", "500 ml · Afternoon hydration")
                    )
                    val additionalMl = (currentMl - 1750).coerceAtLeast(0)
                    if (additionalMl > 0) {
                        val extraAdds = additionalMl / 250
                        repeat(extraAdds) {
                            baseEntries.add(Pair("Just now", "250 ml · Quick add"))
                        }
                    }

                    baseEntries.forEach { (time, note) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                                Text(note, style = SprintTheme.typography.componentTitle, color = colors.textPrimary)
                                Text(time, style = SprintTheme.typography.caption, color = colors.textSecondary)
                            }
                            SprintIcon(SprintIcons.Check, tint = colors.categoryHydration, size = 16.dp)
                        }
                    }
                }
            }

            SprintSectionHeader(stringResource(R.string.sprint_ui_about_hydration_6253e4))
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        stringResource(R.string.sprint_ui_daily_fluid_balance_b65d15),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_maintaining_optimal_hydration_supports_m_cc049f),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = space.space24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    SprintIcon(SprintIcons.Hydration, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_hydration_records_e8d808),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_hydration_logs_will_appear_as_water_inta_1330c7),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomHydrationSheet(
    onDismiss: () -> Unit,
    onAdd: (Int) -> Unit
) {
    var text by remember { mutableStateOf("250") }
    val parsed = text.toIntOrNull()
    val isValid = parsed != null && parsed in MIN_HYDRATION_ENTRY_ML..MAX_HYDRATION_ENTRY_ML

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SprintTheme.colors.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = SprintTheme.spacing.space12)
                    .size(width = 36.dp, height = 4.dp)
                    .background(SprintTheme.colors.divider, SprintTheme.shapes.pill)
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SprintTheme.spacing.space24, vertical = SprintTheme.spacing.space16)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
                Text(
                    stringResource(R.string.sprint_ui_log_water_intake_a2b430),
                    style = SprintTheme.typography.sectionHeading,
                    color = SprintTheme.colors.textPrimary
                )
                Text(
                    stringResource(R.string.sprint_ui_enter_fluid_amount_in_milliliters_1_5_00_59f18f),
                    style = SprintTheme.typography.supportingLabel,
                    color = SprintTheme.colors.textSecondary
                )
            }

            // Quick Preset Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)
            ) {
                listOf(150, 250, 350, 500).forEach { preset ->
                    Box(Modifier.weight(1f)) {
                        SprintSecondaryButton(
                            label = "$preset",
                            onClick = { text = preset.toString() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.sprint_ui_volume_ml_9648a3)) },
                placeholder = { Text(stringResource(R.string.sprint_ui_e_g_250_898fdc)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = text.isNotEmpty() && !isValid,
                supportingText = {
                    if (text.isNotEmpty() && !isValid) {
                        Text(stringResource(R.string.sprint_ui_enter_a_volume_between_1_and_5_000_ml_75c70f), color = SprintTheme.colors.statusError)
                    } else {
                        Text(stringResource(R.string.sprint_ui_single_fluid_intake_volume_8c31dc))
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SprintTheme.colors.textPrimary,
                    unfocusedTextColor = SprintTheme.colors.textPrimary,
                    focusedBorderColor = SprintTheme.colors.categoryHydration,
                    unfocusedBorderColor = SprintTheme.colors.divider,
                    cursorColor = SprintTheme.colors.categoryHydration,
                    focusedLabelColor = SprintTheme.colors.categoryHydration,
                    unfocusedLabelColor = SprintTheme.colors.textSecondary
                )
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_cancel_77dfd2), onDismiss, Modifier.weight(1f))
                SprintPrimaryButton(stringResource(R.string.sprint_ui_log_intake_bb1931), { parsed?.let(onAdd) }, Modifier.weight(1f), enabled = isValid)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HydrationGoalSheet(
    currentGoalMl: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var text by remember(currentGoalMl) { mutableStateOf(currentGoalMl.toString()) }
    val parsed = text.toIntOrNull()
    val isValid = parsed != null && parsed in MIN_HYDRATION_GOAL_ML..MAX_HYDRATION_GOAL_ML

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SprintTheme.colors.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = SprintTheme.spacing.space12)
                    .size(width = 36.dp, height = 4.dp)
                    .background(SprintTheme.colors.divider, SprintTheme.shapes.pill)
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SprintTheme.spacing.space24, vertical = SprintTheme.spacing.space16)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
                Text(
                    stringResource(R.string.sprint_ui_daily_hydration_goal_3c39ae),
                    style = SprintTheme.typography.sectionHeading,
                    color = SprintTheme.colors.textPrimary
                )
                Text(
                    stringResource(R.string.sprint_ui_configurable_daily_target_100_10_000_ml_f5e049),
                    style = SprintTheme.typography.supportingLabel,
                    color = SprintTheme.colors.textSecondary
                )
            }

            // Quick Preset Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)
            ) {
                listOf(2000, 2500, 3000, 3500).forEach { preset ->
                    Box(Modifier.weight(1f)) {
                        SprintSecondaryButton(
                            label = "${preset / 1000.0}L",
                            onClick = { text = preset.toString() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.sprint_ui_daily_target_ml_b38268)) },
                placeholder = { Text(stringResource(R.string.sprint_ui_e_g_2500_0c2d8b)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = text.isNotEmpty() && !isValid,
                supportingText = {
                    if (text.isNotEmpty() && !isValid) {
                        Text(stringResource(R.string.sprint_ui_enter_a_target_between_100_and_10_000_ml_466373), color = SprintTheme.colors.statusError)
                    } else {
                        Text(stringResource(R.string.sprint_ui_default_recommended_athletic_target_is_2_c13b0e))
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SprintTheme.colors.textPrimary,
                    unfocusedTextColor = SprintTheme.colors.textPrimary,
                    focusedBorderColor = SprintTheme.colors.categoryHydration,
                    unfocusedBorderColor = SprintTheme.colors.divider,
                    cursorColor = SprintTheme.colors.categoryHydration,
                    focusedLabelColor = SprintTheme.colors.categoryHydration,
                    unfocusedLabelColor = SprintTheme.colors.textSecondary
                )
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_cancel_77dfd2), onDismiss, Modifier.weight(1f))
                SprintPrimaryButton(stringResource(R.string.sprint_ui_save_goal_10dc22), { parsed?.let(onSave) }, Modifier.weight(1f), enabled = isValid)
            }
        }
    }
}
