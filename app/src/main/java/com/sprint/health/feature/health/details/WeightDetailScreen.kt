package com.sprint.health.feature.health.details

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.data.repository.BodyWeightRecord
import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.feature.today.TodayUiState
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SPRINT_TYPOGRAPHY_SCALE_FACTOR
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeightDetailScreen(
    viewModel: WeightViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onShowSnackbar: (suspend (String, String?) -> Boolean)? = null
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()

    val numberFormat = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }
    val dateFormat = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val timeFormat = remember(locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    }

    fun handleDelete(record: BodyWeightRecord) {
        viewModel.deleteRecord(record)
        if (onShowSnackbar != null) {
            scope.launch {
                val weightStr = "${numberFormat.format(record.displayValue(uiState.selectedUnit))} ${uiState.selectedUnit.symbol}"
                val undone = onShowSnackbar("Deleted $weightStr measurement", "Undo")
                if (undone) {
                    viewModel.undoDelete()
                }
            }
        }
    }

    HealthDetailScaffold(
        title = stringResource(R.string.sprint_ui_body_weight_f0d2d4),
        category = "Daily wellness",
        onBack = onBack,
        isDevelopment = false,
        modifier = modifier
    ) {
        // Unit Selector Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.sprint_ui_display_unit_a6e011),
                style = SprintTheme.typography.componentTitle,
                color = colors.textSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WeightUnitPill(
                    label = "kg",
                    isSelected = uiState.selectedUnit == WeightUnit.KG,
                    onClick = { viewModel.setUnit(WeightUnit.KG) }
                )
                WeightUnitPill(
                    label = "lbs",
                    isSelected = uiState.selectedUnit == WeightUnit.LBS,
                    onClick = { viewModel.setUnit(WeightUnit.LBS) }
                )
            }
        }

        val latest = uiState.latestRecord
        if (latest != null) {
            val prevRecord = uiState.records.getOrNull(1)
            val delta = if (prevRecord != null) {
                latest.displayValue(uiState.selectedUnit) - prevRecord.displayValue(uiState.selectedUnit)
            } else null

            // Hero Metric Panel
            SprintGlassCard(hero = true) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(space.space8)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.categoryRecoveryContainer)
                                .border(1.dp, colors.divider, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SprintIcon(SprintIcons.Weight, tint = colors.categoryRecovery, size = 18.dp)
                        }
                        Text(
                            text = stringResource(R.string.sprint_ui_latest_recorded_weight_79fcf4),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(space.space4)
                        ) {
                            Text(
                                text = numberFormat.format(latest.displayValue(uiState.selectedUnit)),
                                modifier = Modifier.alignByBaseline(),
                                style = SprintTheme.typography.heroActivityNumber,
                                color = colors.textPrimary
                            )
                            Text(
                                text = uiState.selectedUnit.symbol,
                                style = SprintTheme.typography.metricUnit,
                                color = colors.textSecondary,
                                modifier = Modifier.alignByBaseline()
                            )
                        }

                        if (delta != null) {
                            val sign = if (delta > 0) "+" else ""
                            val deltaText = "$sign${numberFormat.format(delta)} ${uiState.selectedUnit.symbol}"
                            Box(
                                modifier = Modifier
                                    .clip(SprintTheme.shapes.pill)
                                    .background(colors.surfaceElevated)
                                    .border(1.dp, colors.divider, SprintTheme.shapes.pill)
                                    .padding(horizontal = space.space12, vertical = space.space4)
                            ) {
                                Text(
                                    text = deltaText,
                                    style = SprintTheme.typography.badge,
                                    color = if (delta < 0) colors.categoryRecovery else if (delta > 0) colors.statusWarning else colors.textSecondary
                                )
                            }
                        }
                    }

                    val zone = ZoneId.systemDefault()
                    val measuredLocal = latest.measuredAt.atZone(zone)
                    val dateText = latest.measurementDate.format(dateFormat)
                    val timeText = measuredLocal.toLocalTime().format(timeFormat)
                    Text(
                        text = "Measured $dateText at $timeText",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    if (!latest.note.isNullOrBlank()) {
                        Text(
                            text = "Note: ${latest.note}",
                            style = SprintTheme.typography.body,
                            color = colors.textPrimary
                        )
                    }

                    SprintPrimaryButton(
                        label = stringResource(R.string.sprint_ui_log_weight_b0a847),
                        onClick = { viewModel.openAddSheet() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Weight Trends & Historical Visualization
            Spacer(Modifier.height(space.space4))
            SprintSectionHeader(stringResource(R.string.sprint_ui_weight_trends_1a188f))
            BodyWeightHistoryChart(
                records = uiState.records,
                unit = uiState.selectedUnit,
                locale = locale
            )

            // Measurement Records
            SprintSectionHeader(stringResource(R.string.sprint_ui_measurement_history_8e6ffd))
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    uiState.records.forEachIndexed { index, record ->
                        val zone = ZoneId.systemDefault()
                        val localTime = record.measuredAt.atZone(zone).toLocalTime().format(timeFormat)
                        val localDate = record.measurementDate.format(dateFormat)
                        val displayWeight = numberFormat.format(record.displayValue(uiState.selectedUnit))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$displayWeight ${uiState.selectedUnit.symbol}",
                                    style = SprintTheme.typography.componentTitle,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$localDate · $localTime",
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                                if (!record.note.isNullOrBlank()) {
                                    Text(
                                        text = record.note,
                                        style = SprintTheme.typography.caption,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(space.space4),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SprintIconButton(
                                    icon = SprintIcons.Edit,
                                    label = "Edit weight measurement taken on $localDate",
                                    onClick = { viewModel.openEditSheet(record) }
                                )
                                SprintIconButton(
                                    icon = SprintIcons.Trash,
                                    label = "Delete weight measurement taken on $localDate",
                                    onClick = { handleDelete(record) }
                                )
                            }
                        }

                        if (index < uiState.records.size - 1) {
                            SprintDivider()
                        }
                    }
                }
            }

            // About Weight
            SprintSectionHeader(stringResource(R.string.sprint_ui_about_weight_tracking_68f8bb))
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        stringResource(R.string.sprint_ui_true_weight_trends_02bc8e),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_body_weight_fluctuates_daily_by_1_2_due__d3c655),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            // Empty State
            SprintGlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = space.space24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    SprintIcon(SprintIcons.Weight, tint = colors.textSecondary, size = 32.dp)
                    Text(
                        stringResource(R.string.sprint_ui_no_weight_records_9644af),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary
                    )
                    Text(
                        stringResource(R.string.sprint_ui_manually_log_your_body_weight_to_track_c_02d768),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = space.space16)
                    )
                    Spacer(Modifier.height(space.space8))
                    SprintPrimaryButton(
                        label = stringResource(R.string.sprint_ui_log_weight_b0a847),
                        onClick = { viewModel.openAddSheet() }
                    )
                }
            }

            // About Weight
            SprintSectionHeader(stringResource(R.string.sprint_ui_about_weight_tracking_68f8bb))
            SprintGlassCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        stringResource(R.string.sprint_ui_true_weight_trends_02bc8e),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.sprint_ui_body_weight_fluctuates_daily_by_1_2_due__d3c655),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // Add / Edit Modal Bottom Sheet
        if (uiState.isSheetOpen) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { viewModel.dismissSheet() },
                sheetState = sheetState,
                containerColor = colors.surface,
                contentColor = colors.textPrimary
            ) {
                WeightEntrySheet(
                    editingRecord = uiState.editingRecord,
                    currentUnit = uiState.selectedUnit,
                    inlineError = uiState.inlineError,
                    onDismiss = { viewModel.dismissSheet() },
                    onSave = { value, unit, date, time, note, isWeightModified ->
                        viewModel.saveMeasurement(value, unit, date, time, note, isWeightModified)
                    }
                )
            }
        }
    }
}

