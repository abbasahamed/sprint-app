package com.sprint.health.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintScreenContainer
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.components.SprintSectionHeader
import com.sprint.health.ui.theme.SprintTheme
import java.util.Locale

@Composable
fun SensorDiagnosticScreen(
    collector: SensorDiagnosticCollector,
    onStartSession: () -> Unit,
    onStopSession: () -> Unit = { collector.stopSession("User Stopped") },
    onBack: (() -> Unit)? = null
) {
    val state by collector.state.collectAsState()
    val spacing = SprintTheme.spacing
    val colors = SprintTheme.colors
    val typography = SprintTheme.typography

    SprintScreenContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontalCompact)
                .padding(top = spacing.space16, bottom = spacing.space32),
            verticalArrangement = Arrangement.spacedBy(spacing.space16)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.space4)) {
                Text(
                    text = "Sensor Diagnostics",
                    style = typography.screenTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = "Debug-only hardware telemetry & provider comparison",
                    style = typography.supportingLabel,
                    color = colors.textSecondary
                )
            }

            // Isolation notice
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceElevated, RoundedCornerShape(8.dp))
                    .padding(spacing.space12)
            ) {
                Text(
                    text = "🔒 STRICT ISOLATION: Telemetry is purely diagnostic. Zero writes to Room database or authoritative step history.",
                    style = typography.caption,
                    color = colors.textSecondary
                )
            }

            // Hardware Status Panel
            SprintPanel {
                Column(
                    modifier = Modifier.padding(spacing.space16),
                    verticalArrangement = Arrangement.spacedBy(spacing.space8)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Hardware Step Sensors",
                            style = typography.componentTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (state.isSupported) "AVAILABLE" else "UNAVAILABLE",
                            style = typography.caption,
                            color = if (state.isSupported) colors.statusSuccess else colors.disabledContent
                        )
                    }

                    if (state.detectorInfo != null) {
                        Text(
                            text = "Detector: ${state.detectorInfo?.name} (${state.detectorInfo?.vendor})",
                            style = typography.body,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "FIFO Capacity: ${state.detectorInfo?.fifoMaxEventCount} events · Wakeup: ${state.detectorInfo?.isWakeUpSensor}",
                            style = typography.caption,
                            color = colors.textSecondary
                        )
                    } else {
                        Text(
                            text = "TYPE_STEP_DETECTOR: Not present on this hardware",
                            style = typography.body,
                            color = colors.statusError
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space4))

                    if (state.counterInfo != null) {
                        Text(
                            text = "Counter: ${state.counterInfo?.name} (${state.counterInfo?.vendor})",
                            style = typography.body,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "FIFO Capacity: ${state.counterInfo?.fifoMaxEventCount} events · Wakeup: ${state.counterInfo?.isWakeUpSensor}",
                            style = typography.caption,
                            color = colors.textSecondary
                        )
                    } else {
                        Text(
                            text = "TYPE_STEP_COUNTER: Not present on this hardware",
                            style = typography.body,
                            color = colors.statusError
                        )
                    }
                }
            }

            // Session Control Panel
            SprintPanel {
                Column(
                    modifier = Modifier.padding(spacing.space16),
                    verticalArrangement = Arrangement.spacedBy(spacing.space12)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Diagnostic Session",
                            style = typography.componentTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (state.isSessionActive) "ACTIVE" else "STOPPED",
                            style = typography.caption,
                            color = if (state.isSessionActive) colors.brandAccent else colors.disabledContent
                        )
                    }

                    if (state.stopReason != null) {
                        Text(
                            text = "Status: ${state.stopReason}",
                            style = typography.caption,
                            color = colors.textSecondary
                        )
                    }

                    if (state.isSessionActive) {
                        SprintSecondaryButton(
                            label = "Stop Session",
                            onClick = onStopSession,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        SprintPrimaryButton(
                            label = "Start Diagnostic Session",
                            onClick = onStartSession,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Live Hardware Metrics
            SprintSectionHeader(title = "Live Hardware Measurements")

            SprintPanel {
                Column(
                    modifier = Modifier.padding(spacing.space16),
                    verticalArrangement = Arrangement.spacedBy(spacing.space12)
                ) {
                    MetricRow(
                        label = "Step Detector Events",
                        value = "${state.detectorEventCount}",
                        unit = "pulses"
                    )
                    MetricRow(
                        label = "Hardware Counter Delta",
                        value = "${state.counterDelta}",
                        unit = "steps"
                    )
                    MetricRow(
                        label = "Hardware Counter Baseline",
                        value = state.counterBaseline?.toString() ?: "—",
                        unit = "raw"
                    )
                    MetricRow(
                        label = "Latest Raw Counter",
                        value = state.counterLatest?.toString() ?: "—",
                        unit = "raw"
                    )
                    if (state.counterResetDetected) {
                        Text(
                            text = "⚠️ Counter reset / device reboot detected during session",
                            style = typography.caption,
                            color = colors.statusWarning
                        )
                    }
                }
            }

            // Timing & Latency Telemetry
            SprintSectionHeader(title = "Monotonic Timing & Provider Telemetry")

            SprintPanel {
                Column(
                    modifier = Modifier.padding(spacing.space16),
                    verticalArrangement = Arrangement.spacedBy(spacing.space12)
                ) {
                    val latencyMs = state.lastDeliveryLatencyNanos?.let { it / 1_000_000.0 }
                    MetricRow(
                        label = "Sensor Delivery Latency",
                        value = latencyMs?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                        unit = "ms"
                    )
                    MetricRow(
                        label = "Provider Query Duration",
                        value = state.providerQueryDurationMs?.toString() ?: "—",
                        unit = "ms"
                    )
                    MetricRow(
                        label = "Authoritative Provider Steps",
                        value = state.latestAuthoritativeSteps?.toString() ?: "—",
                        unit = "steps"
                    )

                    SprintSecondaryButton(
                        label = if (state.isProviderQuerying) "Querying Provider..." else "Query Provider Now (Read-Only)",
                        onClick = { collector.queryProviderNow() },
                        enabled = !state.isProviderQuerying,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Provider query measures read-only round-trip duration against LocalRecordingGateway without mutating Room daily totals or creating subscriptions.",
                        style = typography.caption,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    unit: String
) {
    val typography = SprintTheme.typography
    val colors = SprintTheme.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = typography.body,
            color = colors.textSecondary
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = typography.secondaryMetric,
                color = colors.textPrimary
            )
            Text(
                text = " $unit",
                style = typography.caption,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}
