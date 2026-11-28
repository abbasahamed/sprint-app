package com.sprint.health.feature.health.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.components.SprintIconButton
import com.sprint.health.ui.components.rememberBottomBarClearance
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun HealthDetailScaffold(
    title: String,
    category: String,
    onBack: () -> Unit,
    isDevelopment: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val scrollState = rememberScrollState()
    val bottomClearance = rememberBottomBarClearance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(scrollState)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        // Header with Back button and breadcrumb
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_back_b52b36),
                onClick = onBack,
                filled = true
            )
            Spacer(Modifier.width(space.space12))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space.space8)
                ) {
                    Text(
                        text = category,
                        style = SprintTheme.typography.supportingLabel,
                        color = colors.textSecondary
                    )
                    if (isDevelopment) {
                        Box(
                            modifier = Modifier
                                .clip(SprintTheme.shapes.pill)
                                .background(colors.surfaceElevated)
                                .padding(horizontal = space.space8, vertical = 2.dp)
                        ) {
                            Text(
                                stringResource(R.string.sprint_demo_badge),
                                style = SprintTheme.typography.caption,
                                color = colors.textActionAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Text(
                    text = title,
                    modifier = Modifier.semantics { heading() },
                    style = SprintTheme.typography.screenTitle,
                    color = colors.textPrimary
                )
            }
        }

        // Screen Body Content
        content()
    }
}

