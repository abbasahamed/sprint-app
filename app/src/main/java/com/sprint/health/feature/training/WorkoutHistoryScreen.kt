package com.sprint.health.feature.training

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.data.workout.WorkoutSession
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun WorkoutHistoryScreen(
    viewModel: WorkoutHistoryViewModel,
    onBack: () -> Unit,
    onSelectWorkout: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing
    val bottomClearance = rememberBottomBarClearance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = space.screenHorizontalCompact)
            .padding(top = space.space12),
        verticalArrangement = Arrangement.spacedBy(space.space16)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space.space12)
        ) {
            SprintIconButton(
                icon = R.drawable.sprint_chevron_start,
                label = stringResource(R.string.sprint_ui_back_b52b36),
                onClick = onBack
            )
            Text(
                text = stringResource(R.string.sprint_ui_workout_history_7f1574),
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                style = SprintTheme.typography.screenTitle,
                color = colors.textPrimary
            )
        }

        if (state.completedWorkouts.isEmpty()) {
            SprintGlassCard(modifier = Modifier.padding(bottom = bottomClearance)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = space.space32),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(space.space12)
                ) {
                    SprintIcon(R.drawable.sprint_training, tint = colors.brandAccent, size = 36.dp)
                    Text(
                        text = stringResource(R.string.sprint_ui_no_completed_workouts_yet_347ae2),
                        style = SprintTheme.typography.sectionHeading,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.sprint_ui_finished_workouts_will_appear_here_with__3d6f97),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomClearance),
                verticalArrangement = Arrangement.spacedBy(space.space12)
            ) {
                items(state.completedWorkouts) { workout ->
                    WorkoutHistoryCard(
                        workout = workout,
                        onClick = { onSelectWorkout(workout.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkoutHistoryCard(
    workout: WorkoutSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val space = SprintTheme.spacing

    val minutes = workout.elapsedSeconds / 60
    val seconds = workout.elapsedSeconds % 60
    val durationText = "${minutes}m ${seconds}s"

    val completedSets = workout.exercises.flatMap { it.sets }.filter { it.isCompleted }
    val totalVolumeKg = completedSets.sumOf { (it.weightGrams ?: 0).toLong() * (it.reps ?: 0) } / 1000.0

    val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val dateText = workout.localDate.format(dateFormatter)

    SprintGlassCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(space.space8)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = dateText,
                    style = SprintTheme.typography.caption,
                    color = colors.textActionAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = durationText,
                    style = SprintTheme.typography.caption,
                    color = colors.textSecondary
                )
            }

            Text(
                text = workout.title,
                style = SprintTheme.typography.sectionHeading,
                color = colors.textPrimary
            )

            SprintDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(stringResource(R.string.sprint_ui_exercises_4dc503), style = SprintTheme.typography.caption, color = colors.textSecondary)
                    Text(if (workout.exercises.isEmpty()) "—" else "${workout.exercises.size}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.sprint_ui_sets_2ab262), style = SprintTheme.typography.caption, color = colors.textSecondary)
                    Text(if (workout.exercises.isEmpty()) "—" else "${completedSets.size}", style = SprintTheme.typography.secondaryMetric, color = colors.textPrimary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.sprint_ui_volume_3b18e8), style = SprintTheme.typography.caption, color = colors.textSecondary)
                    Text(
                        if (totalVolumeKg > 0) "${String.format(Locale.US, "%.1f", totalVolumeKg)} kg" else "—",
                        style = SprintTheme.typography.secondaryMetric,
                        color = colors.textActionAccent
                    )
                }
            }
        }
    }
}
