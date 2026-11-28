package com.sprint.health.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * Sprint Athletic Shape System (Apple × Motorsport).
 * Authoritative source: DESIGN.md & .agents/skills/sprint-design/references/spacing.md
 */
@Immutable
data class SprintShapes(
    val controlSmall: CornerBasedShape = RoundedCornerShape(12.dp),
    val button: CornerBasedShape = RoundedCornerShape(16.dp),
    val panelStandard: CornerBasedShape = RoundedCornerShape(24.dp),
    val panelHero: CornerBasedShape = RoundedCornerShape(28.dp),
    val sheet: CornerBasedShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    val pill: CornerBasedShape = CircleShape,
    val floatingCapsule: CornerBasedShape = CircleShape
)

val MaterialShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val LocalSprintShapes = staticCompositionLocalOf { SprintShapes() }
