package com.sprint.health.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun SprintSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    showChevron: Boolean = false
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val actionWidth = maxWidth / 2
        val titleContent = @Composable { mod: Modifier ->
            Text(
                title, mod.semantics { heading() },
                style = SprintTheme.typography.sectionHeading,
                color = SprintTheme.colors.textPrimary
            )
        }
        if (showChevron && onActionClick != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SprintTheme.spacing.minimumTouchTarget)
                    .clip(SprintTheme.shapes.controlSmall)
                    .clickable(
                        onClick = onActionClick,
                        role = Role.Button,
                        onClickLabel = "$title details"
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                titleContent(Modifier)
                SprintIcon(
                    R.drawable.sprint_chevron_end,
                    tint = SprintTheme.colors.textSecondary,
                    size = 20.dp
                )
            }
        } else if (actionLabel == null || onActionClick == null) {
            titleContent(Modifier)
        } else if (LocalDensity.current.fontScale >= 1.3f || maxWidth < 280.dp) {
            Column {
                titleContent(Modifier)
                SprintTextAction(actionLabel, onActionClick, Modifier.align(Alignment.End))
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SprintTheme.spacing.space8)
            ) {
                titleContent(Modifier.weight(1f))
                SprintTextAction(actionLabel, onActionClick, Modifier.widthIn(max = actionWidth))
            }
        }
    }
}
