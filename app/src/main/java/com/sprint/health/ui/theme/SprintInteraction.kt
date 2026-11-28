package com.sprint.health.ui.theme

import android.animation.ValueAnimator
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/** Observe system changes rather than caching animation permission at first composition. */
@Composable
internal fun rememberSprintMotionEnabled(): Boolean {
    val resolver=LocalContext.current.contentResolver
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(resolver) {
        val observer=object:ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange:Boolean) { enabled=ValueAnimator.areAnimatorsEnabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

enum class SprintHaptic { Selection, Confirmation, Warning }

/** View API honors Android's haptic setting; no vibration permission or custom waveform. */
@Composable
fun rememberSprintHaptic(): (SprintHaptic)->Unit {
    val view=LocalView.current
    val enabled=SprintTheme.motion.animationsEnabled
    return remember(view,enabled) { { event ->
        if(enabled && view.isHapticFeedbackEnabled) view.performHapticFeedback(when(event) {
            SprintHaptic.Selection -> HapticFeedbackConstants.CLOCK_TICK
            SprintHaptic.Confirmation -> if(Build.VERSION.SDK_INT>=30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            SprintHaptic.Warning -> HapticFeedbackConstants.LONG_PRESS
        })
        Unit
    } }
}
