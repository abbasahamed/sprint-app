package com.sprint.health.feature.auth

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.SprintIcon
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.theme.SprintTheme
import kotlinx.coroutines.delay

@Composable
fun CheckEmailScreen(
    email: String,
    onResendEmail: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val scrollState = rememberScrollState()

    var resendCooldown by rememberSaveable { mutableIntStateOf(0) }
    var resendNotice by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(resendCooldown) {
        if (resendCooldown > 0) {
            delay(1000L)
            resendCooldown -= 1
        }
    }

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
                    icon = R.drawable.sprint_mail,
                    tint = colors.brandAccent,
                    size = 32.dp
                )
            }

            Spacer(modifier = Modifier.height(spacing.space24))

            Text(
                text = stringResource(R.string.sprint_ui_check_your_email_fab9f4),
                style = SprintTheme.typography.accountTitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            Text(
                text = stringResource(R.string.sprint_ui_we_sent_a_confirmation_link_to_ab9b81),
                style = SprintTheme.typography.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(spacing.space4))

            Text(
                text = email,
                style = SprintTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(spacing.space24))

            SprintPanel(elevated = true) {
                Column(modifier = Modifier.padding(spacing.space16)) {
                    Text(
                        text = stringResource(R.string.sprint_ui_next_steps_3f170c),
                        style = SprintTheme.typography.componentTitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(spacing.space8))
                    Text(
                        text = stringResource(R.string.sprint_ui_1_open_the_verification_email_in_your_in_5b77db),
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }

            if (resendNotice != null) {
                Spacer(modifier = Modifier.height(spacing.space16))
                Text(
                    text = resendNotice.orEmpty(),
                    style = SprintTheme.typography.caption,
                    color = colors.textActionAccent,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(spacing.space32))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            SprintSecondaryButton(
                label = if (resendCooldown > 0) "Resend in ${resendCooldown}s" else "Resend verification email",
                onClick = {
                    onResendEmail()
                    resendCooldown = 60
                    resendNotice = "Verification email resent."
                },
                enabled = resendCooldown == 0,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(spacing.space12))

            SprintPrimaryButton(
                label = stringResource(R.string.sprint_ui_back_to_sign_in_c65048),
                onClick = onBackToLogin,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(spacing.space32))
        }
    }
}
