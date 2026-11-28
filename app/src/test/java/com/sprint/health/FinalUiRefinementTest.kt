package com.sprint.health

import androidx.compose.ui.unit.dp
import com.sprint.health.data.health.StepMeasurement
import com.sprint.health.data.health.StepSource
import com.sprint.health.data.health.StepSourceMode
import com.sprint.health.data.health.ownership.DeviceHealthProvider
import com.sprint.health.data.workout.WorkoutSession
import com.sprint.health.feature.health.StepSourceAttribution
import com.sprint.health.feature.health.healthStepStatusLabel
import com.sprint.health.feature.health.permissionRecoveryLabel
import com.sprint.health.feature.health.stepSourceAttribution
import com.sprint.health.feature.training.SetTableLayout
import com.sprint.health.feature.training.defaultDurationTargetSeconds
import com.sprint.health.feature.training.defaultRepetitionTarget
import com.sprint.health.feature.training.ExerciseCatalog
import com.sprint.health.feature.training.exerciseSymbol
import com.sprint.health.ui.components.SprintIcons
import com.sprint.health.feature.training.liveElapsedSeconds
import com.sprint.health.feature.training.restBannerStacked
import com.sprint.health.feature.training.setTableLayout
import com.sprint.health.ui.components.SprintMetricDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Synthetic-only regression coverage for the final UI/UX refinement pass. */
class FinalUiRefinementTest {
    private val now = Instant.parse("2026-11-28T10:00:00Z")
    private val current = SprintMetricDisplay.Reading("562")

    // --- Source attribution ---

    @Test
    fun phoneRecordingReadingIsNeverAttributedToHealthConnect() {
        val reading = StepMeasurement.Recorded(562, StepSource.SprintPhone, now, coverageMayBeLimited = true)
        val attribution = stepSourceAttribution(StepSourceMode.Phone, reading)
        assertEquals(StepSourceAttribution.SprintPhone, attribution)
        val label = healthStepStatusLabel(current, attribution, coverageMayBeLimited = true, unavailableLabel = "")
        assertEquals("Today · Sprint phone · Partial coverage", label)
        assertFalse(label.contains("Health Connect"))
    }

    @Test
    fun recordedProviderWinsAndMultipleSourcesAreNamed() {
        assertEquals(
            StepSourceAttribution.HealthConnect,
            stepSourceAttribution(StepSourceMode.Connected, StepMeasurement.Recorded(2, StepSource.HealthConnect, now))
        )
        val multi = stepSourceAttribution(StepSourceMode.Connected, StepMeasurement.Recorded(45, StepSource.MultipleSources, now))
        assertEquals(StepSourceAttribution.MultipleHealthConnectSources, multi)
        assertEquals("Today · Multiple Health Connect sources", healthStepStatusLabel(current, multi, false, ""))
    }

    @Test
    fun unavailableStateNamesTheActiveSourceWithoutInventingAReading() {
        val phone = stepSourceAttribution(StepSourceMode.Phone, StepMeasurement.Missing)
        assertEquals(StepSourceAttribution.SprintPhone, phone)
        assertEquals(
            "Sprint phone · Permission required",
            healthStepStatusLabel(SprintMetricDisplay.Unavailable.PermissionRequired, phone, false, "Permission required")
        )
        val hc = stepSourceAttribution(StepSourceMode.Connected, StepMeasurement.Loading)
        assertEquals(
            "Limited Health Connect history",
            healthStepStatusLabel(SprintMetricDisplay.Unavailable.LimitedHistory, hc, false, "Limited Health Connect history")
        )
        // Without a known source nothing is attributed.
        assertNull(stepSourceAttribution(null, StepMeasurement.Missing))
        assertEquals("No records", healthStepStatusLabel(SprintMetricDisplay.Unavailable.Missing, null, false, "No records"))
    }

    @Test
    fun staleAndRefreshingReadingsKeepTheirProvider() {
        val phone = StepSourceAttribution.SprintPhone
        assertEquals(
            "Previous Sprint phone reading",
            healthStepStatusLabel(SprintMetricDisplay.Reading("1", SprintMetricDisplay.Freshness.Stale), phone, false, "")
        )
        assertEquals(
            "Refreshing Sprint phone steps",
            healthStepStatusLabel(SprintMetricDisplay.Reading("1", SprintMetricDisplay.Freshness.Refreshing), phone, false, "")
        )
    }

    @Test
    fun developmentGoalLabelOnlyReplacesCurrentReadings() {
        assertEquals("Daily goal 10,000", healthStepStatusLabel(current, null, false, "", "Daily goal 10,000"))
        assertEquals(
            "Loading",
            healthStepStatusLabel(SprintMetricDisplay.Unavailable.Loading, null, false, "Loading", "Daily goal 10,000")
        )
    }

