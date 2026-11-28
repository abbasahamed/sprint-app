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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sprint.health.R
import com.sprint.health.ui.components.SprintIcon
import com.sprint.health.ui.components.SprintPanel
import com.sprint.health.ui.components.SprintPrimaryButton
import com.sprint.health.ui.components.SprintTextAction
import com.sprint.health.ui.theme.SprintTheme

@Composable
fun ResetPasswordScreen(
    onResetPassword: (String) -> Unit,
    onCancel: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmVisible by rememberSaveable { mutableStateOf(false) }

    val isPasswordValid = newPassword.length >= 8
    val doPasswordsMatch = newPassword.isNotEmpty() && newPassword == confirmPassword
    val canSubmit = isPasswordValid && doPasswordsMatch && !isLoading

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
                onClick = onCancel,
                modifier = Modifier.size(spacing.minimumTouchTarget)
            ) {
                SprintIcon(
                    icon = R.drawable.sprint_close,
                    tint = colors.textPrimary,
                    size = 24.dp
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(spacing.space16))

        Text(
            text = stringResource(R.string.sprint_ui_new_password_d850ee),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space4))

        Text(
            text = stringResource(R.string.sprint_ui_create_a_secure_new_password_for_your_sp_a46603),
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

        Spacer(modifier = Modifier.height(spacing.space24))

        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it },
            label = { Text(stringResource(R.string.sprint_ui_new_password_d850ee)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_minimum_8_characters_77c666)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    SprintIcon(
                        icon = if (passwordVisible) R.drawable.sprint_eye_slash else R.drawable.sprint_eye,
                        tint = colors.textSecondary,
                        size = 20.dp
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            isError = newPassword.isNotEmpty() && !isPasswordValid,
            supportingText = {
                if (newPassword.isNotEmpty() && !isPasswordValid) {
                    Text(stringResource(R.string.sprint_ui_password_must_be_at_least_8_characters_17ca64), color = colors.statusError)
                }
            },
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

        Spacer(modifier = Modifier.height(spacing.space16))

        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text(stringResource(R.string.sprint_ui_confirm_new_password_f85039)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_repeat_new_password_6e6c4f)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { confirmVisible = !confirmVisible }) {
                    SprintIcon(
                        icon = if (confirmVisible) R.drawable.sprint_eye_slash else R.drawable.sprint_eye,
                        tint = colors.textSecondary,
                        size = 20.dp
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (canSubmit) onResetPassword(newPassword)
                }
            ),
            isError = confirmPassword.isNotEmpty() && !doPasswordsMatch,
            supportingText = {
                if (confirmPassword.isNotEmpty() && !doPasswordsMatch) {
                    Text(stringResource(R.string.sprint_ui_passwords_do_not_match_f7c3cd), color = colors.statusError)
                }
            },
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
            label = stringResource(R.string.sprint_ui_update_password_61dcf3),
            onClick = {
                focusManager.clearFocus()
                onResetPassword(newPassword)
            },
            enabled = canSubmit,
            loading = isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.space32))
    }
}
