package com.sprint.health

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.content.res.ResourcesCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.sprint.health.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class RuntimeTypographyTest {
    @get:Rule val compose = createComposeRule()
    @Test fun composeResolvesBundledFontsAtTheirDeclaredWeights() {
        val resolved = mutableListOf<Pair<Typeface, Int>>()
        compose.setContent {
            val resolver = LocalFontFamilyResolver.current
            val fonts = listOf(
                Triple(InterFontFamily, FontWeight.Normal, R.font.inter_regular),
                Triple(InterFontFamily, FontWeight.Medium, R.font.inter_medium),
                Triple(InterFontFamily, FontWeight.SemiBold, R.font.inter_semibold),
                Triple(InterFontFamily, FontWeight.Bold, R.font.inter_bold),
                Triple(InterFontFamily, FontWeight.ExtraBold, R.font.inter_extrabold),
                Triple(InterFontFamily, FontWeight.Black, R.font.inter_black),
                Triple(BarlowCondensedFontFamily, FontWeight.Bold, R.font.barlow_condensed_bold)
            ).map { (family, weight, resource) ->
                (resolver.resolve(family, weight, FontStyle.Normal, FontSynthesis.None).value as Typeface) to resource
            }
            SideEffect { resolved.clear(); resolved.addAll(fonts) }
        }
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for ((actual, resource) in resolved) {
            val expected = ResourcesCompat.getFont(context, resource)!!
            val runtimePaint = Paint().apply { typeface = actual; textSize = 100f }
            val assetPaint = Paint().apply { typeface = expected; textSize = 100f }
            for (text in listOf("Sprint Activity", "8,432 1.75", "Workout 00:42")) {
                assertEquals("Runtime font must match bundled resource $resource", assetPaint.measureText(text), runtimePaint.measureText(text), 0.01f)
            }
            assertNotEquals("Font must not fall back to system default", Typeface.DEFAULT, actual)
        }
        assertEquals(7, resolved.size)
    }
}