    // --- Permission recovery ---

    @Test
    fun permissionRecoveryActionIsProviderSpecific() {
        assertEquals("Allow physical activity access", permissionRecoveryLabel(DeviceHealthProvider.PhoneRecording))
        assertEquals("Grant Health Connect access", permissionRecoveryLabel(DeviceHealthProvider.HealthConnect))
    }

    // --- Responsive workout layouts ---

    /** Card content width for a given screen width: 20dp gutters and 18dp panel padding per side. */
    private fun content(screen: Int) = (screen - 40 - 36).dp

    @Test
    fun setTableKeepsColumnsOnlyWhenPreviousReadingFits() {
        assertEquals(SetTableLayout.Stacked, setTableLayout(content(320), 1f))
        assertEquals(SetTableLayout.Stacked, setTableLayout(content(360), 1f))
        assertEquals(SetTableLayout.Table, setTableLayout(content(393), 1f))
        assertEquals(SetTableLayout.Table, setTableLayout(content(412), 1f))
        // Fixed-width numeric fields cannot hold enlarged text: always stack.
        assertEquals(SetTableLayout.Stacked, setTableLayout(content(412), 1.3f))
        assertEquals(SetTableLayout.Stacked, setTableLayout(content(412), 2f))
    }

    @Test
    fun restBannerStacksSkipAtNarrowWidthOrLargeText() {
        assertTrue(restBannerStacked(content(320), 1f))
        assertFalse(restBannerStacked(content(360), 1f))
        assertFalse(restBannerStacked(content(412), 1.3f))
        assertTrue(restBannerStacked(content(412), 2f))
    }

    @Test
    fun repetitionRangesUseTheirLowerBoundInsteadOfConcatenatingDigits() {
        assertEquals(10, defaultRepetitionTarget("10–12 reps"))
        assertEquals(10, defaultRepetitionTarget("10-12"))
        assertEquals(8, defaultRepetitionTarget("8 reps/side"))
        assertNull(defaultRepetitionTarget("20–30 min"))
        assertNull(defaultRepetitionTarget("-3 reps"))
        assertNull(defaultRepetitionTarget("12.5 reps"))
        assertNull(defaultRepetitionTarget("AMRAP"))
        assertNull(defaultRepetitionTarget("0 reps"))
    }

    @Test
    fun timedExerciseTargetsUseSecondsWithoutBecomingRepetitions() {
        assertEquals(1_200, defaultDurationTargetSeconds("20–30 min"))
        assertEquals(30, defaultDurationTargetSeconds("30–45 sec/side"))
        assertNull(defaultDurationTargetSeconds("7 reps"))
        assertNull(defaultDurationTargetSeconds("40000000 min"))
    }

    @Test
    fun resumeCardElapsedMatchesWorkoutHud() {
        val start = now.toEpochMilli()
        val running = WorkoutSession(
            id = "synthetic", title = "Quick workout", startTimeEpochMs = start, elapsedSeconds = 30,
            lastActiveEpochMs = start, localDate = LocalDate.of(2026, 11, 28), timeZoneId = ZoneId.of("UTC")
        )
        assertEquals(30 + 534L, running.liveElapsedSeconds(start + 534_000))
        assertEquals(30L, running.copy(lastActiveEpochMs = null).liveElapsedSeconds(start + 534_000))
        // A clock that moved backwards never subtracts recorded time.
        assertEquals(30L, running.liveElapsedSeconds(start - 5_000))
        assertEquals(30L, running.copy(status = com.sprint.health.data.workout.WorkoutStatus.PAUSED).liveElapsedSeconds(start + 534_000))
        assertEquals(14_430L, running.liveElapsedSeconds(start + 50_000_000))
    }

    // --- Exercise presentation ---

    @Test
    fun exerciseRowsUseEquipmentAndMovementSymbols() {
        fun symbol(name: String) = exerciseSymbol(ExerciseCatalog.allExercises.first { it.name == name })
        assertEquals(SprintIcons.Barbell, symbol("Barbell bench press"))
        assertEquals(SprintIcons.Bodyweight, symbol("Push-up"))
        assertEquals(SprintIcons.Dumbbell, symbol("Incline dumbbell press"))
        // Every catalog entry resolves, and the catalog is not rendered with one generic glyph.
        val symbols = ExerciseCatalog.allExercises.map(::exerciseSymbol).toSet()
        assertTrue(symbols.size >= 6)
        assertTrue(SprintIcons.Mobility in symbols && SprintIcons.Core in symbols && SprintIcons.JumpRope in symbols)
    }
}
