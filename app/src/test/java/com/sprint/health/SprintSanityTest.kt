package com.sprint.health

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.theme.SprintShapes
import com.sprint.health.ui.theme.SprintSpacing
import com.sprint.health.ui.theme.darkSprintColors
import com.sprint.health.ui.theme.lightSprintColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Unit tests verifying Sprint Design System tokens, contrast ratios, and invariants.
 */
class SprintSanityTest {

    @Test
    fun testSemanticColorSelectionForDarkAndLight() {
        val dark = darkSprintColors()
        val light = lightSprintColors()

        assertTrue(dark.isDark)
        assertTrue(!light.isDark)

        // Dark Canvas Tokens
        assertEquals(Color(0xFF101010), dark.background)
        assertEquals(Color(0xFF1C1C1E), dark.surface)
        assertEquals(Color(0xFF2C2C2E), dark.surfaceElevated)
        assertEquals(Color(0xFFF5F5F7), dark.textPrimary)
        assertEquals(Color(0xFFA1A1A6), dark.textSecondary)

        // Light Canvas Tokens (Sprint Porcelain)
        assertEquals(Color(0xFFF5F4F0), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surface)
        assertEquals(Color(0xFFEAE9E5), light.surfaceElevated)
        assertEquals(Color(0xFF171716), light.textPrimary)
        assertEquals(Color(0xFF64645F), light.textSecondary)
    }

    @Test
    fun testLightModeProgressAccentDiffersFromBrandFill() {
        val dark = darkSprintColors()
        val light = lightSprintColors()

        // In dark mode, brand accent and progress accent are both Sprint Orange (#FF5938)
        assertEquals(dark.brandAccent, dark.progressAccent)

        // In light mode (Sprint Porcelain), graphical progress accent is vermilion (#E64B2E)
        // and accessible text-action orange is (#B3341E)
        assertNotEquals(light.brandAccent, light.progressAccent)
        assertEquals(Color(0xFFFF5938), light.brandAccent)
        assertEquals(Color(0xFFE64B2E), light.progressAccent)
        assertEquals(Color(0xFFB3341E), light.textActionAccent)
    }

    @Test
    fun testCriticalContrastRequirements() {
        val dark = darkSprintColors()
        val light = lightSprintColors()

        // Helper to compute WCAG 2.2 relative luminance
        fun relativeLuminance(color: Color): Double {
            fun channelLum(c: Float): Double {
                val v = c.toDouble()
                return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channelLum(color.red) + 0.7152 * channelLum(color.green) + 0.0722 * channelLum(color.blue)
        }

        fun contrastRatio(c1: Color, c2: Color): Double {
            val l1 = relativeLuminance(c1)
            val l2 = relativeLuminance(c2)
            val lighter = max(l1, l2)
            val darker = min(l1, l2)
            return (lighter + 0.05) / (darker + 0.05)
        }

        for (palette in listOf(dark, light)) {
            assertTrue(contrastRatio(palette.onBrandAccent, palette.brandAccent) >= 4.5)
            for (status in listOf(palette.statusSuccess, palette.statusWarning, palette.statusError)) {
                assertTrue(contrastRatio(status, palette.surface) >= 4.5)
            }
        }

        // Dark Theme Contrast on Surface (#1C1C1E)
        val darkTextPrimaryContrast = contrastRatio(dark.textPrimary, dark.surface)
        val darkTextSecondaryContrast = contrastRatio(dark.textSecondary, dark.surface)
        assertTrue("Dark textPrimary contrast ($darkTextPrimaryContrast) must be >= 7.0", darkTextPrimaryContrast >= 7.0)
        assertTrue("Dark textSecondary contrast ($darkTextSecondaryContrast) must be >= 4.5", darkTextSecondaryContrast >= 4.5)

        // Light Theme Contrast on Surface (#FFFFFF)
        val lightTextPrimaryContrast = contrastRatio(light.textPrimary, light.surface)
        val lightTextSecondaryContrast = contrastRatio(light.textSecondary, light.surface)
        val lightTextActionAccentContrast = contrastRatio(light.textActionAccent, light.surface)
        val lightProgressAccentContrast = contrastRatio(light.progressAccent, light.surface)
        assertTrue("Light textPrimary contrast ($lightTextPrimaryContrast) must be >= 7.0", lightTextPrimaryContrast >= 7.0)
        assertTrue("Light textSecondary contrast ($lightTextSecondaryContrast) must be >= 4.5", lightTextSecondaryContrast >= 4.5)
        assertTrue("Light textActionAccent contrast ($lightTextActionAccentContrast) must be >= 4.5", lightTextActionAccentContrast >= 4.5)
        assertTrue("Light progressAccent graphical contrast ($lightProgressAccentContrast) must be >= 3.0", lightProgressAccentContrast >= 3.0)

        // Light Theme Category Accents on Surface (#FFFFFF) must all pass WCAG AA (>= 4.5:1)
        val catActivityContrast = contrastRatio(light.categoryActivity, light.surface)
        val catSleepContrast = contrastRatio(light.categorySleep, light.surface)
        val catHeartContrast = contrastRatio(light.categoryHeart, light.surface)
        val catHydrationContrast = contrastRatio(light.categoryHydration, light.surface)
        val catNutritionContrast = contrastRatio(light.categoryNutrition, light.surface)
        val catRecoveryContrast = contrastRatio(light.categoryRecovery, light.surface)

        assertTrue("Activity ($catActivityContrast) >= 4.5", catActivityContrast >= 4.5)
        assertTrue("Sleep ($catSleepContrast) >= 4.5", catSleepContrast >= 4.5)
        assertTrue("Heart ($catHeartContrast) >= 4.5", catHeartContrast >= 4.5)
        assertTrue("Hydration ($catHydrationContrast) >= 4.5", catHydrationContrast >= 4.5)
        assertTrue("Nutrition ($catNutritionContrast) >= 4.5", catNutritionContrast >= 4.5)
        assertTrue("Recovery ($catRecoveryContrast) >= 4.5", catRecoveryContrast >= 4.5)
    }

    @Test
    fun testSpatialScaleMonotonicityAndTouchTarget() {
        val spacing = SprintSpacing()

        assertTrue(spacing.space4 < spacing.space8)
        assertTrue(spacing.space8 < spacing.space12)
        assertTrue(spacing.space12 < spacing.space16)
        assertTrue(spacing.space16 < spacing.space20)
        assertTrue(spacing.space20 < spacing.space24)
        assertTrue(spacing.space24 < spacing.space32)
        assertTrue(spacing.space32 < spacing.space40)
        assertTrue(spacing.space40 < spacing.space48)

        // Minimum interactive target must be at least 48dp
        assertTrue(spacing.minimumTouchTarget >= 48.dp)
    }

    @Test
    fun testShapeRoleHierarchy() {
        val shapes = SprintShapes()

        // Verify shape tokens are instantiated and accessible
        assertNotEquals(shapes.panelStandard, shapes.controlSmall)
        assertNotEquals(shapes.panelHero, shapes.button)
    }
}
