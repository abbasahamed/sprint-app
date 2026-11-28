package com.sprint.health.feature.profile

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.data.adoption.LegacyDataSummary
import com.sprint.health.data.auth.AuthSession
import com.sprint.health.data.auth.FitnessGoalIds
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.data.sync.ConflictResolution
import com.sprint.health.data.sync.SyncConflictInfo
import com.sprint.health.data.sync.SyncStatus
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    session: AuthSession?,
    profile: UserProfile?,
    isGuest: Boolean,
    onBack: () -> Unit,
    onNavigateToDataSources: () -> Unit,
    onSignOut: () -> Unit,
    onSignIn: () -> Unit,
    onUpdateProfile: ((UserProfile, UserProfile) -> Unit)? = null,
    isSyncEnabled: Boolean = false,
    syncStatus: SyncStatus = SyncStatus.IDLE,
    lastSyncTimestampEpochMs: Long? = null,
    pendingMutationsCount: Int = 0,
    conflicts: List<SyncConflictInfo> = emptyList(),
    onResolveConflict: ((SyncConflictInfo, ConflictResolution) -> Unit)? = null,
    onToggleSync: ((Boolean) -> Unit)? = null,
    onSyncNow: (() -> Unit)? = null,
    quarantinedMutationsCount: Int = 0,
    onRetryQuarantined: (() -> Unit)? = null,
    legacyDataSummary: LegacyDataSummary? = null,
    @Suppress("UNUSED_PARAMETER") isLegacyAdopted: Boolean = true,
    onAdoptLegacyData: (() -> Unit)? = null,
    onExportData: (() -> Unit)? = null,
    onDeleteAccount: (() -> Unit)? = null,
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
    showInitialSyncConsentDialog: Boolean = false,
    showInitialAdoptionDialog: Boolean = false,
    showInitialDeleteDialog: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var showSyncConsentDialog by rememberSaveable { mutableStateOf(showInitialSyncConsentDialog) }
    var showAdoptionConfirmDialog by rememberSaveable { mutableStateOf(showInitialAdoptionDialog) }
    var showDeleteAccountDialog by rememberSaveable { mutableStateOf(showInitialDeleteDialog) }

    // Editable name state
    var isEditingName by remember { mutableStateOf(false) }
    var editedName by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = spacing.screenHorizontalCompact)
            .verticalScroll(scrollState)
            .padding(top = spacing.space12, bottom = com.sprint.health.ui.components.rememberBottomBarClearance())
    ) {
        // Top Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_back_b52b36),
                onClick = onBack
            )
            Spacer(modifier = Modifier.width(spacing.space12))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sprint_ui_profile_ff4fc0),
                    style = SprintTheme.typography.screenTitle,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.sprint_ui_manage_your_personal_details_goals_and_p_42f0cd),
                    style = SprintTheme.typography.supportingLabel,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.space20))

        // ==============================================================================
        // 1. ACCOUNT IDENTITY
        // ==============================================================================
        SprintGlassCard(hero = true) {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space16)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(SquircleShape())
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.cardBorder, shape = SquircleShape()),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(
                            icon = R.drawable.sprint_profile,
                            tint = colors.brandAccent,
                            size = 32.dp
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val displayName = profile?.displayName ?: session?.email?.substringBefore("@") ?: "Sprint Athlete"
                        Text(
                            text = displayName,
                            style = SprintTheme.typography.componentTitle,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )

                        Spacer(modifier = Modifier.height(spacing.space4))

                        val email = session?.email ?: if (isGuest) "Guest athlete (offline mode)" else "Local Account"
                        Text(
                            text = email,
                            style = SprintTheme.typography.body,
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.space16))

                // Account Status Badge
                Row(
                    modifier = Modifier
                        .background(colors.surfaceElevated, shape = SprintTheme.shapes.controlSmall)
                        .padding(horizontal = spacing.space12, vertical = spacing.space8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    SprintIcon(
                        icon = if (session != null) R.drawable.sprint_shield else R.drawable.sprint_info,
                        tint = if (session != null) colors.categoryRecovery else colors.brandAccent,
                        size = 16.dp
                    )
                    Text(
                        text = stringResource(if (session != null) R.string.sprint_account_connection else R.string.sprint_guest_connection),
                        style = SprintTheme.typography.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (session != null) colors.categoryRecovery else colors.textPrimary
                    )
                }

                if (session != null) {
                    Spacer(modifier = Modifier.height(spacing.space8))
                    Text(
                        text = stringResource(R.string.sprint_account_private),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space24))

        // ==============================================================================
        // 2. PERSONAL DETAILS & BIOMETRICS
        // ==============================================================================
        Text(
            text = stringResource(R.string.sprint_ui_personal_details_58a927),
            style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.space12))

        SprintGlassCard {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                // Display Name Editable Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sprint_ui_display_name_8d6b34),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                        if (!isEditingName) {
                            Text(
                                text = profile?.displayName ?: "Sprint Athlete",
                                style = SprintTheme.typography.body,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        } else {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = editedName,
                                onValueChange = { editedName = it },
                                modifier = Modifier.fillMaxWidth(),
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

                    if (!isEditingName) {
                        SprintTextAction(
                            label = stringResource(R.string.sprint_ui_edit_530164),
                            onClick = {
                                editedName = profile?.displayName ?: ""
                                isEditingName = true
                            }
                        )
                    } else {
                        Row {
                            SprintTextAction(
                                label = stringResource(R.string.sprint_ui_save_efc007),
                                onClick = {
                                    if (profile != null && onUpdateProfile != null) {
                                        onUpdateProfile(profile, profile.copy(displayName = editedName.trim()))
                                    }
                                    isEditingName = false
                                }
                            )
                            SprintTextAction(
                                label = stringResource(R.string.sprint_ui_cancel_77dfd2),
                                onClick = { isEditingName = false }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(spacing.space12))

                val dobStr = profile?.dateOfBirth
                val age = profile?.calculatedAge
                val displayDob = if(dobStr!=null && age!=null) pluralStringResource(R.plurals.sprint_profile_age,age,dobStr,age) else stringResource(R.string.sprint_not_specified)
                com.sprint.health.ui.components.SprintLabeledValue(stringResource(R.string.sprint_ui_date_of_birth_133160),displayDob)
                Spacer(Modifier.height(spacing.space16))
                val isMetric=(profile?.preferredUnits ?: "METRIC")=="METRIC"
                val heightText=profile?.heightMm?.let {
                    if(isMetric) "%.1f cm".format(it/10.0) else "${(it/25.4/12).toInt()} ft ${(it/25.4%12).roundToInt()} in"
                } ?: stringResource(R.string.sprint_not_specified)
                com.sprint.health.ui.components.SprintLabeledValue(stringResource(R.string.sprint_ui_height_3f608b),heightText)
                Spacer(Modifier.height(spacing.space16))

                // Preferred Units Toggle
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_measurement_units_60fe5c),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                    Row(
                        modifier = Modifier
                            .clip(SprintTheme.shapes.pill)
                            .background(colors.surfaceElevated)
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val currentUnit = profile?.preferredUnits ?: "METRIC"
                        listOf("METRIC" to "cm/kg", "IMPERIAL" to "ft/lbs").forEach { (unitKey, label) ->
                            val isSelected = currentUnit == unitKey
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth=48.dp,minHeight=48.dp)
                                    .clip(SprintTheme.shapes.pill)
                                    .background(if (isSelected) colors.brandAccent else Color.Transparent)
                                    .clickable {
                                        if (!isSelected && profile != null && onUpdateProfile != null) {
                                            onUpdateProfile(profile, profile.copy(preferredUnits = unitKey))
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = SprintTheme.typography.caption,
                                    color = if (isSelected) colors.background else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space24))

        // ==============================================================================
        // 3. FITNESS GOALS & TARGETS
        // ==============================================================================
        Text(
            text = stringResource(R.string.sprint_ui_fitness_goals_targets_4c13ca),
            style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.space12))

        SprintGlassCard {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                // Goals List
                Text(
                    text = stringResource(R.string.sprint_ui_selected_fitness_goals_0582e1),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.space8))

                val goals = profile?.fitnessGoals.orEmpty()
                if (goals.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                    ) {
                        goals.take(3).forEach { goalId ->
                            val goalTitle = FitnessGoalIds.ALL.firstOrNull { it.id == goalId }?.title ?: goalId
                            Box(
                                modifier = Modifier
                                    .clip(SprintTheme.shapes.pill)
                                    .background(colors.surfaceElevated)
                                    .padding(horizontal = spacing.space12, vertical = spacing.space4)
                            ) {
                                Text(
                                    text = goalTitle,
                                    style = SprintTheme.typography.caption,
                                    color = colors.textActionAccent
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.sprint_ui_stay_active_default_4ffaa9),
                        style = SprintTheme.typography.body,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(spacing.space16))

                // Weekly Workout Target
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.sprint_ui_weekly_workout_target_001c51),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary,
                        // The label yields width so the value never wraps character by character.
                        modifier = Modifier.weight(1f, fill = false).padding(end = SprintTheme.spacing.space8)
                    )
                    val target = profile?.weeklyWorkoutTarget
                    val targetText = if (target != null && target > 0) "$target sessions/wk" else "No target"
                    Text(
                        text = targetText,
                        style = SprintTheme.typography.caption,
                        fontWeight = FontWeight.SemiBold,
                        // Orange is reserved for actions and progress, not for an absent setting.
                        color = if (target != null && target > 0) colors.textPrimary else colors.textSecondary
                    )
                }
            }
        }

        // ==============================================================================
        // 3B. LEGACY DATA ADOPTION (Conditional)
        // ==============================================================================
        if (session != null && legacyDataSummary != null && legacyDataSummary.hasDataToAdopt) {
            Spacer(modifier = Modifier.height(spacing.space24))

            Text(
                text = stringResource(R.string.sprint_ui_legacy_data_adoption_149b0a),
                style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            SprintGlassCard(hero = true) {
                Column(modifier = Modifier.padding(spacing.panelPadding)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space12)
                    ) {
                        SprintIcon(
                            icon = R.drawable.sprint_info,
                            tint = colors.brandAccent,
                            size = 24.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sprint_ui_local_fitness_records_found_1a7438),
                                style = SprintTheme.typography.componentTitle,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(spacing.space4))
                            Text(
                                text = "${legacyDataSummary.totalCount} unlinked fitness records exist from prior offline use on this device.",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space12))

                    Text(
                        text = "• ${legacyDataSummary.workoutSessionsCount} workouts · ${legacyDataSummary.weightEntriesCount} weights · ${legacyDataSummary.hydrationEntriesCount} hydration · ${legacyDataSummary.customRoutinesCount} routines",
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(spacing.space16))

                    SprintPrimaryButton(
                        label = "Adopt ${legacyDataSummary.totalCount} Records Into Account",
                        onClick = { showAdoptionConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space24))

        // ==============================================================================
        // 4. INTEGRATIONS & SENSORS
        // ==============================================================================
        Text(
            text = stringResource(R.string.sprint_ui_integrations_sensors_1877eb),
            style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.space12))

        SprintGlassCard(modifier = Modifier.clickable(onClick = onNavigateToDataSources)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.panelPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sprint_ui_data_sources_dadd6a),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(spacing.space4))
                    Text(
                        text = stringResource(R.string.sprint_ui_manage_health_connect_sync_and_phone_sen_deea5f),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
                SprintIcon(
                    icon = R.drawable.sprint_chevron_end,
                    tint = colors.textSecondary,
                    size = 20.dp
                )
            }
        }

        // ==============================================================================
        // 4B. CLOUD SYNCHRONIZATION
        // ==============================================================================
        if (session != null) {
            Spacer(modifier = Modifier.height(spacing.space24))

            Text(
                text = stringResource(R.string.sprint_ui_cloud_synchronization_fae334),
                style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            SprintGlassCard {
                Column(modifier = Modifier.padding(spacing.panelPadding)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space12)
                        ) {
                            SprintIconTile(
                                symbol = SprintSymbols.Cloud,
                                tileColor = if (isSyncEnabled) colors.brandAccent else colors.surfaceElevated,
                                iconTint = if (isSyncEnabled) Color.White else colors.textSecondary,
                                tileSize = 36.dp,
                                glyphSize = 20.dp
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.sprint_ui_cloud_sync_d997d8),
                                    style = SprintTheme.typography.componentTitle,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isSyncEnabled) "Enabled · Offline-first" else "Disabled · Local only",
                                    style = SprintTheme.typography.caption,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        // Toggle pill
                        Box(
                            modifier = Modifier
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.surfaceElevated)
                                .padding(2.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf(false to "OFF", true to "ON").forEach { (enabledOption, label) ->
                                    val isSelected = isSyncEnabled == enabledOption
                                    Box(
                                        modifier = Modifier
                                            .clip(SprintTheme.shapes.pill)
                                            .background(if (isSelected) colors.brandAccent else Color.Transparent)
                                            .clickable {
                                                if (enabledOption && !isSyncEnabled) {
                                                    showSyncConsentDialog = true
                                                } else if (!enabledOption && isSyncEnabled) {
                                                    onToggleSync?.invoke(false)
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = SprintTheme.typography.caption,
                                            color = if (isSelected) colors.background else colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isSyncEnabled) {
                        Spacer(modifier = Modifier.height(spacing.space16))

                        // Status Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated, shape = SprintTheme.shapes.controlSmall)
                                .padding(horizontal = spacing.space12, vertical = spacing.space8),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val (statusText, statusColor) = when (syncStatus) {
                                SyncStatus.SYNCING -> "Syncing changes..." to colors.brandAccent
                                SyncStatus.SUCCESS, SyncStatus.IDLE -> "Up to date" to colors.categoryRecovery
                                SyncStatus.OFFLINE -> "Offline · Changes queued" to colors.textSecondary
                                SyncStatus.ERROR -> "Sync error · Will retry" to colors.brandAccent
                                SyncStatus.DISABLED -> "Sync disabled" to colors.textSecondary
                            }
                            Text(
                                text = statusText,
                                style = SprintTheme.typography.caption,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )

                            val lastSyncText = lastSyncTimestampEpochMs?.let {
                                val instant = Instant.ofEpochMilli(it)
                                val local = instant.atZone(ZoneId.systemDefault())
                                local.format(DateTimeFormatter.ofPattern("HH:mm"))
                            }
                            Text(
                                text = if (lastSyncText != null) "Last: $lastSyncText" else "Never synced",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }

                        if (pendingMutationsCount > 0) {
                            Spacer(modifier = Modifier.height(spacing.space8))
                            Text(
                                text = "$pendingMutationsCount local mutations queued in outbox",
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }

                        if (quarantinedMutationsCount > 0) {
                            Spacer(modifier = Modifier.height(spacing.space8))
                            Text(
                                text = androidx.compose.ui.res.pluralStringResource(
                                    com.sprint.health.R.plurals.sync_held_items, quarantinedMutationsCount, quarantinedMutationsCount),
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(spacing.space8))
                            SprintSecondaryButton(
                                label = androidx.compose.ui.res.stringResource(com.sprint.health.R.string.sync_retry_held_items),
                                onClick = { onRetryQuarantined?.invoke() },
                                enabled = syncStatus != SyncStatus.SYNCING,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (conflicts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(spacing.space12))
                            for (conflict in conflicts) {
                                var pendingResolution by remember { mutableStateOf<ConflictResolution?>(null) }
                                var showConflictConfirmDialog by remember { mutableStateOf(false) }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.surfaceElevated, shape = SprintTheme.shapes.controlSmall)
                                        .padding(spacing.space12)
                                ) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Sync Conflict",
                                                style = SprintTheme.typography.caption,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.brandAccent
                                            )
                                            Spacer(modifier = Modifier.width(spacing.space8))
                                            Text(
                                                text = conflict.entityType,
                                                style = SprintTheme.typography.caption,
                                                color = colors.textSecondary
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(spacing.space4))
                                        Text(
                                            text = "Cloud data is newer or has conflicting changes. Choose how to resolve:",
                                            style = SprintTheme.typography.caption,
                                            color = colors.textSecondary
                                        )
                                        Spacer(modifier = Modifier.height(spacing.space12))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                                        ) {
                                            SprintSecondaryButton(
                                                label = "Keep Local",
                                                onClick = {
                                                    pendingResolution = ConflictResolution.KEEP_LOCAL
                                                    showConflictConfirmDialog = true
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                            SprintSecondaryButton(
                                                label = "Accept Cloud",
                                                onClick = {
                                                    pendingResolution = ConflictResolution.KEEP_REMOTE
                                                    showConflictConfirmDialog = true
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                if (showConflictConfirmDialog && pendingResolution != null) {
                                    AlertDialog(
                                        onDismissRequest = {
                                            showConflictConfirmDialog = false
                                            pendingResolution = null
                                        },
                                        title = {
                                            Text(
                                                text = if (pendingResolution == ConflictResolution.KEEP_LOCAL)
                                                    "Keep Local Changes?"
                                                else
                                                    "Accept Cloud Version?",
                                                style = SprintTheme.typography.sectionHeading,
                                                color = colors.textPrimary
                                            )
                                        },
                                        text = {
                                            Text(
                                                text = if (pendingResolution == ConflictResolution.KEEP_LOCAL)
                                                    "Warning: Your local changes will overwrite newer cloud data for ${conflict.entityType}. This action cannot be undone."
                                                else
                                                    "Your unpushed local changes for ${conflict.entityType} will be discarded and replaced with the latest cloud version.",
                                                style = SprintTheme.typography.body,
                                                color = colors.textSecondary
                                            )
                                        },
                                        confirmButton = {
                                            SprintPrimaryButton(
                                                label = "Confirm",
                                                onClick = {
                                                    val res = pendingResolution
                                                    showConflictConfirmDialog = false
                                                    pendingResolution = null
                                                    if (res != null) {
                                                        onResolveConflict?.invoke(conflict, res)
                                                    }
                                                }
                                            )
                                        },
                                        dismissButton = {
                                            SprintSecondaryButton(
                                                label = "Cancel",
                                                onClick = {
                                                    showConflictConfirmDialog = false
                                                    pendingResolution = null
                                                }
                                            )
                                        },
                                        containerColor = colors.surface,
                                        textContentColor = colors.textSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(spacing.space8))
                            }
                        }

                        Spacer(modifier = Modifier.height(spacing.space16))

                        SprintSecondaryButton(
                            label = if (syncStatus == SyncStatus.SYNCING) "Syncing..." else "Sync Now",
                            onClick = { onSyncNow?.invoke() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // ==============================================================================
        // 4C. DATA PORTABILITY & EXPORT
        // ==============================================================================
        Spacer(modifier = Modifier.height(spacing.space24))

        Text(
            text = stringResource(R.string.sprint_ui_data_portability_export_a82637),
            style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.space12))

        SprintGlassCard {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Text(
                    text = stringResource(R.string.sprint_ui_export_athletic_archive_2c23ce),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_download_a_portable_self_contained_json__8ab428),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.space16))
                SprintSecondaryButton(
                    label = stringResource(R.string.sprint_ui_export_my_data_json_ecdd4a),
                    onClick = { onExportData?.invoke() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.space24))

        // ==============================================================================
        // 5. SOVEREIGN ARCHITECTURE & DATA GUARANTEES
        // ==============================================================================
        Text(
            text = stringResource(R.string.sprint_ui_your_privacy_b6713c),
            style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(spacing.space12))

        SprintGlassCard {
            Column(modifier = Modifier.padding(spacing.panelPadding)) {
                Text(
                    text = stringResource(R.string.sprint_ui_data_protection_privacy_f52413),
                    style = SprintTheme.typography.componentTitle,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(spacing.space4))
                Text(
                    text = stringResource(R.string.sprint_ui_your_records_stay_separate_from_other_sp_a82945),
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(spacing.space12))
                Text(
                    text = stringResource(R.string.sprint_ui_sprint_v0_1_0_alpha_1_apache_license_2_0_fd2feb),
                    style = SprintTheme.typography.caption,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                )
            }
        }

        // ==============================================================================
        // 5B. DANGER ZONE
        // ==============================================================================
        if (session != null) {
            Spacer(modifier = Modifier.height(spacing.space24))

            Text(
                text = stringResource(R.string.sprint_ui_danger_zone_963a65),
                style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                color = colors.textActionAccent
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            SprintGlassCard {
                Column(modifier = Modifier.padding(spacing.panelPadding)) {
                    Text(
                        text = stringResource(R.string.sprint_ui_delete_account_1753c2),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(spacing.space4))
                    Text(
                        text = stringResource(R.string.sprint_ui_permanently_delete_your_account_its_clou_5f17b0),
                        style = SprintTheme.typography.caption,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(spacing.space16))
                    SprintSecondaryButton(
                        label = stringResource(R.string.sprint_ui_delete_account_ee1b9a),
                        onClick = { showDeleteAccountDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space32))

        // ==============================================================================
        // 6. SESSION ACTIONS
        // ==============================================================================
        if (session != null) {
            SprintSecondaryButton(
                label = stringResource(R.string.sprint_ui_sign_out_61fd08),
                onClick = { showSignOutDialog = true },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            SprintPrimaryButton(
                label = stringResource(R.string.sprint_ui_sign_in_or_register_a568bc),
                onClick = onSignIn,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // 1. Sign Out Confirmation Dialog
    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sprint_ui_sign_out_of_sprint_26163d),
                    style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sprint_ui_your_isolated_database_will_remain_safel_a1e8f1),
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                SprintPrimaryButton(
                    label = stringResource(R.string.sprint_ui_sign_out_61fd08),
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    }
                )
            },
            dismissButton = {
                SprintTextAction(
                    label = stringResource(R.string.sprint_ui_cancel_77dfd2),
                    onClick = { showSignOutDialog = false }
                )
            },
            containerColor = colors.surface,
            shape = SprintTheme.shapes.controlSmall
        )
    }

    // 2. Sync Consent Dialog
    if (showSyncConsentDialog) {
        AlertDialog(
            onDismissRequest = { showSyncConsentDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sprint_ui_enable_cloud_synchronization_8ce06f),
                    style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.sprint_ui_back_up_your_supported_fitness_records_a_a0b318),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                    Text(
                        text = stringResource(R.string.sprint_ui_health_connect_history_phone_step_record_c75ac1),
                        style = SprintTheme.typography.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
            },
            confirmButton = {
                SprintPrimaryButton(
                    label = stringResource(R.string.sprint_ui_enable_sync_915915),
                    onClick = {
                        showSyncConsentDialog = false
                        onToggleSync?.invoke(true)
                    }
                )
            },
            dismissButton = {
                SprintTextAction(
                    label = stringResource(R.string.sprint_ui_cancel_77dfd2),
                    onClick = { showSyncConsentDialog = false }
                )
            },
            containerColor = colors.surface,
            shape = SprintTheme.shapes.controlSmall
        )
    }

    // 3. Adoption Confirmation Dialog
    if (showAdoptionConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showAdoptionConfirmDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sprint_ui_adopt_local_fitness_data_485a45),
                    style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "Move ${legacyDataSummary?.totalCount ?: 0} eligible guest records into your account? Moved records are removed from guest storage. They sync only if you enable Cloud Sync.",
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                SprintPrimaryButton(
                    label = stringResource(R.string.sprint_ui_adopt_data_c975ab),
                    onClick = {
                        showAdoptionConfirmDialog = false
                        onAdoptLegacyData?.invoke()
                    }
                )
            },
            dismissButton = {
                SprintTextAction(
                    label = stringResource(R.string.sprint_ui_cancel_77dfd2),
                    onClick = { showAdoptionConfirmDialog = false }
                )
            },
            containerColor = colors.surface,
            shape = SprintTheme.shapes.controlSmall
        )
    }

    // 4. Account Deletion Confirmation Dialog
    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.sprint_ui_permanently_delete_account_3f2e8e),
                    style = SprintTheme.typography.sectionHeading,
            modifier = Modifier.semantics { heading() },
                    color = colors.textActionAccent
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.sprint_ui_are_you_sure_this_action_cannot_be_undon_45b69d),
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                SprintPrimaryButton(
                    label = stringResource(R.string.sprint_ui_delete_everything_facfb8),
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount?.invoke()
                    }
                )
            },
            dismissButton = {
                SprintTextAction(
                    label = stringResource(R.string.sprint_ui_cancel_77dfd2),
                    onClick = { showDeleteAccountDialog = false }
                )
            },
            containerColor = colors.surface,
            shape = SprintTheme.shapes.controlSmall
        )
    }
}
