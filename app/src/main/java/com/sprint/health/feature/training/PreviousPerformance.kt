package com.sprint.health.feature.training

import com.sprint.health.data.repository.WeightUnit
import com.sprint.health.data.workout.PreviousSetPerformance
import com.sprint.health.data.workout.WeightUnitConverter
import java.util.Locale

/** Presentation only: absent recorded repetitions must never become a fabricated zero. */
internal fun previousPerformanceLabel(
    previous: PreviousSetPerformance?,
    unit: WeightUnit,
    repetitions: (Int) -> String
): String {
    previous ?: return "—"
    val weight = previous.weightGrams?.takeIf { it >= 0 }
    return if (weight != null && weight > 0) {
        val display = String.format(Locale.US, "%.1f", WeightUnitConverter.gramsToDisplay(weight, unit))
        "$display × ${previous.reps?.toString() ?: "—"}"
    } else previous.reps?.let(repetitions) ?: "—"
}
