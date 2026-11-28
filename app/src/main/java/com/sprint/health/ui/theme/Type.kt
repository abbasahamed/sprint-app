package com.sprint.health.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.sprint.health.R

/**
 * Sprint Athletic Typography System (Apple × Motorsport).
 * Authoritative source: DESIGN.md & .agents/skills/sprint-design/references/typography.md
 */

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_black, FontWeight.Black)
)

val BarlowCondensedFontFamily = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold)
)

/**
 * Semantic Typography Tokens for Sprint.
 *
 * Implements Sprint Editorial Bold (75% Apple Fitness / Apple Studio × 25% Athletic Precision).
 * Uses bundled Inter v4.0 for all primary typography, screen titles, section headings,
 * metrics, telemetry, and navigation. Reserves Barlow Condensed strictly for workout HUD timers.
 */
@Immutable
data class SprintTypography(
    val screenTitle: TextStyle,
    val sectionHeading: TextStyle,
    val heroActivityNumber: TextStyle,
    val workoutTimer: TextStyle,
    val largeMetric: TextStyle,
    val secondaryMetric: TextStyle,
    val componentTitle: TextStyle,
    val body: TextStyle,
    val bodyMedium: TextStyle,
    val button: TextStyle,
    val supportingLabel: TextStyle,
    val caption: TextStyle,
    val displayLarge: TextStyle = largeMetric,
    val sectionTitle: TextStyle = sectionHeading,
    val cardTitle: TextStyle = componentTitle,
    val metricHero: TextStyle = heroActivityNumber,
    val metricLarge: TextStyle = largeMetric,
    val metricMedium: TextStyle = secondaryMetric,
    val metricUnit: TextStyle = supportingLabel,
    val bodyLarge: TextStyle = body,
    val buttonLabel: TextStyle = button,
    val navigationLabel: TextStyle = supportingLabel,
    val captionMicro: TextStyle = caption.copy(
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    ),
    val badge: TextStyle = caption.copy(
        fontWeight = FontWeight.SemiBold
    ),
    val accountTitle: TextStyle = screenTitle.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    )
) {
    // Semantic aliases aligning design system vocabulary across roles
    val displayHero: TextStyle get() = heroActivityNumber
    val displayMetric: TextStyle get() = largeMetric
    val headlineLarge: TextStyle get() = screenTitle
    val headlineMedium: TextStyle get() = sectionHeading
    val titleLarge: TextStyle get() = sectionHeading
    val titleMedium: TextStyle get() = componentTitle
    val labelLarge: TextStyle get() = button
    val labelSmall: TextStyle get() = supportingLabel
    val numericPrimary: TextStyle get() = largeMetric
    val numericSecondary: TextStyle get() = secondaryMetric
}

/**
 * Global Design System Typography Scale Factor for Sprint Experience 3.0 (+3.5%).
 */
const val SPRINT_TYPOGRAPHY_SCALE_FACTOR = 1.035f

/**
 * Scales a [TextStyle]'s fontSize and lineHeight by [scale] (defaults to 1.035f = +3.5%).
 * Scales letterSpacing only if specified and non-zero to preserve optical kerning.
 */
fun TextStyle.scaled(scale: Float = SPRINT_TYPOGRAPHY_SCALE_FACTOR): TextStyle {
    if (scale == 1.0f) return this
    val scaledFontSize = if (fontSize.isSpecified) (fontSize.value * scale).sp else fontSize
    val scaledLineHeight = if (lineHeight.isSpecified) (lineHeight.value * scale).sp else lineHeight
    val scaledLetterSpacing = if (letterSpacing.isSpecified && letterSpacing.value != 0f) {
        (letterSpacing.value * scale).sp
    } else {
        letterSpacing
    }
    return copy(
        fontSize = scaledFontSize,
        lineHeight = scaledLineHeight,
        letterSpacing = scaledLetterSpacing
    )
}

