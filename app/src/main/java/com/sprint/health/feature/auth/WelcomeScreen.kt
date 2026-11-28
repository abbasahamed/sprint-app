package com.sprint.health.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sprint.health.R
import com.sprint.health.ui.components.*
import com.sprint.health.ui.theme.SprintTheme

/**
 * Sprint Welcome Experience (Concept 3: Atelier Minimalist).
 *
 * Core Redesign Features:
 * - 140dp Sprint Kinetic Chronometer hero replacing generic shield icon
 * - Disciplined 4dp grid spatial hierarchy eliminating vacant vertical void
 * - Clear 3-tier action architecture:
 *   1. Full-width primary pill CTA ("Create Account")
 *   2. Split secondary card row ("Email Sign In" + "Google")
 *   3. Dedicated, trustworthy Private Guest Mode card with offline-first disclosure
 * - Complete preservation of Supabase auth routing, configuration warnings, and error recovery
 */
@Composable
fun WelcomeScreen(
    onNavigateToRegister: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onContinueAsGuest: () -> Unit,
    isConfigurationRequired: Boolean = false,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {},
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
            .imePadding()
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(spacing.space24))

        // 1. Hero Section: Kinetic Chronometer + Brand Hierarchy
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            SprintKineticChronometer(
                modifier = Modifier.padding(top = spacing.space12)
            )

            Spacer(modifier = Modifier.height(spacing.space24))

            Text(
                text = stringResource(R.string.sprint_ui_sprint_8ca154),
                style = SprintTheme.typography.screenTitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(spacing.space4))

            Text(
                text = stringResource(R.string.sprint_ui_train_smarter_move_more_e43823),
                style = SprintTheme.typography.bodyMedium,
                color = colors.brandAccent
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            Text(
                text = stringResource(R.string.sprint_ui_your_activity_workouts_and_goals_in_one__bd5bc4),
                style = SprintTheme.typography.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .padding(horizontal = spacing.space12)
            )

            if (isConfigurationRequired) {
                Spacer(modifier = Modifier.height(spacing.space20))
                SprintPanel(elevated = true) {
                    Column(modifier = Modifier.padding(spacing.space16)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                        ) {
                            SprintIcon(icon = R.drawable.sprint_info, tint = colors.brandAccent, size = 18.dp)
                            Text(
                                text = stringResource(R.string.sprint_ui_online_sign_in_unavailable_82e962),
                                style = SprintTheme.typography.componentTitle,
                                color = colors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(spacing.space4))
                        Text(
                            text = stringResource(R.string.sprint_ui_online_sign_in_is_unavailable_in_this_bu_664d84),
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(spacing.space16))
                SprintPanel(elevated = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.space12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errorMessage,
                            style = SprintTheme.typography.caption,
                            color = colors.statusError,
                            modifier = Modifier.weight(1f)
                        )
                        SprintTextAction(label = stringResource(R.string.sprint_ui_dismiss_70afe9), onClick = onDismissError)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space32))

        // 2. Action Hierarchy: Primary CTA + Split Secondary Row + Private Guest Mode
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
        ) {
            // Tier 1: Primary Full-Width Athletic Action
            SprintPrimaryButton(
                label = stringResource(R.string.sprint_ui_create_account_aaf374),
                onClick = onNavigateToRegister,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = SprintTheme.shapes.pill
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            // Tier 2: Email & Google. Side by side only when both full labels fit on one line;
            // otherwise they stack so neither label is clipped or broken mid-word.
            val emailLabel = stringResource(R.string.sprint_ui_sign_in_with_email_72c9a1)
            val googleLabel = stringResource(R.string.sprint_ui_continue_with_google_ccc5b0)
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val buttonStyle = SprintTheme.typography.button
            val density = androidx.compose.ui.platform.LocalDensity.current
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val half = (maxWidth - spacing.space12) / 2
                // Icon 18dp + gap 8dp + horizontal padding 2 × 12dp + border allowance.
                val chrome = 18.dp + spacing.space8 + spacing.space12 * 2 + 4.dp
                val fitsSideBySide = listOf(emailLabel, googleLabel).all { label ->
                    with(density) { measurer.measure(label, buttonStyle, maxLines = 1).size.width.toDp() } + chrome <= half
                }
                if (fitsSideBySide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space12)
                    ) {
                        SprintSecondaryCardButton(emailLabel, onNavigateToLogin, Modifier.weight(1f), icon = R.drawable.sprint_mail)
                        SprintSecondaryCardButton(googleLabel, onGoogleSignIn, Modifier.weight(1f), icon = R.drawable.sprint_google)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.space8)) {
                        SprintSecondaryCardButton(emailLabel, onNavigateToLogin, Modifier.fillMaxWidth(), icon = R.drawable.sprint_mail)
                        SprintSecondaryCardButton(googleLabel, onGoogleSignIn, Modifier.fillMaxWidth(), icon = R.drawable.sprint_google)
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.space12))

            // Tier 3: Dedicated Private Guest Mode Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(SprintTheme.shapes.panelStandard)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.divider, SprintTheme.shapes.panelStandard)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.sprint_ui_continue_as_guest_4baa1b),
                        onClick = onContinueAsGuest
                    )
                    .padding(horizontal = spacing.space16, vertical = spacing.space12)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.space12)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(1.dp, colors.divider, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        SprintIcon(
                            icon = R.drawable.sprint_lock,
                            tint = colors.brandAccent,
                            size = 18.dp
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sprint_ui_continue_as_guest_4baa1b),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Offline mode · Saved privately on device",
                            style = SprintTheme.typography.caption,
                            color = colors.textSecondary
                        )
                    }

                    SprintIcon(
                        icon = R.drawable.sprint_chevron_end,
                        tint = colors.textSecondary,
                        size = 18.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.space16))

            // Privacy Footnote Disclosure
            Text(
                text = stringResource(R.string.sprint_ui_you_choose_what_to_connect_and_whether_t_9af415),
                style = SprintTheme.typography.caption,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = spacing.space8)
            )

            Spacer(modifier = Modifier.height(spacing.space24))
        }
    }
}
