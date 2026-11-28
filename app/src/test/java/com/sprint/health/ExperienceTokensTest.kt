package com.sprint.health

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.components.floatingBarHeight
import com.sprint.health.ui.components.navigationDragIndex
import com.sprint.health.ui.theme.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Tests the production palette, including translucent status/navigation composites. */
class ExperienceTokensTest {
    private fun luminance(c: Color): Double {
        fun linear(v: Float): Double = if (v <= .04045f) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
        return .2126 * linear(c.red) + .7152 * linear(c.green) + .0722 * linear(c.blue)
    }
    private fun contrast(fg: Color, bg: Color): Double {
        val a = luminance(fg.compositeOver(bg)); val b = luminance(bg)
        return (max(a,b)+.05)/(min(a,b)+.05)
    }
    private fun legible(name:String,fg:Color,bg:Color,minimum:Double=4.5) {
        val ratio=contrast(fg,bg)
        assertTrue("$name ratio $ratio must reach $minimum",ratio>=minimum)
    }
    @Test fun primaryAndSecondaryTextPassAcrossBothAppearances() {
        for (c in listOf(darkSprintColors(),lightSprintColors())) {
            for(bg in listOf(c.background,c.surface,c.surfaceElevated,c.selectedSurface)) {
                legible("primary dark=${c.isDark}",c.textPrimary,bg)
                legible("secondary dark=${c.isDark}",c.textSecondary,bg)
                legible("action dark=${c.isDark}",c.textActionAccent,bg)
            }
            legible("primary button",c.onAction,c.actionFill)
            legible("training title",c.trainingTextPrimary,c.trainingSurface)
            legible("training supporting",c.trainingTextSecondary,c.trainingSurface)
        }
    }
    @Test fun statusLabelsRemainReadableAfterCompositing() {
        for(c in listOf(darkSprintColors(),lightSprintColors())) for(status in listOf(c.statusSuccess,c.statusWarning,c.statusError)) {
            legible("status dark=${c.isDark}",status,status.copy(alpha=.15f).compositeOver(c.surface))
        }
    }
    @Test fun navigationCompositesAndEssentialBoundariesHaveContrast() {
        for(c in listOf(darkSprintColors(),lightSprintColors())) {
            val nav=c.navigationSurface.compositeOver(c.background)
            legible("navigation",c.textSecondary,nav)
            legible("selection",c.textActionAccent,c.navigationIndicator)
            for(bg in listOf(c.background,c.surface,c.surfaceElevated)) {
                legible("field outline",c.controlBorder,bg,3.0)
                legible("neutral chart",c.chartBarNeutral,bg,3.0)
            }
        }
    }
    @Test fun reducedMotionHasNoTimedOrSpringTravel() {
        val reduced=sprintMotion(true)
        assertFalse(reduced.animationsEnabled)
        assertEquals(listOf(0,0,0,0,0,0),listOf(reduced.durationPress,reduced.durationFast,reduced.durationMedium,reduced.durationStandard,reduced.durationLong,reduced.durationDialReveal))
        assertTrue(sprintMotion(false).animationsEnabled)
        assertTrue(sprintMotion(false).durationPress < sprintMotion(false).durationStandard)
    }
    @Test fun navigationGeometryScalesAndClampsWithoutInvalidDestination() {
        assertEquals(66.dp, floatingBarHeight(1f))
        assertEquals(72.dp, floatingBarHeight(1.3f))
        assertEquals(78.dp, floatingBarHeight(2f))
        assertEquals(0,navigationDragIndex(-100f,0f,100f,4))
        assertEquals(0,navigationDragIndex(49f,0f,100f,4))
        assertEquals(1,navigationDragIndex(50f,0f,100f,4))
        assertEquals(3,navigationDragIndex(999f,0f,100f,4))
        assertEquals(0,navigationDragIndex(50f,0f,0f,4))
    }
    @Test fun typographyTokensScalePreciselyByOnePointZeroThreeFive() {
        assertEquals(1.035f, SPRINT_TYPOGRAPHY_SCALE_FACTOR, 0.0001f)
        val baseline = BaselineSprintTypography
        val current = DefaultSprintTypography

        fun assertScaled(name: String, base: androidx.compose.ui.text.TextStyle, scaled: androidx.compose.ui.text.TextStyle) {
            val expectedSize = (base.fontSize.value * 1.035f)
            val expectedLineHeight = (base.lineHeight.value * 1.035f)
            assertEquals("$name fontSize must be scaled by 1.035", expectedSize, scaled.fontSize.value, 0.001f)
            assertEquals("$name lineHeight must be scaled by 1.035", expectedLineHeight, scaled.lineHeight.value, 0.001f)
        }

        assertScaled("screenTitle", baseline.screenTitle, current.screenTitle)
        assertScaled("sectionHeading", baseline.sectionHeading, current.sectionHeading)
        assertScaled("heroActivityNumber", baseline.heroActivityNumber, current.heroActivityNumber)
        assertScaled("workoutTimer", baseline.workoutTimer, current.workoutTimer)
        assertScaled("largeMetric", baseline.largeMetric, current.largeMetric)
        assertScaled("secondaryMetric", baseline.secondaryMetric, current.secondaryMetric)
        assertScaled("componentTitle", baseline.componentTitle, current.componentTitle)
        assertScaled("body", baseline.body, current.body)
        assertScaled("bodyMedium", baseline.bodyMedium, current.bodyMedium)
        assertScaled("button", baseline.button, current.button)
        assertScaled("supportingLabel", baseline.supportingLabel, current.supportingLabel)
        assertScaled("caption", baseline.caption, current.caption)
        assertScaled("captionMicro", baseline.captionMicro, current.captionMicro)
        assertScaled("badge", baseline.badge, current.badge)
        assertScaled("navigationLabel", baseline.navigationLabel, current.navigationLabel)
        assertScaled("cardTitle", baseline.cardTitle, current.cardTitle)
        assertScaled("accountTitle", baseline.accountTitle, current.accountTitle)
    }
}
