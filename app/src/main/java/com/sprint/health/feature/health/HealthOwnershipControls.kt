package com.sprint.health.feature.health

import com.sprint.health.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.data.health.ownership.*
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.SprintTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Native Health Consent & Ownership Management experience.
 * Implements authoritative device-to-account boundaries, truthful consent dialogs,
 * non-identifying conflict states, and safe transition recovery.
 */
@Composable
fun HealthOwnershipControls(
    states: Map<DeviceHealthProvider, HealthOwnershipState>,
    onAuthorize: (DeviceHealthProvider, Boolean) -> Unit,
    onDisconnect: (DeviceHealthProvider, Boolean) -> Unit,
    onRetryStop: (Boolean) -> Unit,
    onDiscardLegacy: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Opens the provider's existing Android permission flow. The caller re-checks Sprint
     * ownership before launching it; this control never grants ownership by itself.
     */
    onRequestPermission: ((DeviceHealthProvider) -> Unit)? = null
) {
    var dialogData by remember { mutableStateOf<ConsentDialogState?>(null) }
    val context = LocalContext.current
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.space16)
    ) {
        DeviceHealthProvider.entries.forEach { provider ->
            val state = states[provider] ?: HealthOwnershipState.AuthorizationRequired
            val isHc = provider == DeviceHealthProvider.HealthConnect
            val providerName = if (isHc) "Health Connect" else "Sprint phone recording"
            val providerSubtitle = if (isHc) {
                "System health provider · Reads steps, sleep, distance, and calories"
            } else {
                "Hardware step sensor · Private on-device activity recording"
            }

            SprintPanel {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.panelPadding),
                    verticalArrangement = Arrangement.spacedBy(spacing.space12)
                ) {
                    // Header row: Provider title + Status badge
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.space8)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = providerName,
                                style = SprintTheme.typography.sectionHeading,
                                color = colors.textPrimary
                            )
                            Text(
                                text = providerSubtitle,
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(spacing.space8))
                        OwnershipStatusBadge(state)
                    }

                    // Ownership status description
                    Text(
                        text = ownershipDescription(state, context),
                        style = SprintTheme.typography.body,
                        color = if (state is HealthOwnershipState.TransferRequired) colors.statusError else colors.textPrimary
                    )

                    // Contextual privacy and boundary notice
                    when (state) {
                        is HealthOwnershipState.Authorized -> {
                            Text(
                                text = if (state.historical) {
                                    "Only this account can access the history you connect. Device data cannot identify who generated it."
                                } else {
                                    "Only activity after you connected this source is available to this account."
                                },
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                        is HealthOwnershipState.RecordingActive -> {
                            Text(
                                text = stringResource(R.string.sprint_ui_phone_steps_are_saved_on_this_device_for_e16a32),
                                style = SprintTheme.typography.caption,
                                color = colors.textSecondary
                            )
                        }
                        is HealthOwnershipState.TransferRequired -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.statusError.copy(alpha = 0.1f))
                                    .border(1.dp, colors.statusError.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                    .padding(spacing.space12)
                            ) {
                                Text(
                                    text = stringResource(R.string.sprint_ui_sign_in_to_the_account_that_connected_th_3cfcbf),
                                    style = SprintTheme.typography.caption,
                                    color = colors.statusError
                                )
                            }
                        }
                        else -> Unit
                    }

                    // Contextual Actions based on domain state
                    when (state) {
                        HealthOwnershipState.AuthorizationRequired,
                        HealthOwnershipState.Revoked,
                        HealthOwnershipState.HistoricalAuthorizationRequired -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(spacing.space8)
                            ) {
                                SprintPrimaryButton(
                                    label = stringResource(R.string.sprint_ui_authorize_new_activity_f381e6),
                                    onClick = {
                                        dialogData = ConsentDialogState(
                                            title = context.getString(R.string.sprint_health_consent_1, providerName),
                                            message = context.getString(R.string.sprint_health_consent_2, providerName),
                                            onConfirm = { onAuthorize(provider, false) }
                                        )
                                    }
                                )
                            }

                            if (state == HealthOwnershipState.Revoked) {
                                SprintTextAction(
                                    label = stringResource(R.string.sprint_ui_release_ownership_binding_bcd9c5),
                                    onClick = {
                                        dialogData = ConsentDialogState(
                                            title = context.getString(R.string.sprint_health_consent_3),
                                            message = context.getString(R.string.sprint_health_consent_4),
                                            onConfirm = { onDisconnect(provider, true) }
                                        )
                                    }
                                )
                            }

                            if (provider == DeviceHealthProvider.HealthConnect &&
                                state == HealthOwnershipState.AuthorizationRequired) {
                                SprintTextAction(
                                    label = stringResource(R.string.sprint_ui_request_historical_coverage_39de03),
                                    onClick = {
                                        dialogData = ConsentDialogState(
                                            title = context.getString(R.string.sprint_health_consent_5),
                                            message = context.getString(R.string.sprint_health_consent_6),
                                            onConfirm = { onAuthorize(provider, true) }
                                        )
                                    }
                                )
                            }
                        }

                        is HealthOwnershipState.Authorized,
                        is HealthOwnershipState.PartialCoverage,
                        is HealthOwnershipState.RecordingActive,
                        HealthOwnershipState.PermissionMissing -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(spacing.space8)
                            ) {
                                if (state == HealthOwnershipState.PermissionMissing && onRequestPermission != null) {
                                    SprintPrimaryButton(
                                        label = permissionRecoveryLabel(provider),
                                        onClick = { onRequestPermission(provider) }
                                    )
                                }
                                SprintSecondaryButton(
                                    label = stringResource(R.string.sprint_ui_disconnect_this_source_d19075),
                                    onClick = { onDisconnect(provider, false) }
                                )
                                SprintTextAction(
                                    label = stringResource(R.string.sprint_ui_release_ownership_binding_bcd9c5),
                                    onClick = {
                                        dialogData = ConsentDialogState(
                                            title = context.getString(R.string.sprint_health_consent_7),
                                            message = context.getString(R.string.sprint_health_consent_8),
                                            onConfirm = { onDisconnect(provider, true) }
                                        )
                                    }
                                )
                            }
                        }

                        HealthOwnershipState.TransitionPending -> {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.space8)) {
                                SprintPrimaryButton(
                                    label = stringResource(R.string.sprint_ui_retry_saving_and_stopping_e32b58),
                                    onClick = { onRetryStop(false) }
                                )
                                SprintTextAction(
                                    label = stringResource(R.string.sprint_ui_stop_without_saving_remainder_7c624a),
                                    onClick = {
                                        dialogData = ConsentDialogState(
                                            title = context.getString(R.string.sprint_health_consent_9),
                                            message = context.getString(R.string.sprint_health_consent_10),
                                            isDestructive = true,
                                            onConfirm = { onRetryStop(true) }
                                        )
                                    }
                                )
                            }
                        }

                        HealthOwnershipState.MigrationRequired -> {
                            SprintSecondaryButton(
                                label = stringResource(R.string.sprint_ui_resolve_old_subscription_a316fd),
                                onClick = {
                                    dialogData = ConsentDialogState(
                                        title = context.getString(R.string.sprint_health_consent_11),
                                        message = context.getString(R.string.sprint_health_consent_12),
                                        onConfirm = onDiscardLegacy
                                    )
                                }
                            )
                        }

                        else -> Unit
                    }
                }
            }
        }
    }

    // Native Material3 Confirmation & Consent Dialog
    dialogData?.let { data ->
        AlertDialog(
            onDismissRequest = { dialogData = null },
            title = {
                Text(
                    text = data.title,
                    style = SprintTheme.typography.sectionHeading,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = data.message,
                    style = SprintTheme.typography.body,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val action = data.onConfirm
                        dialogData = null
                        action()
                    }
                ) {
                    Text(
                        text = if (data.isDestructive) "Discard & stop" else "Confirm",
                        color = if (data.isDestructive) colors.statusError else colors.textActionAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { dialogData = null }) {
                    Text(stringResource(R.string.sprint_ui_cancel_77dfd2), color = colors.textSecondary)
                }
            },
            containerColor = colors.surfaceElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

/**
 * Visual badge indicating the explicit ownership and authorization state.
 */
@Composable
private fun OwnershipStatusBadge(state: HealthOwnershipState) {
    val context = LocalContext.current
    val colors = SprintTheme.colors
    val (label, bg, fg) = when (state) {
        is HealthOwnershipState.Authorized -> {
            if (state.historical) {
                Triple(context.getString(R.string.sprint_health_consent_13), colors.statusSuccess.copy(alpha = 0.15f), colors.statusSuccess)
            } else {
                Triple(context.getString(R.string.sprint_health_consent_14), colors.statusSuccess.copy(alpha = 0.15f), colors.statusSuccess)
            }
        }
        is HealthOwnershipState.RecordingActive -> {
            Triple(context.getString(R.string.sprint_health_consent_15), colors.textActionAccent.copy(alpha = 0.15f), colors.textActionAccent)
        }
        is HealthOwnershipState.PartialCoverage -> {
            Triple(context.getString(R.string.sprint_health_consent_16), colors.statusWarning.copy(alpha = 0.15f), colors.statusWarning)
        }
        HealthOwnershipState.AuthorizationRequired -> {
            Triple(context.getString(R.string.sprint_health_consent_17), colors.surfaceElevated, colors.textSecondary)
        }
        HealthOwnershipState.PermissionMissing -> {
            Triple(context.getString(R.string.sprint_health_consent_18), colors.statusWarning.copy(alpha = 0.15f), colors.statusWarning)
        }
        HealthOwnershipState.TransferRequired -> {
            Triple(context.getString(R.string.sprint_health_consent_19), colors.statusError.copy(alpha = 0.15f), colors.statusError)
        }
        HealthOwnershipState.TransitionPending -> {
            Triple(context.getString(R.string.sprint_health_consent_20), colors.statusWarning.copy(alpha = 0.15f), colors.statusWarning)
        }
        HealthOwnershipState.MigrationRequired -> {
            Triple(context.getString(R.string.sprint_health_consent_21), colors.statusWarning.copy(alpha = 0.15f), colors.statusWarning)
        }
        HealthOwnershipState.Revoked -> {
            Triple(context.getString(R.string.sprint_health_consent_22), colors.surfaceElevated, colors.textSecondary)
        }
        HealthOwnershipState.Unsupported -> {
            Triple(context.getString(R.string.sprint_health_consent_23), colors.surfaceElevated, colors.textSecondary)
        }
        HealthOwnershipState.ProviderUnavailable -> {
            Triple(context.getString(R.string.sprint_health_consent_24), colors.surfaceElevated, colors.textSecondary)
        }
        HealthOwnershipState.StorageFailure,
        HealthOwnershipState.ClockUncertain,
        HealthOwnershipState.QueryFailure -> {
            Triple(context.getString(R.string.sprint_health_consent_25), colors.statusError.copy(alpha = 0.15f), colors.statusError)
        }
        HealthOwnershipState.AccountUnavailable,
        HealthOwnershipState.HistoricalAuthorizationRequired -> {
            Triple(context.getString(R.string.sprint_health_consent_26), colors.surfaceElevated, colors.textSecondary)
        }
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = SprintTheme.typography.caption,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

private fun formatInstant(instant: Instant): String = try {
    DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(instant)
} catch (_: Exception) {
    instant.toString()
}

fun ownershipDescription(state: HealthOwnershipState, context: Context): String = when (state) {
    HealthOwnershipState.AccountUnavailable -> context.getString(R.string.sprint_source_account_unavailable)
    HealthOwnershipState.Unsupported -> context.getString(R.string.sprint_source_unsupported)
    HealthOwnershipState.ProviderUnavailable -> context.getString(R.string.sprint_source_provider_unavailable)
    HealthOwnershipState.PermissionMissing -> context.getString(R.string.sprint_source_permission_missing)
    HealthOwnershipState.AuthorizationRequired -> context.getString(R.string.sprint_source_authorization_required)
    HealthOwnershipState.TransferRequired -> context.getString(R.string.sprint_source_transfer_required)
    HealthOwnershipState.HistoricalAuthorizationRequired -> context.getString(R.string.sprint_source_historical_authorization_required)
    HealthOwnershipState.Revoked -> context.getString(R.string.sprint_source_revoked)
    HealthOwnershipState.TransitionPending -> context.getString(R.string.sprint_source_transition_pending)
    HealthOwnershipState.MigrationRequired -> context.getString(R.string.sprint_source_migration_required)
    HealthOwnershipState.StorageFailure -> context.getString(R.string.sprint_source_storage_failure)
    HealthOwnershipState.ClockUncertain -> context.getString(R.string.sprint_source_clock_uncertain)
    HealthOwnershipState.QueryFailure -> context.getString(R.string.sprint_source_query_failure)
    is HealthOwnershipState.PartialCoverage -> context.getString(R.string.sprint_source_partial_coverage)
    is HealthOwnershipState.RecordingActive -> context.getString(R.string.sprint_source_recording_active, formatInstant(state.since))
    is HealthOwnershipState.Authorized -> context.getString(
        if (state.historical) R.string.sprint_source_authorized_historical else R.string.sprint_source_authorized_new,
        formatInstant(state.since)
    )
}

/** Action label for restoring a missing Android permission on an authorized source. */
internal fun permissionRecoveryLabel(provider: DeviceHealthProvider): String = when (provider) {
    DeviceHealthProvider.PhoneRecording -> "Allow physical activity access"
    DeviceHealthProvider.HealthConnect -> "Grant Health Connect access"
}

private data class ConsentDialogState(
    val title: String,
    val message: String,
    val isDestructive: Boolean = false,
    val onConfirm: () -> Unit
)
