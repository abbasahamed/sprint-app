package com.sprint.health.feature.health

import com.sprint.health.data.health.StepMeasurement
import com.sprint.health.data.health.StepSource
import com.sprint.health.data.health.StepSourceMode
import com.sprint.health.ui.components.SprintMetricDisplay

/**
 * Presentation-only provenance of the visible step total.
 *
 * Derived from the authoritative [StepSourceMode] selected by the step source coordinator and,
 * when a reading exists, from the provider recorded on that reading. Sources are never summed,
 * so exactly one attribution applies to a visible value.
 */
enum class StepSourceAttribution(val displayName: String) {
    HealthConnect("Health Connect"),
    MultipleHealthConnectSources("Multiple Health Connect sources"),
    SprintPhone("Sprint phone")
}

/** A recorded reading names its own provider; otherwise the active source mode does. */
fun stepSourceAttribution(mode: StepSourceMode?, measurement: StepMeasurement): StepSourceAttribution? =
    when (measurement) {
        is StepMeasurement.Recorded -> measurement.source.attribution()
        else -> when (mode) {
            StepSourceMode.Phone -> StepSourceAttribution.SprintPhone
            StepSourceMode.Connected -> StepSourceAttribution.HealthConnect
            null -> null
        }
    }

fun StepSource.attribution(): StepSourceAttribution = when (this) {
    StepSource.HealthConnect -> StepSourceAttribution.HealthConnect
    StepSource.MultipleSources -> StepSourceAttribution.MultipleHealthConnectSources
    StepSource.SprintPhone -> StepSourceAttribution.SprintPhone
}

/**
 * Status line under the Health hub step total. Never names a provider that did not supply
 * the visible value, and never turns an unavailable reading into a recorded one.
 *
 * @param unavailableLabel the localized label of an [SprintMetricDisplay.Unavailable] state.
 */
fun healthStepStatusLabel(
    display: SprintMetricDisplay,
    attribution: StepSourceAttribution?,
    coverageMayBeLimited: Boolean,
    unavailableLabel: String,
    developmentGoalLabel: String? = null
): String {
    if (developmentGoalLabel != null && display is SprintMetricDisplay.Reading &&
        display.freshness == SprintMetricDisplay.Freshness.Current
    ) return developmentGoalLabel
    val source = attribution?.displayName
    return when (display) {
        is SprintMetricDisplay.Unavailable -> when {
            source == null -> unavailableLabel
            // Limited history is a Health Connect restriction and already names the provider.
            display == SprintMetricDisplay.Unavailable.LimitedHistory -> unavailableLabel
            else -> "$source · $unavailableLabel"
        }
        is SprintMetricDisplay.Reading -> when (display.freshness) {
            SprintMetricDisplay.Freshness.Current ->
                listOfNotNull("Today", source, "Partial coverage".takeIf { coverageMayBeLimited }).joinToString(" · ")
            SprintMetricDisplay.Freshness.Refreshing ->
                if (source != null) "Refreshing $source steps" else "Refreshing steps"
            SprintMetricDisplay.Freshness.Stale, SprintMetricDisplay.Freshness.SyncFailed ->
                if (source != null) "Previous $source reading" else "Previous reading"
        }
    }
}
