package hr.senea.quitsmoking.ui.welcome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SmokeFree
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.ui.auth.AuthScreen
import hr.senea.quitsmoking.ui.auth.AuthViewModel
import hr.senea.quitsmoking.ui.common.CenteredForm
import hr.senea.quitsmoking.ui.common.GoogleSection
import hr.senea.quitsmoking.ui.common.PrimaryButton

// First entry: offer an account (to back progress up online) without requiring one. Signing in,
// registering, or skipping all end in onDone, which moves the app on to setup.
@Composable
fun WelcomeFlow(onDone: () -> Unit) {
    var showingAuth by rememberSaveable { mutableStateOf(false) }
    val authViewModel: AuthViewModel = hiltViewModel()

    AnimatedContent(
        targetState = showingAuth,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "welcomeAuth"
    ) { auth ->
        if (auth) {
            AuthScreen(
                onLoginSuccess = onDone,
                onBack = { showingAuth = false },
                viewModel = authViewModel
            )
        } else {
            WelcomeScreen(
                onCreateAccount = {
                    authViewModel.switchMode(register = true)
                    showingAuth = true
                },
                onSignIn = {
                    authViewModel.switchMode(register = false)
                    showingAuth = true
                },
                onSkip = onDone
            )
        }
    }
}

@Composable
private fun WelcomeScreen(
    onCreateAccount: () -> Unit,
    onSignIn: () -> Unit,
    onSkip: () -> Unit
) {
    CenteredForm {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(96.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
        ) {
            Icon(
                imageVector = Icons.Outlined.SmokeFree,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.welcome_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))

        PrimaryButton(text = stringResource(R.string.welcome_create_account), onClick = onCreateAccount)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.welcome_sign_in))
        }

        GoogleSection()

        Spacer(modifier = Modifier.height(16.dp))
        TextButton(onClick = onSkip) {
            Text(stringResource(R.string.welcome_skip))
        }
        Text(
            text = stringResource(R.string.welcome_account_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center
        )
    }
}
