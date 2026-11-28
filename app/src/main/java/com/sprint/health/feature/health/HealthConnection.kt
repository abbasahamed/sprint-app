package com.sprint.health.feature.health

import com.sprint.health.R
import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.sprint.health.data.health.StepAccess
import com.sprint.health.data.health.StepHistory
import com.sprint.health.data.health.StepMeasurement
import com.sprint.health.data.health.StepSource
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.SprintTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val StepPrivacy =
    "Sprint reads steps from Health Connect with your permission to show daily activity, goal progress and trends. " +
        "Sprint processes these readings on your device and does not upload them or change Health Connect records. " +
        "Sprint can also read permitted distance, active energy, exercise duration and sleep. " +
        "Android permission is separate from this account’s Sprint authorization and historical coverage. " +
        "You can revoke access in Health Connect settings or disconnect the source in Data sources."

class HealthPermissionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SprintTheme {
                androidx.compose.material3.Surface(color = SprintTheme.colors.background) {
                    Column(
                        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                            .padding(SprintTheme.spacing.space20),
                        verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space16)
                    ) {
                        Text(stringResource(R.string.sprint_ui_health_connect_privacy_cfe189), style = SprintTheme.typography.screenTitle)
                        Text(StepPrivacy, style = SprintTheme.typography.body)
                        SprintSecondaryButton(stringResource(R.string.sprint_ui_done_e9b450), ::finish)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthConnectionStatus(
    history: StepHistory,
    date: LocalDate,
    onPermission: () -> Unit,
    onSettings: () -> Unit,
    onProviderUpdate: () -> Unit,
    onRefresh: () -> Unit,
    periodDates: Collection<LocalDate> = emptyList()
) {
    var showRationale by remember { mutableStateOf(false) }
    val measurement = history.measurement(date)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    val periodMeasurements = periodDates.filter { it <= history.today }.map(history::measurement)
    val message = when (history.access) {
        StepAccess.Checking -> "Checking Health Connect access…"
        StepAccess.Required -> "Connect to show your steps and activity history."
        StepAccess.Denied -> "Step access was declined. You can grant it in Health Connect settings."
        StepAccess.Revoked -> "Step access was removed. Reconnect to see your activity."
        StepAccess.InstallRequired -> "Install Health Connect to see steps from connected sources."
        StepAccess.UpdateRequired -> "Update Health Connect to read step records."
        StepAccess.Unsupported -> "Health Connect is unavailable on this device or profile."
        StepAccess.Error -> "Health Connect could not be reached."
        StepAccess.Granted -> when {
            periodMeasurements.isNotEmpty() -> {
                val recorded = periodMeasurements.count { it is StepMeasurement.Recorded }
                when {
                    periodMeasurements.any { it == StepMeasurement.Loading } -> "Loading Health Connect history…"
                    periodMeasurements.any { it == StepMeasurement.Limited || (it is StepMeasurement.Recorded && it.coverageMayBeLimited) } -> "Limited history · $recorded recorded days"
                    periodMeasurements.any { it == StepMeasurement.Error } -> "Some days could not be read · $recorded recorded days"
                    periodMeasurements.any { it is StepMeasurement.Recorded && it.freshness == StepMeasurement.Freshness.Stale } ->
                        "Refresh failed for some days · showing previous readings"
                    periodMeasurements.any { it is StepMeasurement.Recorded && it.freshness == StepMeasurement.Freshness.Refreshing } ->
                        "Refreshing Health Connect history…"
                    else -> "Health Connect · $recorded of ${periodMeasurements.size} elapsed days recorded"
                }
            }
            measurement is StepMeasurement.Recorded -> {
                val source = when (measurement.source) {
                    StepSource.HealthConnect -> "Health Connect"
                    StepSource.MultipleSources -> "Multiple Health Connect sources"
                    StepSource.SprintPhone -> "Sprint phone recording"
                }
                val updated = measurement.updatedAt.atZone(history.zone).format(formatter)
                val freshness = when (measurement.freshness) {
                    StepMeasurement.Freshness.Current -> "Updated"
                    StepMeasurement.Freshness.Refreshing -> "Refreshing · last updated"
                    StepMeasurement.Freshness.Stale -> "Refresh failed · last updated"
                }
                "$source · $freshness $updated" +
                    (if (date == history.today) " · Today so far" else "") +
                    (if (measurement.coverageMayBeLimited) " · Coverage may be limited" else "")
            }
            measurement == StepMeasurement.Limited -> "Limited history. Health Connect may restrict access to this day."
            measurement == StepMeasurement.Loading -> "Loading steps…"
            measurement == StepMeasurement.Error -> "Steps could not be read."
            measurement == StepMeasurement.Future -> "Future date"
            history.phoneRecordingSupported -> "No step records yet. Phone steps may take time to appear."
            else -> "No step records yet. Connect a recording source in Health Connect."
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space4)) {
        Text(message, style = SprintTheme.typography.supportingLabel, color = SprintTheme.colors.textSecondary)
        when (history.access) {
            StepAccess.Required -> SprintSecondaryButton(stringResource(R.string.sprint_ui_connect_health_connect_f76ea3), { showRationale = true })
            StepAccess.Denied, StepAccess.Revoked -> SprintSecondaryButton(stringResource(R.string.sprint_ui_open_health_connect_settings_d224cb), onSettings)
            StepAccess.InstallRequired -> SprintSecondaryButton(stringResource(R.string.sprint_ui_install_health_connect_be2676), onProviderUpdate)
            StepAccess.UpdateRequired -> SprintSecondaryButton(stringResource(R.string.sprint_ui_update_health_connect_beccab), onProviderUpdate)
            StepAccess.Error -> SprintTextAction(stringResource(R.string.sprint_ui_retry_9f5cd8), onRefresh)
            StepAccess.Granted -> SprintTextAction(stringResource(R.string.sprint_ui_refresh_steps_49119e), onRefresh)
            StepAccess.Checking, StepAccess.Unsupported -> Unit
        }
    }

    if (showRationale && history.access == StepAccess.Required) {
        ModalBottomSheet(onDismissRequest = { showRationale = false }) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(SprintTheme.spacing.space20),
                verticalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space12)
            ) {
                Text(stringResource(R.string.sprint_ui_connect_health_connect_f76ea3), style = SprintTheme.typography.sectionHeading)
                Text(StepPrivacy, style = SprintTheme.typography.body)
                SprintSecondaryButton(stringResource(R.string.sprint_ui_continue_2e0262), {
                    showRationale = false
                    onPermission()
                })
                SprintTextAction(stringResource(R.string.sprint_ui_cancel_77dfd2), { showRationale = false })
            }
        }
    }
}