/**
 * Backward-compatible overload for demo mode and legacy callers.
 */
@Composable
fun WeightDetailScreen(
    state: TodayUiState,
    isDevelopment: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val demoViewModel = remember { WeightViewModel() }
    WeightDetailScreen(
        viewModel = demoViewModel,
        onBack = onBack,
        modifier = modifier
    )
}

@Composable
private fun WeightUnitPill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    Box(
        modifier = Modifier
            .sizeIn(minWidth=48.dp,minHeight=48.dp)
            .clip(SprintTheme.shapes.pill)
            .background(if (isSelected) colors.brandAccent else colors.surfaceElevated)
            .selectable(selected=isSelected,role=Role.RadioButton,onClick=onClick)
            .padding(horizontal = space.space12, vertical = space.space4),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SprintTheme.typography.caption,
            color = if (isSelected) colors.onBrandAccent else colors.textSecondary,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun BodyWeightHistoryChart(
    records: List<BodyWeightRecord>,
    unit: WeightUnit,
    locale: Locale
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val numberFormat = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }

    // Group by measurementDate and take latest per day (by measuredAt descending)
    val dailyPoints = remember(records) {
        records
            .groupBy { it.measurementDate }
            .mapValues { (_, dayRecords) ->
                dayRecords.maxByOrNull { it.measuredAt }!!
            }
            .values
            .sortedBy { it.measurementDate }
            .takeLast(7)
    }

    if (dailyPoints.isEmpty()) {
        SprintGlassCard {
            Text(
                text = stringResource(R.string.sprint_ui_no_recorded_measurements_for_historical__e03dd8),
                style = SprintTheme.typography.caption,
                color = colors.textSecondary
            )
        }
        return
    }

    val minVal = dailyPoints.minOf { it.displayValue(unit) }
    val maxVal = dailyPoints.maxOf { it.displayValue(unit) }
    val range = (maxVal - minVal).coerceAtLeast(0.5)

    val earliest = dailyPoints.firstOrNull()
    val latest = dailyPoints.lastOrNull()
    val delta = if (dailyPoints.size >= 2 && earliest != null && latest != null) {
        latest.displayValue(unit) - earliest.displayValue(unit)
    } else null

    SprintGlassCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
                    Text(stringResource(R.string.sprint_ui_range_a16c5b), style = SprintTheme.typography.caption, color = colors.textSecondary)
                    Text(
                        text = "${numberFormat.format(minVal)} – ${numberFormat.format(maxVal)} ${unit.symbol}",
                        style = SprintTheme.typography.secondaryMetric,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Last ${dailyPoints.size} recorded day${if (dailyPoints.size > 1) "s" else ""}",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }

                if (delta != null) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(space.space4)
                    ) {
                        Text(stringResource(R.string.sprint_ui_period_change_315f5c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                        val sign = if (delta > 0) "+" else ""
                        Text(
                            text = "$sign${numberFormat.format(delta)} ${unit.symbol}",
                            style = SprintTheme.typography.secondaryMetric,
                            color = colors.categoryRecovery
                        )
                        Text(
                            text = "vs earliest (${numberFormat.format(earliest?.displayValue(unit) ?: 0.0)} ${unit.symbol})",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.sprint_ui_single_measurement_408e93),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }

            // Chart Bars
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .padding(vertical = space.space8),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                dailyPoints.forEach { pt ->
                    val displayVal = pt.displayValue(unit)
                    val dayLabel = pt.measurementDate.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                    val fraction = if (range > 0) ((displayVal - minVal) / range).toFloat() else 0.5f
                    val barHeight = (28 + fraction * 42).dp

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = numberFormat.format(displayVal),
                            style = SprintTheme.typography.captionMicro,
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(space.space4))
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(barHeight)
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.categoryRecovery)
                        )
                        Spacer(Modifier.height(space.space8))
                        Text(
                            text = dayLabel,
                            style = SprintTheme.typography.caption,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.sprint_ui_aggregation_latest_measurement_of_each_d_61582f),
                style = SprintTheme.typography.caption,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun WeightEntrySheet(
    editingRecord: BodyWeightRecord?,
    currentUnit: WeightUnit,
    inlineError: String?,
    onDismiss: () -> Unit,
    onSave: (Double, WeightUnit, LocalDate, LocalTime, String?, Boolean) -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val today = remember { LocalDate.now() }
    val now = remember { LocalTime.now() }
    val dateFormat = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    val timeFormat = remember(locale) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    }

    var unit by remember { mutableStateOf(currentUnit) }
    var text by remember {
        mutableStateOf(
            editingRecord?.let {
                val value = it.displayValue(unit)
                String.format(Locale.US, "%.1f", value)
            } ?: ""
        )
    }
    var isWeightModified by remember { mutableStateOf(editingRecord == null) }
    var note by remember { mutableStateOf(editingRecord?.note ?: "") }
    var selectedDate by remember { mutableStateOf(editingRecord?.measurementDate ?: today) }
    var selectedTime by remember {
        mutableStateOf(
            editingRecord?.measuredAt?.atZone(ZoneId.systemDefault())?.toLocalTime() ?: now
        )
    }

    val parsed = remember(text) {
        WeightViewModel.parseWeightInput(text)
    }

    val zone = remember { ZoneId.systemDefault() }
    val isFuture = remember(selectedDate, selectedTime) {
        val instant = LocalDateTime.of(selectedDate, selectedTime).atZone(zone).toInstant()
        instant.isAfter(Instant.now().plusSeconds(300))
    }

    val isValid = remember(parsed, isFuture, isWeightModified, editingRecord, unit) {
        if (isFuture) false
        else if (editingRecord != null && !isWeightModified) true
        else if (parsed == null) false
        else {
            val grams = WeightUnit.displayValueToGrams(parsed, unit)
            grams in BodyWeightRecord.MIN_WEIGHT_GRAMS..BodyWeightRecord.MAX_WEIGHT_GRAMS
        }
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .navigationBarsPadding()
            .imePadding()
            .padding(bottom = space.space16),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (editingRecord != null) "Edit weight measurement" else "Log body weight",
                style = SprintTheme.typography.sectionHeading,
                color = colors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(space.space4)) {
                WeightUnitPill(
                    label = "kg",
                    isSelected = unit == WeightUnit.KG,
                    onClick = {
                        if (unit != WeightUnit.KG) {
                            val cur = parsed
                            if (cur != null) {
                                val inGrams = WeightUnit.displayValueToGrams(cur, unit)
                                val newKg = WeightUnit.gramsToDisplayValue(inGrams, WeightUnit.KG)
                                text = String.format(Locale.US, "%.1f", newKg)
                                isWeightModified = true
                            }
                            unit = WeightUnit.KG
                        }
                    }
                )
                WeightUnitPill(
                    label = "lbs",
                    isSelected = unit == WeightUnit.LBS,
                    onClick = {
                        if (unit != WeightUnit.LBS) {
                            val cur = parsed
                            if (cur != null) {
                                val inGrams = WeightUnit.displayValueToGrams(cur, unit)
                                val newLbs = WeightUnit.gramsToDisplayValue(inGrams, WeightUnit.LBS)
                                text = String.format(Locale.US, "%.1f", newLbs)
                                isWeightModified = true
                            }
                            unit = WeightUnit.LBS
                        }
                    }
                )
            }
        }

        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                if (input.all { it.isDigit() || it == '.' || it == ',' } &&
                    input.count { it == '.' || it == ',' } <= 1) {
                    text = input
                    isWeightModified = true
                }
            },
            label = { Text("Weight (${unit.symbol})") },
            placeholder = { Text(if (unit == WeightUnit.KG) "e.g. 74.5" else "e.g. 164.2") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = text.isNotEmpty() && !isValid,
            supportingText = {
                val minDisplay = WeightUnit.format(WeightUnit.gramsToDisplayValue(BodyWeightRecord.MIN_WEIGHT_GRAMS, unit), unit, locale)
                val maxDisplay = WeightUnit.format(WeightUnit.gramsToDisplayValue(BodyWeightRecord.MAX_WEIGHT_GRAMS, unit), unit, locale)
                if (text.isNotEmpty() && !isValid) {
                    Text("Enter a value between $minDisplay and $maxDisplay", color = colors.statusError)
                } else {
                    Text("Valid range: $minDisplay – $maxDisplay")
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.categoryRecovery,
                unfocusedBorderColor = colors.controlBorder,
                cursorColor = colors.categoryRecovery,
                focusedLabelColor = colors.categoryRecovery,
                unfocusedLabelColor = colors.textSecondary
            )
        )

        // Date selection
        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
            Text(stringResource(R.string.sprint_ui_measurement_date_91a1ba), style = SprintTheme.typography.caption, color = colors.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(space.space8)) {
                    FilterChip(
                        selected = selectedDate == today,
                        onClick = { selectedDate = today },
                        label = { Text(stringResource(R.string.sprint_ui_today_24345a)) }
                    )
                    FilterChip(
                        selected = selectedDate == today.minusDays(1),
                        onClick = { selectedDate = today.minusDays(1) },
                        label = { Text(stringResource(R.string.sprint_ui_yesterday_da2483)) }
                    )
                }

                // Date Stepper
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space4)
                ) {
                    SprintIconButton(
                        icon = SprintIcons.Back,
                        label = stringResource(R.string.sprint_ui_previous_day_e2b6b0),
                        onClick = { selectedDate = selectedDate.minusDays(1) }
                    )
                    Text(
                        text = selectedDate.format(dateFormat),
                        style = SprintTheme.typography.caption,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    SprintIconButton(
                        icon = SprintIcons.ChevronEnd,
                        label = stringResource(R.string.sprint_ui_next_day_38f859),
                        onClick = { if (selectedDate.isBefore(today)) selectedDate = selectedDate.plusDays(1) },
                        enabled = selectedDate.isBefore(today)
                    )
                }
            }
        }

        // Time selection
        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.sprint_ui_measurement_time_58988c), style = SprintTheme.typography.caption, color = colors.textSecondary)
                Text(
                    text = selectedTime.format(timeFormat),
                    style = SprintTheme.typography.caption,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedDate == today && Math.abs(selectedTime.toSecondOfDay() - now.toSecondOfDay()) < 120,
                    onClick = {
                        selectedDate = today
                        selectedTime = LocalTime.now()
                    },
                    label = { Text(stringResource(R.string.sprint_ui_now_e3b820)) }
                )
                FilterChip(
                    selected = selectedTime == LocalTime.of(8, 0),
                    onClick = { selectedTime = LocalTime.of(8, 0) },
                    label = { Text(stringResource(R.string.sprint_ui_8_00_am_89543e)) }
                )
                FilterChip(
                    selected = selectedTime == LocalTime.of(20, 0),
                    onClick = { selectedTime = LocalTime.of(20, 0) },
                    label = { Text(stringResource(R.string.sprint_ui_8_00_pm_4e7e0b)) }
                )
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space4)
                ) {
                    SprintIconButton(
                        icon = SprintIcons.Back,
                        label = stringResource(R.string.sprint_ui_subtract_1_hour_89c095),
                        onClick = { selectedTime = selectedTime.minusHours(1) }
                    )
                    Text(stringResource(R.string.sprint_ui_1h_e9c9f7), style = SprintTheme.typography.caption, color = colors.textSecondary)
                    SprintIconButton(
                        icon = SprintIcons.ChevronEnd,
                        label = stringResource(R.string.sprint_ui_add_1_hour_57f70d),
                        onClick = {
                            val candidate = selectedTime.plusHours(1)
                            val instant = LocalDateTime.of(selectedDate, candidate).atZone(zone).toInstant()
                            if (!instant.isAfter(Instant.now().plusSeconds(300))) {
                                selectedTime = candidate
                            }
                        },
                        enabled = !LocalDateTime.of(selectedDate, selectedTime.plusHours(1)).atZone(zone).toInstant().isAfter(Instant.now().plusSeconds(300))
                    )
                }
            }
        }

        if (isFuture) {
            Text(
                stringResource(R.string.sprint_ui_measurement_time_cannot_be_in_the_future_632593),
                color = colors.statusError,
                style = SprintTheme.typography.caption
            )
        }

        // Optional Note Input
        OutlinedTextField(
            value = note,
            onValueChange = { if (it.length <= BodyWeightRecord.MAX_NOTE_LENGTH) note = it },
            label = { Text(stringResource(R.string.sprint_ui_optional_note_9873e5)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_e_g_morning_weigh_in_post_run_58e97e)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.categoryRecovery,
                unfocusedBorderColor = colors.controlBorder,
                cursorColor = colors.categoryRecovery,
                focusedLabelColor = colors.categoryRecovery,
                unfocusedLabelColor = colors.textSecondary
            )
        )

        if (inlineError != null) {
            Text(inlineError, color = colors.statusError, style = SprintTheme.typography.caption)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            SprintSecondaryButton(stringResource(R.string.sprint_ui_cancel_77dfd2), onDismiss, Modifier.weight(1f))
            SprintPrimaryButton(
                label = if (editingRecord != null) "Save changes" else "Save weight",
                onClick = {
                    val finalVal = parsed ?: editingRecord?.displayValue(unit) ?: 0.0
                    onSave(finalVal, unit, selectedDate, selectedTime, note, isWeightModified)
                },
                modifier = Modifier.weight(1f),
                enabled = isValid
            )
        }
    }
}
