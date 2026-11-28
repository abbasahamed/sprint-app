package com.sprint.health.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Superellipse shape providing continuous curvature (squircle) matching Apple design aesthetics.
 * n = 5f provides the authentic continuous curvature profile.
 */
class SquircleShape(
    private val n: Float = 5f,
    private val steps: Int = 120
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val a = size.width / 2f
        val b = size.height / 2f
        val path = Path()
        for (i in 0..steps) {
            val t = (2.0 * PI * i / steps).toFloat()
            val c = cos(t)
            val s = sin(t)
            val x = a + a * sign(c) * abs(c).pow(2f / n)
            val y = b + b * sign(s) * abs(s).pow(2f / n)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Reusable paired symbol representing an outline state and a filled state.
 */
data class SprintSymbol(
    @DrawableRes val outline: Int,
    @DrawableRes val fill: Int = outline
)

/**
 * Sprint Standard Icon Sizing Hierarchy.
 * Adheres to Apple-inspired optical alignment and stroke consistency.
 */
object SprintIconSize {
    val Small: Dp = 16.dp
    val Standard: Dp = 20.dp
    val Toolbar: Dp = 22.dp
    val Feature: Dp = 24.dp
    val Large: Dp = 32.dp
}

/**
 * Authoritative Centralized Sprint Paired Symbols.
 * Based on Phosphor Icons geometry (MIT License).
 */
object SprintSymbols {
    // Navigation (Paired Outline & Filled)
    val Home = SprintSymbol(R.drawable.sprint_home, R.drawable.sprint_home_filled)
    val Health = SprintSymbol(R.drawable.sprint_health, R.drawable.sprint_health_filled)
    val Training = SprintSymbol(R.drawable.sprint_training, R.drawable.sprint_training_filled)
    val Trends = SprintSymbol(R.drawable.sprint_trends, R.drawable.sprint_trends_filled)

    // Health Metrics
    val Steps = SprintSymbol(R.drawable.sprint_steps, R.drawable.sprint_steps_filled)
    val Distance = SprintSymbol(R.drawable.sprint_distance, R.drawable.sprint_distance_filled)
    val ActiveEnergy = SprintSymbol(R.drawable.sprint_energy, R.drawable.sprint_energy_filled)
    val ActiveTime = SprintSymbol(R.drawable.sprint_time, R.drawable.sprint_time_filled)
    val ActiveDays = SprintSymbol(R.drawable.sprint_activity_consistency, R.drawable.sprint_activity_consistency_filled)
    val Sleep = SprintSymbol(R.drawable.sprint_sleep, R.drawable.sprint_sleep_filled)
    val Hydration = SprintSymbol(R.drawable.sprint_hydration, R.drawable.sprint_hydration_filled)
    val Weight = SprintSymbol(R.drawable.sprint_weight, R.drawable.sprint_weight_filled)

    // Training Movements & Equipment
    val Barbell = SprintSymbol(R.drawable.sprint_barbell)
    val Dumbbell = SprintSymbol(R.drawable.sprint_training, R.drawable.sprint_training_filled)
    val Bodyweight = SprintSymbol(R.drawable.sprint_bodyweight)
    val Walking = SprintSymbol(R.drawable.sprint_steps, R.drawable.sprint_steps_filled)
    val Running = SprintSymbol(R.drawable.sprint_running)
    val Cycling = SprintSymbol(R.drawable.sprint_cycling)
    val JumpRope = SprintSymbol(R.drawable.sprint_jump_rope)
    val Mobility = SprintSymbol(R.drawable.sprint_mobility)
    val Core = SprintSymbol(R.drawable.sprint_core)
    val Timer = SprintSymbol(R.drawable.sprint_time, R.drawable.sprint_time_filled)

    // Common Actions & App
    val Search = SprintSymbol(R.drawable.sprint_search)
    val Back = SprintSymbol(R.drawable.sprint_chevron_start)
    val ChevronEnd = SprintSymbol(R.drawable.sprint_chevron_end)
    val Add = SprintSymbol(R.drawable.sprint_plus)
    val Close = SprintSymbol(R.drawable.sprint_close)
    val Trash = SprintSymbol(R.drawable.sprint_trash)
    val Edit = SprintSymbol(R.drawable.sprint_edit)
    val Check = SprintSymbol(R.drawable.sprint_check)
    val Play = SprintSymbol(R.drawable.sprint_play)
    val Pause = SprintSymbol(R.drawable.sprint_pause)
    val Profile = SprintSymbol(R.drawable.sprint_profile, R.drawable.sprint_profile_filled)
    val Info = SprintSymbol(R.drawable.sprint_info)
    val Cloud = SprintSymbol(R.drawable.sprint_cloud)
    val Shield = SprintSymbol(R.drawable.sprint_shield)
    val Lock = SprintSymbol(R.drawable.sprint_lock)
    val Mail = SprintSymbol(R.drawable.sprint_mail)
}

/**
 * Authoritative Centralized Sprint Icon Mappings.
 * Maintained for backward compatibility.
 */
object SprintIcons {
    // Navigation (Paired Outline & Filled)
    val Home: Int = R.drawable.sprint_home
    val HomeFilled: Int = R.drawable.sprint_home_filled
    val Health: Int = R.drawable.sprint_health
    val HealthFilled: Int = R.drawable.sprint_health_filled
    val Training: Int = R.drawable.sprint_training
    val TrainingFilled: Int = R.drawable.sprint_training_filled
    val Trends: Int = R.drawable.sprint_trends
    val TrendsFilled: Int = R.drawable.sprint_trends_filled

    // Health Metrics
    val Steps: Int = R.drawable.sprint_steps
    val StepsFilled: Int = R.drawable.sprint_steps_filled
    val Distance: Int = R.drawable.sprint_distance
    val DistanceFilled: Int = R.drawable.sprint_distance_filled
    val ActiveEnergy: Int = R.drawable.sprint_energy
    val ActiveEnergyFilled: Int = R.drawable.sprint_energy_filled
    val ActiveTime: Int = R.drawable.sprint_time
    val ActiveTimeFilled: Int = R.drawable.sprint_time_filled
    val ActiveDays: Int = R.drawable.sprint_activity_consistency
    val ActiveDaysFilled: Int = R.drawable.sprint_activity_consistency_filled
    val Sleep: Int = R.drawable.sprint_sleep
    val SleepFilled: Int = R.drawable.sprint_sleep_filled
    val Hydration: Int = R.drawable.sprint_hydration
    val HydrationFilled: Int = R.drawable.sprint_hydration_filled
    val Weight: Int = R.drawable.sprint_weight
    val WeightFilled: Int = R.drawable.sprint_weight_filled

    // Training Movements & Equipment
    val Barbell: Int = R.drawable.sprint_barbell
    val Dumbbell: Int = R.drawable.sprint_training
    val Bodyweight: Int = R.drawable.sprint_bodyweight
    val Walking: Int = R.drawable.sprint_steps
    val Running: Int = R.drawable.sprint_running
    val Cycling: Int = R.drawable.sprint_cycling
    val JumpRope: Int = R.drawable.sprint_jump_rope
    val Mobility: Int = R.drawable.sprint_mobility
    val Core: Int = R.drawable.sprint_core
    val Timer: Int = R.drawable.sprint_time

    // Common Actions
    val Search: Int = R.drawable.sprint_search
    val Back: Int = R.drawable.sprint_chevron_start
    val ChevronEnd: Int = R.drawable.sprint_chevron_end
    val Add: Int = R.drawable.sprint_plus
    val Close: Int = R.drawable.sprint_close
    val Trash: Int = R.drawable.sprint_trash
    val Edit: Int = R.drawable.sprint_edit
    val Check: Int = R.drawable.sprint_check
    val Play: Int = R.drawable.sprint_play
    val Pause: Int = R.drawable.sprint_pause
    val Profile: Int = R.drawable.sprint_profile
    val ProfileFilled: Int = R.drawable.sprint_profile_filled
    val Info: Int = R.drawable.sprint_info
    val Cloud: Int = R.drawable.sprint_cloud
    val Shield: Int = R.drawable.sprint_shield
}

/**
 * Reusable Native Compose SprintIcon.
 */
@Composable
fun SprintIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = SprintIconSize.Standard,
    contentDescription: String? = null
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint
    )
}

/**
 * Reusable Native Compose SprintSymbolIcon supporting paired outline/fill states.
 */
@Composable
fun SprintSymbolIcon(
    symbol: SprintSymbol,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = SprintIconSize.Standard,
    contentDescription: String? = null
) {
    Icon(
        painter = painterResource(if (selected) symbol.fill else symbol.outline),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint
    )
}

/**
 * Apple-inspired Squircle Icon Tile.
 * Displays an icon centered inside a continuous-curvature superellipse tile.
 */
@Composable
fun SprintIconTile(
    symbol: SprintSymbol,
    tileColor: Color,
    modifier: Modifier = Modifier,
    iconTint: Color = Color.White,
    tileSize: Dp = 32.dp,
    glyphSize: Dp = 18.dp,
    selected: Boolean = false,
    contentDescription: String? = null
) {
    Box(
        modifier = modifier
            .size(tileSize)
            .clip(SquircleShape())
            .background(
                Brush.verticalGradient(
                    listOf(tileColor.copy(alpha = 0.94f), tileColor)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        SprintSymbolIcon(
            symbol = symbol,
            selected = selected,
            tint = iconTint,
            size = glyphSize,
            contentDescription = contentDescription
        )
    }
}
