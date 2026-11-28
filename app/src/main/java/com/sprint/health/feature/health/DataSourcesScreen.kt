package com.sprint.health.feature.health

import com.sprint.health.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.data.health.*
import com.sprint.health.ui.components.SprintGlassCard
import com.sprint.health.ui.components.SprintIconButton
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.SprintTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DataSourcesScreen(
    connected: StepHistory,
    lastConnectedQuery: Instant?,
    hardwareSensorPresent: Boolean,
    nativePhoneSupported: Boolean,
    phone: StepHistory,
    recorder: LocalRecordingState,
    mode: StepSourceMode,
    healthMeasurements: HealthHistory? = null,
    onBack: () -> Unit,
    onConnectedPermission: () -> Unit,
    onConnectedSettings: () -> Unit,
    onProviderUpdate: () -> Unit,
    onRecordingPermission: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onForceStop: () -> Unit = onStop,
    onConnectedMode: () -> Unit,
    onPhoneMode: () -> Unit = {},
    onRefresh: () -> Unit,
    ownershipControls: (@Composable () -> Unit)? = null
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val timeFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = com.sprint.health.ui.components.rememberBottomBarClearance()),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_back_b52b36),
                onClick = onBack
            )
            Text(
                text = stringResource(R.string.sprint_ui_data_sources_dadd6a),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = SprintTheme.typography.screenTitle,
                color = colors.textPrimary
            )
        }

        if (ownershipControls != null) {
            Text(
                text = stringResource(R.string.sprint_ui_connect_your_activity_e38cb9),
                style = SprintTheme.typography.button,
                color = colors.textActionAccent,
                modifier = Modifier.padding(top = space.space4)
            )
            ownershipControls()
        }

        Text(
            text = stringResource(R.string.sprint_ui_step_source_bfecb9),
            style = SprintTheme.typography.button,
            color = colors.textActionAccent,
            modifier = Modifier.padding(top = space.space8)
        )

        SourcePanel(stringResource(R.string.sprint_ui_active_step_source_f8b695)) {
            Text(if (mode == StepSourceMode.Connected) "Health Connect" else "Sprint phone recording", style = SprintTheme.typography.sectionHeading)
            Text(stringResource(R.string.sprint_ui_only_this_source_supplies_activity_total_830cb1), style = SprintTheme.typography.body)
            if (mode == StepSourceMode.Phone) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_use_health_connect_ac2506), onConnectedMode)
            } else if (recorder.status == RecordingStatus.Active || recorder.status == RecordingStatus.Checking) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_use_sprint_phone_recording_65665d), onPhoneMode)
            } else {
                Text(stringResource(R.string.sprint_ui_enable_sprint_phone_recording_below_to_s_9827a1), style = SprintTheme.typography.supportingLabel)
            }
        }

        Text(
            text = stringResource(R.string.sprint_ui_health_connect_be6bca),
            style = SprintTheme.typography.button,
            color = colors.textActionAccent,
            modifier = Modifier.padding(top = space.space8)
        )

        SourcePanel(stringResource(R.string.sprint_ui_health_connect_be6bca)) {
            Text("Provider: ${when (connected.access) {
                StepAccess.InstallRequired -> "Install required"
                StepAccess.UpdateRequired -> "Update required"
                StepAccess.Unsupported -> "Unavailable"
                StepAccess.Error -> "Temporary failure"
                else -> "Available or checking"
            }}", style = SprintTheme.typography.body)
            Text("Step read: ${when (connected.access) {
                StepAccess.Granted -> "Granted"
                StepAccess.Denied -> "Denied"
                StepAccess.Revoked -> "Revoked"
                StepAccess.Required -> "Required"
                else -> "Unknown"
            }}", style = SprintTheme.typography.body)
            if (healthMeasurements != null) {
                Text("Distance read: ${formatMetricAccess(healthMeasurements.distanceAccess)}", style = SprintTheme.typography.body)
                Text("Active energy read: ${formatMetricAccess(healthMeasurements.energyAccess)}", style = SprintTheme.typography.body)
                Text("Exercise time read: ${formatMetricAccess(healthMeasurements.exerciseAccess)}", style = SprintTheme.typography.body)
                Text("Sleep read: ${formatMetricAccess(healthMeasurements.sleepAccess)}", style = SprintTheme.typography.body)
            }
            Text("Native phone steps: ${if (nativePhoneSupported) "Supported" else "Not confirmed on this device"}", style = SprintTheme.typography.body)
            Text("Hardware step sensor: ${if (hardwareSensorPresent) "Present" else "Absent"}", style = SprintTheme.typography.body)
            val reading = connected.measurement(connected.today)
            Text("Today: ${when (reading) {
                is StepMeasurement.Recorded -> "Records available"
                StepMeasurement.Missing -> "No records returned"
                StepMeasurement.Limited -> "History restricted"
                StepMeasurement.Error -> "Query failed"
                else -> "Checking or unavailable"
            }}", style = SprintTheme.typography.body)
            Text("Last successful query: ${lastConnectedQuery?.let(timeFormat::format) ?: "—"}", style = SprintTheme.typography.supportingLabel)

            val anyRequired = connected.access == StepAccess.Required ||
                healthMeasurements?.distanceAccess == MetricAccess.Required ||
                healthMeasurements?.energyAccess == MetricAccess.Required ||
                healthMeasurements?.exerciseAccess == MetricAccess.Required ||
                healthMeasurements?.sleepAccess == MetricAccess.Required

            val anyRevokedOrDenied = connected.access in setOf(StepAccess.Revoked, StepAccess.Denied) ||
                healthMeasurements?.distanceAccess in setOf(MetricAccess.Revoked, MetricAccess.Denied) ||
                healthMeasurements?.energyAccess in setOf(MetricAccess.Revoked, MetricAccess.Denied) ||
                healthMeasurements?.exerciseAccess in setOf(MetricAccess.Revoked, MetricAccess.Denied) ||
                healthMeasurements?.sleepAccess in setOf(MetricAccess.Revoked, MetricAccess.Denied)

            if (anyRequired) SprintSecondaryButton(stringResource(R.string.sprint_ui_grant_health_access_4d29d7), onConnectedPermission)
            if (anyRevokedOrDenied && !anyRequired) SprintSecondaryButton(stringResource(R.string.sprint_ui_open_health_connect_settings_d224cb), onConnectedSettings)
            if (connected.access == StepAccess.InstallRequired || connected.access == StepAccess.UpdateRequired) SprintSecondaryButton(stringResource(R.string.sprint_ui_update_health_connect_beccab), onProviderUpdate)
        }

        Text(
            text = stringResource(R.string.sprint_ui_phone_sensor_recording_ee13a8),
            style = SprintTheme.typography.button,
            color = colors.textActionAccent,
            modifier = Modifier.padding(top = space.space8)
        )

        SourcePanel(stringResource(R.string.sprint_ui_sprint_phone_recording_131fe8)) {
            Text("Availability: ${recorder.capability.description()}", style = SprintTheme.typography.body)
            Text("Saved local day: ${when (val reading = phone.measurement(phone.today)) {
                is StepMeasurement.Recorded -> if (reading.coverageMayBeLimited) "Partial coverage" else "Recorded"
                StepMeasurement.Missing -> "No records"
                else -> "Unknown"
            }}", style = SprintTheme.typography.body)
            Text("Status: ${recorder.status.name}", style = SprintTheme.typography.body)
            Text("Physical activity permission: ${if (recorder.capability == LocalCapability.PermissionRequired) "Required" else if (recorder.capability == LocalCapability.Ready) "Granted" else "Unknown"}", style = SprintTheme.typography.body)
            Text("Last successful local query: ${recorder.lastSuccessfulQuery?.let(timeFormat::format) ?: "—"}", style = SprintTheme.typography.supportingLabel)
            Text(recorder.message ?: "Recording starts only when you enable it. Provider history is limited to about 10 days; Sprint saves queried daily aggregates on this phone. A missed interval cannot be reconstructed.", style = SprintTheme.typography.body)
            if (recorder.capability == LocalCapability.PermissionRequired) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_manage_physical_activity_permission_1df912), onRecordingPermission)
            } else if (recorder.status == RecordingStatus.Failed && recorder.message?.contains("retry stopping") == true) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_retry_stopping_save_history_967e27), onStop)
                SprintSecondaryButton(stringResource(R.string.sprint_ui_stop_without_saving_unsaved_steps_996e6e), onForceStop)
                Text(stringResource(R.string.sprint_ui_warning_unsaved_steps_held_by_the_provid_e5b24a), style = SprintTheme.typography.caption, color = colors.textSecondary)
            } else if (recorder.status == RecordingStatus.Active || recorder.status == RecordingStatus.Checking || recorder.status == RecordingStatus.Stopping) {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_stop_recording_ee0d9d), onStop, enabled = recorder.status == RecordingStatus.Active)
            } else {
                SprintSecondaryButton(stringResource(R.string.sprint_ui_start_phone_recording_2ff93f), onStart,
                    enabled = recorder.capability == LocalCapability.Ready && recorder.status != RecordingStatus.Starting)
            }
        }
        SourcePanel(stringResource(R.string.sprint_ui_missing_activity_history_56f75d)) {
            Text(stringResource(R.string.sprint_ui_sprint_can_read_only_records_available_f_64091b), style = SprintTheme.typography.body)
            SprintTextAction(stringResource(R.string.sprint_ui_refresh_sources_9f89cc), onRefresh)
        }
    }
}

