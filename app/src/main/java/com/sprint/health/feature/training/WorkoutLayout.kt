package com.sprint.health.feature.training

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sprint.health.data.workout.WorkoutSession
import com.sprint.health.data.workout.WorkoutStatus

/**
 * Responsive presentation of a workout's set rows.
 *
 * [Table] keeps the classic Set · Previous · Weight · Reps · Done columns when the card is wide
 * enough for the previous-set column to show a full "102.5 × 12" reading. [Stacked] moves the
 * previous reading onto its own line and lets the weight and reps fields share the row, so no
 * header or value is ever squeezed into character-by-character wrapping.
 */
enum class SetTableLayout { Table, Stacked }

/** Card content width at which the fixed columns leave at least 64dp for the previous reading. */
internal val SetTableMinimumWidth: Dp = 312.dp

/** Above this scale the fixed-width table fields can no longer hold their own values. */
internal const val SetTableMaximumFontScale = 1.15f

fun setTableLayout(contentWidth: Dp, fontScale: Float): SetTableLayout =
    if (fontScale <= SetTableMaximumFontScale && contentWidth >= SetTableMinimumWidth) SetTableLayout.Table
    else SetTableLayout.Stacked

/** The rest banner stacks its Skip action below the countdown at large text or narrow widths. */
fun restBannerStacked(contentWidth: Dp, fontScale: Float): Boolean =
    fontScale >= 1.5f || contentWidth < 260.dp

/**
 * Elapsed seconds for an in-progress session, including the running interval that has not been
 * persisted yet. Paused sessions have no running interval.
 */
fun WorkoutSession.liveElapsedSeconds(nowEpochMs: Long): Long {
    if (status != WorkoutStatus.ACTIVE) return elapsedSeconds
    val running = lastActiveEpochMs?.let { ((nowEpochMs - it) / 1000L).coerceIn(0L, 14_400L) } ?: 0L
    return elapsedSeconds + running
}

private val repetitionTarget = Regex("""^(\d+)(?:\s*[-–—]\s*\d+)?\s*(?:(?:reps?|cycles?)(?:/side)?)?$""", RegexOption.IGNORE_CASE)
private val durationTarget = Regex("""^(\d+)(?:\s*[-–—]\s*\d+)?\s*(s|sec|secs|seconds?|min|mins|minutes?)(?:/side)?$""", RegexOption.IGNORE_CASE)

/** Lower endpoint of a repetition range, or an explicit repetition count. */
fun defaultRepetitionTarget(target: String): Int? =
    repetitionTarget.matchEntire(target.trim())?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

/** Lower endpoint of a timed target, in seconds. */
internal fun defaultDurationTargetSeconds(target: String): Int? {
    val match = durationTarget.matchEntire(target.trim()) ?: return null
    val count = match.groupValues[1].toLongOrNull() ?: return null
    val scale = if (match.groupValues[2].startsWith("m", ignoreCase = true)) 60 else 1
    return count.takeIf { it in 1L..Int.MAX_VALUE / scale }?.let { (it * scale).toInt() }
}

/**
 * Equipment or movement glyph for a catalog exercise (DESIGN.md §4 icon semantics). Movement
 * families win over equipment so cardio and mobility work never shows a weight.
 */
@androidx.annotation.DrawableRes
fun exerciseSymbol(exercise: Exercise): Int {
    val name = exercise.name.lowercase()
    val equipment = exercise.equipment.lowercase()
    return when {
        "jump rope" in name || "jump rope" in equipment -> com.sprint.health.ui.components.SprintIcons.JumpRope
        "bike" in equipment || "cycl" in name -> com.sprint.health.ui.components.SprintIcons.Cycling
        "run" in name || "running" in equipment -> com.sprint.health.ui.components.SprintIcons.Running
        "walk" in name || "walking" in equipment -> com.sprint.health.ui.components.SprintIcons.Walking
        exercise.primaryMuscle == MuscleGroup.Mobility -> com.sprint.health.ui.components.SprintIcons.Mobility
        exercise.primaryMuscle == MuscleGroup.Core -> com.sprint.health.ui.components.SprintIcons.Core
        equipment.startsWith("bodyweight") || equipment.startsWith("exercise mat") || equipment.startsWith("wall") ->
            com.sprint.health.ui.components.SprintIcons.Bodyweight
        equipment.startsWith("barbell") || "barbell" in name -> com.sprint.health.ui.components.SprintIcons.Barbell
        else -> com.sprint.health.ui.components.SprintIcons.Dumbbell
    }
}
