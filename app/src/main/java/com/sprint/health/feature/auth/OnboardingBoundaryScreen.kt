package com.sprint.health.feature.auth

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.data.auth.UserProfile
import com.sprint.health.ui.components.SprintIcon
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun OnboardingBoundaryScreen(
    profile: UserProfile,
    onCompleteOnboarding: (UserProfile) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = spacing.screenHorizontal)
            .imePadding().verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(spacing.space32))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(colors.surfaceElevated, shape = SprintTheme.shapes.pill),
                contentAlignment = Alignment.Center
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_today,
                    tint = colors.brandAccent,
                    size = 32.dp
                )
            }

            Spacer(modifier = Modifier.height(spacing.space24))

            Text(
                text = stringResource(R.string.sprint_ui_welcome_to_sprint_d15f7b),
                style = SprintTheme.typography.accountTitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(spacing.space8))

            Text(
                text = if (!profile.displayName.isNullOrBlank()) "Athlete profile: ${profile.displayName}" else "Authenticated Account",
                style = SprintTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textActionAccent,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(spacing.space24))

            SprintPanel(elevated = true) {
                Column(modifier = Modifier.padding(spacing.space16)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                    ) {
                        SprintIcon(icon = R.drawable.sprint_info, tint = colors.brandAccent, size = 20.dp)
                        Text(
                            text = stringResource(R.string.sprint_ui_phase_4_package_2_boundary_520711),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(spacing.space8))
                    Text(
                        text = stringResource(R.string.sprint_ui_your_sovereign_user_account_has_been_suc_54349b),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space32))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            SprintPrimaryButton(
                label = stringResource(R.string.sprint_ui_proceed_to_sprint_home_8b7eb2),
                onClick = { onCompleteOnboarding(profile.copy(onboardingCompleted = true)) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            SprintSecondaryButton(
                label = stringResource(R.string.sprint_ui_sign_out_61fd08),
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(spacing.space32))
        }
    }
}
