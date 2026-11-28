package com.sprint.health.feature.auth

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.SprintIcon
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintSecondaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun ForgotPasswordScreen(
    onRequestReset: (String) -> Unit,
    onBackToLogin: () -> Unit,
    isLoading: Boolean = false,
    successNotice: String? = null,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var email by rememberSaveable { mutableStateOf("") }
    val isEmailValid = email.isNotBlank() && email.contains("@") && email.contains(".") && !email.contains(" ")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = spacing.screenHorizontal)
            .imePadding().verticalScroll(scrollState)
    ) {
        Spacer(modifier = Modifier.height(spacing.space16))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackToLogin,
                modifier = Modifier.size(spacing.minimumTouchTarget)
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_chevron_start,
                    contentDescription = stringResource(R.string.sprint_ui_back_b52b36),
                    tint = colors.textPrimary,
                    size = 24.dp
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(spacing.space16))

        Text(
            text = stringResource(R.string.sprint_ui_recover_account_914e1e),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space4))

        Text(
            text = stringResource(R.string.sprint_ui_enter_your_email_address_and_we_ll_send__352ff3),
            style = SprintTheme.typography.body,
            color = colors.textSecondary
        )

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

        if (successNotice != null) {
            Spacer(modifier = Modifier.height(spacing.space16))
            SprintPanel(elevated = true) {
                Column(modifier = Modifier.padding(spacing.space16)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.space8)
                    ) {
                        SprintIcon(icon = R.drawable.sprint_check, tint = colors.categoryRecovery, size = 20.dp)
                        Text(
                            text = stringResource(R.string.sprint_ui_reset_link_sent_de078e),
                            style = SprintTheme.typography.componentTitle,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(spacing.space4))
                    Text(
                        text = successNotice,
                        style = SprintTheme.typography.body,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.space24))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it.trim() },
            label = { Text(stringResource(R.string.sprint_ui_email_address_c94d31)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_athlete_example_com_ec4402)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (isEmailValid && !isLoading) onRequestReset(email)
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.focus,
                unfocusedBorderColor = colors.controlBorder,
                cursorColor = colors.focus,
                focusedLabelColor = colors.focus,
                unfocusedLabelColor = colors.textSecondary
            )
        )

        Spacer(modifier = Modifier.height(spacing.space32))

        SprintPrimaryButton(
            label = stringResource(R.string.sprint_ui_send_reset_link_987be4),
            onClick = {
                focusManager.clearFocus()
                onRequestReset(email)
            },
            enabled = isEmailValid && !isLoading,
            loading = isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.space16))

        SprintSecondaryButton(
            label = stringResource(R.string.sprint_ui_back_to_sign_in_c65048),
            onClick = onBackToLogin,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.space32))
    }
}