/**
 * Creates a scaled copy of this [SprintTypography] instance with all styles scaled by [scale].
 */
fun SprintTypography.scaled(scale: Float = SPRINT_TYPOGRAPHY_SCALE_FACTOR): SprintTypography {
    if (scale == 1.0f) return this
    return copy(
        screenTitle = screenTitle.scaled(scale),
        sectionHeading = sectionHeading.scaled(scale),
        heroActivityNumber = heroActivityNumber.scaled(scale),
        workoutTimer = workoutTimer.scaled(scale),
        largeMetric = largeMetric.scaled(scale),
        secondaryMetric = secondaryMetric.scaled(scale),
        componentTitle = componentTitle.scaled(scale),
        body = body.scaled(scale),
        bodyMedium = bodyMedium.scaled(scale),
        button = button.scaled(scale),
        supportingLabel = supportingLabel.scaled(scale),
        caption = caption.scaled(scale),
        displayLarge = displayLarge.scaled(scale),
        sectionTitle = sectionTitle.scaled(scale),
        cardTitle = cardTitle.scaled(scale),
        metricHero = metricHero.scaled(scale),
        metricLarge = metricLarge.scaled(scale),
        metricMedium = metricMedium.scaled(scale),
        metricUnit = metricUnit.scaled(scale),
        bodyLarge = bodyLarge.scaled(scale),
        buttonLabel = buttonLabel.scaled(scale),
        navigationLabel = navigationLabel.scaled(scale),
        captionMicro = captionMicro.scaled(scale),
        badge = badge.scaled(scale),
        accountTitle = accountTitle.scaled(scale)
    )
}

/**
 * Unscaled baseline (1.0x) design tokens.
 */
val BaselineSprintTypography = SprintTypography(
    screenTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp
    ),
    sectionHeading = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    heroActivityNumber = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 62.sp,
        lineHeight = 66.sp,
        letterSpacing = (-1.0).sp,
        fontFeatureSettings = "tnum"
    ),
    workoutTimer = TextStyle(
        fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 76.sp,
        lineHeight = 80.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    largeMetric = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    secondaryMetric = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    componentTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    body = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    button = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    supportingLabel = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    caption = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    sectionTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    cardTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp
    ),
    metricHero = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 62.sp,
        lineHeight = 66.sp,
        letterSpacing = (-1.0).sp,
        fontFeatureSettings = "tnum"
    ),
    metricLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    metricMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    metricUnit = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    buttonLabel = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    navigationLabel = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    captionMicro = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    ),
    badge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    accountTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    )
)

/**
 * Production Sprint typography scaled by +3.5% (1.035x) across all design tokens.
 */
val DefaultSprintTypography = BaselineSprintTypography.scaled(SPRINT_TYPOGRAPHY_SCALE_FACTOR)

/**
 * Material 3 Typography Bridge.
 */
val MaterialTypography = Typography(
    displayLarge = DefaultSprintTypography.heroActivityNumber,
    headlineLarge = DefaultSprintTypography.screenTitle,
    displayMedium = DefaultSprintTypography.largeMetric,
    displaySmall = DefaultSprintTypography.largeMetric,
    headlineMedium = DefaultSprintTypography.sectionHeading,
    headlineSmall = DefaultSprintTypography.sectionHeading,
    titleLarge = DefaultSprintTypography.sectionHeading,
    titleSmall = DefaultSprintTypography.supportingLabel,
    titleMedium = DefaultSprintTypography.componentTitle,
    bodyLarge = DefaultSprintTypography.body,
    bodyMedium = DefaultSprintTypography.bodyMedium,
    bodySmall = DefaultSprintTypography.supportingLabel,
    labelLarge = DefaultSprintTypography.button,
    labelMedium = DefaultSprintTypography.supportingLabel,
    labelSmall = DefaultSprintTypography.caption
)

val LocalSprintTypography = staticCompositionLocalOf { DefaultSprintTypography }
