package hr.senea.quitsmoking.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.ui.common.CenteredForm
import hr.senea.quitsmoking.ui.common.GoogleSection
import hr.senea.quitsmoking.ui.common.PrimaryButton
import hr.senea.quitsmoking.ui.common.ScreenTitle

// The three pages the auth screen can show. Registration is split in two (details, then
// password) so neither page is crammed.
private enum class AuthPage { LOGIN, REGISTER_DETAILS, REGISTER_PASSWORD }

@Composable
fun AuthScreen(
    onLoginSuccess: () -> Unit,
    // Where Back goes from the first page (login, or register details) — e.g. the welcome screen.
    // Null keeps the old behavior: register goes back to login, and login leaves.
    onBack: (() -> Unit)? = null,
    viewModel: AuthViewModel = hiltViewModel()
) {
    LaunchedEffect(viewModel.loginSuccess) {
        if (viewModel.loginSuccess) {
            onLoginSuccess()
        }
    }

    val page = when {
        !viewModel.isRegister -> AuthPage.LOGIN
        viewModel.registerStep == RegisterStep.DETAILS -> AuthPage.REGISTER_DETAILS
        else -> AuthPage.REGISTER_PASSWORD
    }

    // Back walks the register flow backwards (password -> details), then out to onBack.
    BackHandler(enabled = (page != AuthPage.LOGIN || onBack != null) && !viewModel.loading) {
        when {
            page == AuthPage.REGISTER_PASSWORD -> viewModel.backToDetails()
            onBack != null -> onBack()
            else -> viewModel.switchMode(false)
        }
    }

    CenteredForm {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                val stepChange = initialState != AuthPage.LOGIN && targetState != AuthPage.LOGIN
                if (stepChange) {
                    // Register details <-> password: slide like a pager.
                    (slideInHorizontally { w -> if (forward) w / 3 else -w / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { w -> if (forward) -w / 3 else w / 3 } + fadeOut())
                } else {
                    fadeIn() togetherWith fadeOut()
                }
            },
            label = "authPage"
        ) { target ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                when (target) {
                    AuthPage.LOGIN -> LoginPage(viewModel, onBack)
                    AuthPage.REGISTER_DETAILS -> RegisterDetailsPage(viewModel)
                    AuthPage.REGISTER_PASSWORD -> RegisterPasswordPage(viewModel)
                }
            }
        }
    }
}

@Composable
private fun LoginPage(viewModel: AuthViewModel, onBack: (() -> Unit)?) {
    val focusManager = LocalFocusManager.current
    var passwordVisible by remember { mutableStateOf(false) }

    ScreenTitle(stringResource(R.string.auth_title_login))

    OutlinedTextField(
        value = viewModel.loginIdentifier,
        onValueChange = viewModel::onLoginIdentifierChanged,
        label = { Text(stringResource(R.string.auth_label_username_or_email)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(16.dp))

    PasswordField(
        value = viewModel.password,
        onValueChange = viewModel::onPasswordChanged,
        label = stringResource(R.string.auth_label_password),
        visible = passwordVisible,
        onToggleVisible = { passwordVisible = !passwordVisible },
        imeAction = ImeAction.Done,
        onImeAction = {
            focusManager.clearFocus()
            viewModel.login()
        }
    )

    Spacer(modifier = Modifier.height(16.dp))

    ErrorMessage(viewModel.errorMessage)

    PrimaryButton(
        text = stringResource(R.string.auth_action_login),
        loading = viewModel.loading,
        onClick = {
            focusManager.clearFocus()
            viewModel.login()
        }
    )

    GoogleSection(enabled = !viewModel.loading)

    Spacer(modifier = Modifier.height(8.dp))

    TextButton(onClick = { viewModel.switchMode(true) }, enabled = !viewModel.loading) {
        Text(stringResource(R.string.auth_switch_to_register))
    }

    if (onBack != null) {
        TextButton(onClick = onBack, enabled = !viewModel.loading) {
            Text(stringResource(R.string.auth_action_back))
        }
    }
}

@Composable
private fun RegisterDetailsPage(viewModel: AuthViewModel) {
    val focusManager = LocalFocusManager.current

    ScreenTitle(
        title = stringResource(R.string.auth_title_register),
        subtitle = stringResource(R.string.auth_register_step_details)
    )

    OutlinedTextField(
        value = viewModel.username,
        onValueChange = viewModel::onUsernameChanged,
        label = { Text(stringResource(R.string.auth_label_username)) },
        isError = viewModel.usernameError,
        supportingText = fieldError(viewModel.usernameError, R.string.auth_error_username),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        value = viewModel.firstname,
        onValueChange = viewModel::onFirstnameChanged,
        label = { Text(stringResource(R.string.auth_label_first_name)) },
        isError = viewModel.firstnameError,
        supportingText = fieldError(viewModel.firstnameError, R.string.auth_error_firstname),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next
        ),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        value = viewModel.lastname,
        onValueChange = viewModel::onLastnameChanged,
        label = { Text(stringResource(R.string.auth_label_last_name)) },
        isError = viewModel.lastnameError,
        supportingText = fieldError(viewModel.lastnameError, R.string.auth_error_lastname),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next
        ),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        value = viewModel.email,
        onValueChange = viewModel::onEmailChanged,
        label = { Text(stringResource(R.string.auth_label_email)) },
        isError = viewModel.emailError,
        supportingText = fieldError(viewModel.emailError, R.string.auth_email_supporting_text),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next
        ),
        keyboardActions = KeyboardActions(onNext = { viewModel.continueToPassword() }),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(16.dp))

    ErrorMessage(viewModel.errorMessage)

    PrimaryButton(
        text = stringResource(R.string.auth_action_continue),
        loading = false,
        enabled = !viewModel.loading,
        onClick = { viewModel.continueToPassword() }
    )

    GoogleSection(enabled = !viewModel.loading)

    Spacer(modifier = Modifier.height(8.dp))

    TextButton(onClick = { viewModel.switchMode(false) }, enabled = !viewModel.loading) {
        Text(stringResource(R.string.auth_switch_to_login))
    }
}

