package com.sprint.health.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Computes dynamic bottom clearance for scrollable content based on:
 * - Rendered floating capsule height (scales with fontScale: 66dp -> 72dp -> 78dp)
 * - Capsule floating offset above navigation bars (12dp)
 * - Ergonomic breathing clearance above the capsule (20dp)
 * - Actual platform navigation bar insets (0dp-48dp depending on 3-button vs gesture navigation)
 *
 * Guarantees all interactive elements and content scroll fully clear of the floating navigation
 * across standard and 200% font scaling viewports.
 */
val LocalFloatingNavigationVisible = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalNavigationViewportReserved = androidx.compose.runtime.staticCompositionLocalOf { false }

internal fun floatingBarHeight(fontScale: Float): Dp = when {
    fontScale >= 1.8f -> 78.dp
    fontScale >= 1.3f -> 72.dp
    else -> 66.dp
}

@Composable
fun rememberBottomBarClearance(): Dp {
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val barHeight = floatingBarHeight(fontScale)
    val insets = WindowInsets.navigationBars.asPaddingValues()
    val bottomInset = insets.calculateBottomPadding()
    return if (LocalFloatingNavigationVisible.current) {
        barHeight + 12.dp + 36.dp + bottomInset
    } else {
        24.dp + bottomInset
    }
}

