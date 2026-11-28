package com.sprint.health.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Subtle Hairline Divider.
 */
@Composable
fun SprintDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 1.dp,
    color: Color = SprintTheme.colors.divider
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(thickness)
            .background(color)
    )
}