@Composable
private fun RegisterPasswordPage(viewModel: AuthViewModel) {
    val focusManager = LocalFocusManager.current
    var passwordVisible by remember { mutableStateOf(false) }
    val passwordFocus = remember { FocusRequester() }

    // Landing on this page puts the cursor straight into the password field.
    LaunchedEffect(Unit) { passwordFocus.requestFocus() }

    ScreenTitle(
        title = stringResource(R.string.auth_title_register),
        subtitle = stringResource(R.string.auth_register_step_password)
    )

    PasswordField(
        value = viewModel.password,
        onValueChange = viewModel::onPasswordChanged,
        label = stringResource(R.string.auth_label_password),
        visible = passwordVisible,
        onToggleVisible = { passwordVisible = !passwordVisible },
        imeAction = ImeAction.Next,
        onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
        isError = viewModel.passwordError,
        errorText = R.string.auth_error_password,
        modifier = Modifier.focusRequester(passwordFocus)
    )

    Spacer(modifier = Modifier.height(8.dp))

    PasswordField(
        value = viewModel.confirmPassword,
        onValueChange = viewModel::onConfirmPasswordChanged,
        label = stringResource(R.string.auth_label_confirm_password),
        visible = passwordVisible,
        onToggleVisible = { passwordVisible = !passwordVisible },
        imeAction = ImeAction.Done,
        onImeAction = {
            focusManager.clearFocus()
            viewModel.register()
        },
        isError = viewModel.confirmPasswordError,
        errorText = R.string.passwords_do_not_match
    )

    Spacer(modifier = Modifier.height(16.dp))

    ErrorMessage(viewModel.errorMessage)

    PrimaryButton(
        text = stringResource(R.string.auth_action_register),
        loading = viewModel.loading,
        onClick = {
            focusManager.clearFocus()
            viewModel.register()
        }
    )

    Spacer(modifier = Modifier.height(8.dp))

    TextButton(onClick = { viewModel.backToDetails() }, enabled = !viewModel.loading) {
        Text(stringResource(R.string.auth_action_back))
    }
}

@Composable
private fun ErrorMessage(message: String?) {
    message?.let {
        Text(text = it, color = MaterialTheme.colorScheme.error)
        Spacer(modifier = Modifier.height(8.dp))
    }
}

// Only shown under a field once it actually has an error, so valid fields stay compact.
private fun fieldError(show: Boolean, textRes: Int): (@Composable () -> Unit)? {
    if (!show) return null
    return { Text(stringResource(textRes)) }
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    errorText: Int? = null
) {
    // The secure field keeps its own text state; changes are passed up to the view model.
    val state = rememberTextFieldState(value)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { if (it != value) onValueChange(it) }
    }
    // And the other way: when the view model clears it, so does the field.
    LaunchedEffect(value) {
        if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value)
    }
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        isError = isError,
        supportingText = errorText?.let { fieldError(isError, it) },
        modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        onKeyboardAction = { onImeAction() },
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = null
                )
            }
        }
    )
}

