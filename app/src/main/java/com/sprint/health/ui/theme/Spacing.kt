package com.sprint.health.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Sprint 4dp-Based Spatial Grid System.
 * Authoritative source: DESIGN.md & .agents/skills/sprint-design/references/spacing.md
 */
@Immutable
data class SprintSpacing(
    // Base 4dp scale tokens
    val space4: Dp = 4.dp,
    val space8: Dp = 8.dp,
    val space12: Dp = 12.dp,
    val space16: Dp = 16.dp,
    val space20: Dp = 20.dp,
    val space24: Dp = 24.dp,
    val space32: Dp = 32.dp,
    val space40: Dp = 40.dp,
    val space48: Dp = 48.dp,

    // Semantic layout roles
    val screenHorizontalCompact: Dp = 20.dp,
    val screenHorizontal: Dp = 24.dp,
    val panelPadding: Dp = 18.dp,
    val sectionSpacing: Dp = 28.dp,
    val itemSpacing: Dp = 12.dp,
    val minimumTouchTarget: Dp = 48.dp
)

val LocalSprintSpacing = staticCompositionLocalOf { SprintSpacing() }
