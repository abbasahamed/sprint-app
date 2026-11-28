package com.sprint.health.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Sprint Athletic Design System Tokens (Apple × Motorsport).
 * Dark Appearance: Fluid Motorsport — graphite, carbon black and Sprint Orange.
 * Light Appearance: Sprint Porcelain — warm architectural neutrals, ink typography, refined vermilion accents.
 * Authoritative source: DESIGN.md & .agents/skills/sprint-design/references/colors.md
 */

// Brand Accents
val SprintOrange = Color(0xFFFF5938)
val SprintOrangeDark = Color(0xFFB3341E) // Contrast-safe accessible text-action orange for light theme
val SprintVermilionLight = Color(0xFFE64B2E) // Rich graphical progress orange for Sprint Porcelain

// Signature Dark Theme Tokens (Fluid Motorsport)
val SurfaceDark = Color(0xFF101010)
val CardDark = Color(0xFF1C1C1E)
val ElevatedDark = Color(0xFF2C2C2E)
val TextPrimaryDark = Color(0xFFF5F5F7)
val TextSecondaryDark = Color(0xFFA1A1A6)
val DividerDark = Color(0xFF38383A)
val ProgressTrackDark = Color(0xFF303032)

// Sprint Porcelain Light Theme Tokens (Warm Architectural Neutrals)
val SurfaceLight = Color(0xFFF5F4F0) // Warm porcelain background canvas
val CardLight = Color(0xFFFFFFFF) // Crisp card surface
val ElevatedLight = Color(0xFFEAE9E5) // Elevated neutral surface
val TextPrimaryLight = Color(0xFF171716) // Warm ink-black primary text
val TextSecondaryLight = Color(0xFF64645F) // Warm neutral secondary text
val MutedDecorativeLight = Color(0xFF929089) // Muted decorative or disabled context
val DividerLight = Color(0xFFE8E6E0) // Hairline divider
val CardBorderLight = Color(0xFFE9E7E2) // Subtle warm-neutral card edge
val ProgressTrackLight = Color(0xFFEEECE7) // Warm neutral circular/linear progress track

// Light Theme Selection & Training Tokens
val SelectedSurfaceLight = Color(0xFFFBE4DA) // Soft orange selection tint
val TrainingSurfaceLight = Color(0xFFFCE5DB) // Soft warm peach Training launcher
val TrainingBorderLight = Color(0xFFF4D8CA) // Subtle related Training border
val TrainingTextPrimaryLight = Color(0xFF352019) // Dark athletic typography
val TrainingTextSecondaryLight = Color(0xFF825747) // Supporting text
val TrainingActionLight = Color(0xFFE64B2E) // Rich orange circular action fill
val ChartBarNeutralLight = Color(0xFF77746E) // Readable warm-neutral unselected chart bar

// Health Category Accents (Dark Theme)
val CategoryActivityDark = Color(0xFFFF5938)
val CategorySleepDark = Color(0xFFA9A7E8)
val CategoryHeartDark = Color(0xFFFF7C90)
val CategoryHydrationDark = Color(0xFF70C6F1)
val CategoryNutritionDark = Color(0xFFD8B675)
val CategoryRecoveryDark = Color(0xFF8BC8A5)

// Health Category Accents (Light Theme - Sprint Porcelain)
val CategoryActivityLight = Color(0xFFB3341E) // Contrast-safe accessible activity accent
val CategorySleepLight = Color(0xFF6954A3) // Rich lavender
val CategoryHeartLight = Color(0xFFC53856)
val CategoryHydrationLight = Color(0xFF246E94) // Deep accessible ocean blue
val CategoryHydrationProgressLight = Color(0xFF398DB5)
val CategoryNutritionLight = Color(0xFF8A601C)
val CategoryRecoveryLight = Color(0xFF32704E) // Forest green

// Soft Category Icon Containers (Light Theme)
val CategorySleepContainerLight = Color(0xFFF0EBF8)
val CategoryHydrationContainerLight = Color(0xFFE7F1F7)
val CategoryActivityConsistencyContainerLight = Color(0xFFE8F1E9)
val CategoryRecoveryContainerLight = Color(0xFFE6F2ED)
val CategoryActivityContainerLight = Color(0xFFFBE4DA)

// Semantic Status Colors
val StatusSuccessDark = Color(0xFF34C759)
val StatusSuccessLight = Color(0xFF226D35)
val StatusWarningDark = Color(0xFFFF9F0A)
val StatusWarningLight = Color(0xFF854C00)
val StatusErrorDark = Color(0xFFFF6B60)
val StatusErrorLight = Color(0xFFC00014)

/**
 * Complete Semantic Color Palette for Sprint.
 */
