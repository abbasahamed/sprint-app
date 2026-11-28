package com.sprint.health.feature.auth

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
fun RegisterScreen(
    onRegister: (String, String) -> Unit,
    onNavigateToLogin: () -> Unit,
    onBack: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = SprintTheme.colors
    val spacing = SprintTheme.spacing
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var confirmPasswordVisible by rememberSaveable { mutableStateOf(false) }

    val isEmailValid = email.isNotBlank() && email.contains("@") && email.contains(".") && !email.contains(" ")
    val isPasswordValid = password.length >= 8
    val doPasswordsMatch = password.isNotEmpty() && password == confirmPassword
    val canSubmit = isEmailValid && isPasswordValid && doPasswordsMatch && !isLoading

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

        // Top Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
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

        // Screen Heading
        Text(
            text = stringResource(R.string.sprint_ui_create_account_aaf374),
            style = SprintTheme.typography.accountTitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(spacing.space4))

        Text(
            text = stringResource(R.string.sprint_ui_create_your_account_make_progress_your_o_d96f46),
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

        // Email Field
        OutlinedTextField(
            value = email,
            onValueChange = { email = it.trim() },
            label = { Text(stringResource(R.string.sprint_ui_email_address_c94d31)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_athlete_example_com_ec4402)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            isError = email.isNotEmpty() && !isEmailValid,
            supportingText = {
                if (email.isNotEmpty() && !isEmailValid) {
                    Text(stringResource(R.string.sprint_ui_enter_a_valid_email_address_2e09ed), color = colors.statusError)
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

        // Password Field
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.sprint_ui_password_8be3c9)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_minimum_8_characters_77c666)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    SprintIcon(
                        icon = if (passwordVisible) R.drawable.sprint_eye_slash else R.drawable.sprint_eye,
                        contentDescription = stringResource(if (passwordVisible) R.string.sprint_hide_password else R.string.sprint_show_password),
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
            isError = password.isNotEmpty() && !isPasswordValid,
            supportingText = {
                if (password.isNotEmpty() && !isPasswordValid) {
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

        // Confirm Password Field
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text(stringResource(R.string.sprint_ui_confirm_password_4a7c56)) },
            placeholder = { Text(stringResource(R.string.sprint_ui_repeat_password_366c24)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                    SprintIcon(
                        icon = if (confirmPasswordVisible) R.drawable.sprint_eye_slash else R.drawable.sprint_eye,
                        contentDescription = stringResource(if (confirmPasswordVisible) R.string.sprint_hide_password else R.string.sprint_show_password),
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
                    if (canSubmit) onRegister(email, password)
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
            label = stringResource(R.string.sprint_ui_create_account_eff4fd),
            onClick = {
                focusManager.clearFocus()
                onRegister(email, password)
            },
            enabled = canSubmit,
            loading = isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(spacing.space24))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.sprint_ui_already_have_an_account_e41e4c),
                style = SprintTheme.typography.body,
                color = colors.textSecondary
            )
            SprintTextAction(label = stringResource(R.string.sprint_ui_sign_in_ada2e9), onClick = onNavigateToLogin)
        }

        Spacer(modifier = Modifier.height(spacing.space32))
    }
}
