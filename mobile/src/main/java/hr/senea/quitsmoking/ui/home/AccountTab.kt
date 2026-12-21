package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.ui.common.GoogleSection
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.PrimaryButton
import hr.senea.quitsmoking.ui.common.TabPage

// Optional account: the app works fully without one; signing in is for keeping data online.
@Composable
fun AccountTab(
    accountName: String?,
    onCreateAccount: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    TabPage(title = stringResource(R.string.nav_account)) {
        InfoCard {
            if (accountName != null) {
                Text(
                    text = if (accountName.isNotBlank()) stringResource(R.string.account_signed_in_as, accountName)
                    else stringResource(R.string.account_signed_in),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.account_sync_coming),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.account_sign_out))
                }
            } else {
                Text(
                    text = stringResource(R.string.account_no_account_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.welcome_account_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                PrimaryButton(text = stringResource(R.string.welcome_create_account), onClick = onCreateAccount)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.welcome_sign_in))
                }
                GoogleSection(enabled = true)
            }
        }
    }
}