@Immutable
data class SprintColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val brandAccent: Color,
    val progressAccent: Color,
    val textActionAccent: Color,
    val onBrandAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val cardBorder: Color,
    val progressTrack: Color,
    val dialMajorTick: Color,
    val dialMinorTick: Color,
    // Selection & Surface Extensions
    val selectedSurface: Color,
    val chartBarNeutral: Color,
    val trainingSurface: Color,
    val trainingBorder: Color?,
    val trainingTextPrimary: Color,
    val trainingTextSecondary: Color,
    val trainingAction: Color,
    // Health Category Accents
    val categoryActivity: Color,
    val categorySleep: Color,
    val categoryHeart: Color,
    val categoryHydration: Color,
    val categoryNutrition: Color,
    val categoryRecovery: Color,
    // Soft Category Icon Containers
    val categorySleepContainer: Color,
    val categoryHydrationContainer: Color,
    val categoryActivityConsistencyContainer: Color,
    val categoryRecoveryContainer: Color,
    val categoryActivityContainer: Color,
    // Semantic Status
    val statusSuccess: Color,
    val statusWarning: Color,
    val statusError: Color,
    val disabledContent: Color,
    val isDark: Boolean
) {
    // Accent roles are deliberately separate: the dial's orange is not a text color.
    val actionFill: Color get() = if (isDark) SprintOrange else SprintOrangeDark
    val onAction: Color get() = if (isDark) SurfaceDark else Color.White
    val controlBorder: Color get() = if (isDark) Color(0xFF85858A) else Color(0xFF807C74)
    val focus: Color get() = textActionAccent
    val navigationSurface: Color get() = if (isDark) Color(0xF618181A) else Color(0xFAF8F7F4)
    val navigationBorder: Color get() = if (isDark) Color(0xFF4D4D53) else cardBorder
    val navigationIndicator: Color get() = if (isDark) Color(0xFF303034) else selectedSurface
    val navigationIndicatorBorder: Color get() = if (isDark) Color(0xFF626269) else Color(0xFFD7B3A5)
    val navigationShadow: Color get() = if (isDark) Color.Black.copy(alpha=.35f) else Color(0x18352019)
}

fun darkSprintColors(): SprintColors = SprintColors(
    background = SurfaceDark,
    surface = CardDark,
    surfaceElevated = ElevatedDark,
    brandAccent = SprintOrange,
    progressAccent = SprintOrange,
    textActionAccent = Color(0xFFFF7054),
    onBrandAccent = SurfaceDark,
    textPrimary = TextPrimaryDark,
    textSecondary = TextSecondaryDark,
    divider = DividerDark,
    cardBorder = DividerDark,
    progressTrack = ProgressTrackDark,
    dialMajorTick = Color(0xFF85858A),
    dialMinorTick = Color(0xFF38383A),
    selectedSurface = ElevatedDark,
    chartBarNeutral = Color(0xFF77777B),
    trainingSurface = SprintOrange,
    trainingBorder = null,
    trainingTextPrimary = SurfaceDark,
    trainingTextSecondary = SurfaceDark.copy(alpha = 0.85f),
    trainingAction = SurfaceDark,
    categoryActivity = CategoryActivityDark,
    categorySleep = CategorySleepDark,
    categoryHeart = CategoryHeartDark,
    categoryHydration = CategoryHydrationDark,
    categoryNutrition = CategoryNutritionDark,
    categoryRecovery = CategoryRecoveryDark,
    categorySleepContainer = CategorySleepDark.copy(alpha = 0.15f),
    categoryHydrationContainer = CategoryHydrationDark.copy(alpha = 0.15f),
    categoryActivityConsistencyContainer = Color(0xFF253B30), // Dark desaturated green container for Active days
    categoryRecoveryContainer = CategoryRecoveryDark.copy(alpha = 0.15f),
    categoryActivityContainer = CategoryActivityDark.copy(alpha = 0.15f),
    statusSuccess = StatusSuccessDark,
    statusWarning = StatusWarningDark,
    statusError = StatusErrorDark,
    disabledContent = Color(0xFF858589),
    isDark = true
)

fun lightSprintColors(): SprintColors = SprintColors(
    background = SurfaceLight,
    surface = CardLight,
    surfaceElevated = ElevatedLight,
    brandAccent = SprintOrange,
    progressAccent = SprintVermilionLight,
    textActionAccent = SprintOrangeDark,
    onBrandAccent = Color(0xFF171716),
    textPrimary = TextPrimaryLight,
    textSecondary = TextSecondaryLight,
    divider = DividerLight,
    cardBorder = CardBorderLight,
    progressTrack = ProgressTrackLight,
    dialMajorTick = Color(0xFF807C74),
    dialMinorTick = Color(0xFFE8E6E0),
    selectedSurface = SelectedSurfaceLight,
    chartBarNeutral = ChartBarNeutralLight,
    trainingSurface = TrainingSurfaceLight,
    trainingBorder = TrainingBorderLight,
    trainingTextPrimary = TrainingTextPrimaryLight,
    trainingTextSecondary = TrainingTextSecondaryLight,
    trainingAction = TrainingActionLight,
    categoryActivity = CategoryActivityLight,
    categorySleep = CategorySleepLight,
    categoryHeart = CategoryHeartLight,
    categoryHydration = CategoryHydrationLight,
    categoryNutrition = CategoryNutritionLight,
    categoryRecovery = CategoryRecoveryLight,
    categorySleepContainer = CategorySleepContainerLight,
    categoryHydrationContainer = CategoryHydrationContainerLight,
    categoryActivityConsistencyContainer = CategoryActivityConsistencyContainerLight,
    categoryRecoveryContainer = CategoryRecoveryContainerLight,
    categoryActivityContainer = CategoryActivityContainerLight,
    statusSuccess = StatusSuccessLight,
    statusWarning = StatusWarningLight,
    statusError = StatusErrorLight,
    disabledContent = MutedDecorativeLight,
    isDark = false
)

val LocalSprintColors = staticCompositionLocalOf { darkSprintColors() }
