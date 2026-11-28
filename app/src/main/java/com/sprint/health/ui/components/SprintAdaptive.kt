package com.sprint.health.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.sprint.health.ui.theme.SprintTheme

/** Label/value pairs reflow instead of squeezing personal details at accessibility sizes. */
@Composable
fun SprintLabeledValue(label:String, value:String, modifier:Modifier=Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val stacked=LocalDensity.current.fontScale>=1.3f || maxWidth<androidx.compose.ui.unit.Dp(280f)
        val caption: @Composable ()->Unit = { Text(label,style=SprintTheme.typography.supportingLabel,color=SprintTheme.colors.textSecondary) }
        val content: @Composable ()->Unit = { Text(value,style=SprintTheme.typography.bodyMedium,color=SprintTheme.colors.textPrimary) }
        if(stacked) Column(verticalArrangement=Arrangement.spacedBy(SprintTheme.spacing.space4)) { caption();content() }
        else Row(horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { caption() }
            Spacer(Modifier.width(SprintTheme.spacing.space12))
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) { content() }
        }
    }
}
