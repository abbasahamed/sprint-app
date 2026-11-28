package com.sprint.health.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Foundation Screen Container.
 *
 * Ensures edge-to-edge rendering with theme background and safe drawing insets.
 */
@Composable
fun SprintScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SprintTheme.colors.background)
            .safeDrawingPadding(),
        content = content
    )
}
