package com.sprint.health.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkM3ColorScheme = darkColorScheme(
    primary = darkSprintColors().textActionAccent,
    onPrimary = SurfaceDark,
    primaryContainer = ElevatedDark,
    onPrimaryContainer = TextPrimaryDark,
    background = SurfaceDark,
    onBackground = TextPrimaryDark,
    surface = CardDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedDark,
    onSurfaceVariant = TextSecondaryDark,
    error = StatusErrorDark,
    onError = SurfaceDark,
    secondary = darkSprintColors().textActionAccent,
    onSecondary = SurfaceDark,
    secondaryContainer = ElevatedDark,
    onSecondaryContainer = TextPrimaryDark,
    surfaceTint = androidx.compose.ui.graphics.Color.Transparent,
    outlineVariant = DividerDark,
    outline = darkSprintColors().controlBorder
)

private val LightM3ColorScheme = lightColorScheme(
    primary = SprintOrangeDark,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = ElevatedLight,
    onPrimaryContainer = TextPrimaryLight,
    background = SurfaceLight,
    onBackground = TextPrimaryLight,
    surface = CardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = ElevatedLight,
    onSurfaceVariant = TextSecondaryLight,
    error = StatusErrorLight,
    onError = CardLight,
    secondary = SprintOrangeDark,
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = SelectedSurfaceLight,
    onSecondaryContainer = TextPrimaryLight,
    surfaceTint = androidx.compose.ui.graphics.Color.Transparent,
    outlineVariant = DividerLight,
    outline = lightSprintColors().controlBorder
)

/**
 * Sprint Athletic Theme (Apple × Motorsport).
 *
 * Provides idiomatic Compose access to Sprint-specific semantic design tokens:
 * SprintTheme.colors, SprintTheme.typography, SprintTheme.spacing, SprintTheme.shapes, SprintTheme.motion.
 */
object SprintTheme {
    val colors: SprintColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSprintColors.current

    val typography: SprintTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalSprintTypography.current

    val spacing: SprintSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalSprintSpacing.current

    val shapes: SprintShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalSprintShapes.current

    val motion: SprintMotion
        @Composable
        @ReadOnlyComposable
        get() = LocalSprintMotion.current
}

@Composable
fun SprintTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val sprintColors = androidx.compose.runtime.remember(darkTheme) { if (darkTheme) darkSprintColors() else lightSprintColors() }
    val motionEnabled = rememberSprintMotionEnabled()
    val m3Colors = if (darkTheme) DarkM3ColorScheme else LightM3ColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalSprintColors provides sprintColors,
        LocalSprintTypography provides DefaultSprintTypography,
        LocalSprintSpacing provides SprintSpacing(),
        LocalSprintShapes provides SprintShapes(),
        LocalSprintMotion provides androidx.compose.runtime.remember(motionEnabled) { sprintMotion(!motionEnabled) }
    ) {
        MaterialTheme(
            colorScheme = m3Colors,
            typography = MaterialTypography,
            shapes = MaterialShapes
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides DefaultSprintTypography.body,
                content = content
            )
        }
    }
}