private fun formatMetricAccess(access: MetricAccess): String = when (access) {
    MetricAccess.Granted -> "Granted"
    MetricAccess.Denied -> "Denied"
    MetricAccess.Revoked -> "Revoked"
    MetricAccess.Required -> "Required"
    MetricAccess.Unsupported -> "Unsupported"
    MetricAccess.Checking -> "Checking"
    MetricAccess.Error -> "Error"
}

private fun LocalCapability.description(): String = when (this) {
    LocalCapability.Ready -> "Ready to request recording"
    LocalCapability.PermissionRequired -> "Physical activity permission needed"
    LocalCapability.PlayServicesMissing -> "Google Play services unavailable"
    LocalCapability.PlayServicesUpdateRequired -> "Google Play services update needed"
    LocalCapability.SensorMissing -> "No supported hardware step sensor"
    LocalCapability.Error -> "Could not verify availability"
}

@Composable
private fun SourcePanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    SprintGlassCard {
        Column(Modifier.fillMaxWidth().padding(SprintTheme.spacing.panelPadding),
            verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)) {
            Text(title, style = SprintTheme.typography.sectionHeading, color = SprintTheme.colors.textPrimary)
            content()
        }
    }
}

@Composable
fun LocalRecordingStatus(history: StepHistory, date: java.time.LocalDate, recorder: LocalRecordingState, periodDates: Collection<java.time.LocalDate> = emptyList()) {
    val reading = history.measurement(date)
    val period = periodDates.filter { it <= history.today }.map(history::measurement)
    val message = if (period.isNotEmpty()) {
        "Sprint phone · ${period.count { it is StepMeasurement.Recorded }} of ${period.size} elapsed days recorded" +
            if (period.any { it is StepMeasurement.Recorded && it.coverageMayBeLimited }) " · Partial coverage" else ""
    } else when (reading) {
        is StepMeasurement.Recorded -> "Sprint phone · ${if (reading.coverageMayBeLimited) "Partial coverage" else "Recorded day"} · ${recorder.status.name}"
        StepMeasurement.Missing -> "No Sprint phone steps saved for this date. Missing is not zero."
        StepMeasurement.Error -> "Phone recording query failed."
        StepMeasurement.Future -> "Future date"
        else -> "Checking Sprint phone recording…"
    }
    Text(message, style = SprintTheme.typography.supportingLabel, color = SprintTheme.colors.textSecondary)
}
