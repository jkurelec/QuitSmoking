package hr.senea.quitsmoking.ui.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.settings.Settings as AppSettings
import hr.senea.quitsmoking.notify.Notifications
import kotlinx.coroutines.delay
import java.time.LocalDate
import hr.senea.quitsmoking.ui.common.GoogleSection
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.PrimaryButton
import hr.senea.quitsmoking.ui.common.TabPage

// More: the optional account (the app works fully without one; signing in is for keeping data
// online later), notifications, the backup file, and the app's language.
@Composable
fun MoreTab(
    accountName: String?,
    onCreateAccount: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    settings: AppSettings,
    onMilestoneNotifications: (Boolean) -> Unit,
    onRecapNotifications: (Boolean) -> Unit,
    onNrt: (Boolean) -> Unit,
    onExport: (Uri) -> Unit,
    onImport: (Uri) -> Unit,
    backupMessage: Int?,
    onBackupMessageShown: () -> Unit
) {
    TabPage(title = stringResource(R.string.nav_more)) {
        InfoCard {
            Text(text = stringResource(R.string.nav_account), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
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
        NotificationsCard(settings, onMilestoneNotifications, onRecapNotifications)
        TrackingCard(settings, onNrt)
        BackupCard(onExport, onImport, backupMessage, onBackupMessageShown)
        LanguageCard()
    }
}

// What else to keep track of: nicotine replacement (patches, gum, ...).
@Composable
private fun TrackingCard(settings: AppSettings, onNrt: (Boolean) -> Unit) {
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.more_tracking), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        SwitchRow(
            title = stringResource(R.string.more_nrt),
            body = stringResource(R.string.more_nrt_body),
            checked = settings.nrtEnabled,
            onChange = onNrt
        )
    }
}

@Composable
private fun NotificationsCard(settings: AppSettings, onMilestones: (Boolean) -> Unit, onRecap: (Boolean) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Notifications.canPost(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.more_notifications), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        SwitchRow(
            title = stringResource(R.string.more_notify_milestones),
            body = stringResource(R.string.more_notify_milestones_body),
            checked = settings.milestoneNotifications,
            onChange = onMilestones
        )
        SwitchRow(
            title = stringResource(R.string.more_notify_recap),
            body = stringResource(R.string.more_notify_recap_body),
            checked = settings.recapNotifications,
            onChange = onRecap
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.more_notify_never),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!allowed && Build.VERSION.SDK_INT >= 33) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.more_notify_allow)) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// Save everything to a file the user keeps (e.g. in Drive), and read it back on a new phone.
@Composable
private fun BackupCard(onExport: (Uri) -> Unit, onImport: (Uri) -> Unit, message: Int?, onMessageShown: () -> Unit) {
    var confirmImport by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onExport)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImport)
    }
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.backup_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.backup_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { export.launch("quitsmoking-${LocalDate.now()}.json") },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.backup_export))
            }
            OutlinedButton(onClick = { confirmImport = true }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.backup_import))
            }
        }
        if (message != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = stringResource(message), style = MaterialTheme.typography.bodyMedium)
            LaunchedEffect(message) {
                delay(6_000)
                onMessageShown()
            }
        }
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text(stringResource(R.string.backup_import_title)) },
            text = { Text(stringResource(R.string.backup_import_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    import.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }) { Text(stringResource(R.string.backup_import_choose)) }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

// The app follows the phone's language; Android 13+ can set it for this app alone.
@Composable
private fun LanguageCard() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.more_language), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.more_language_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Outlined.Language, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.more_language_action))
        }
    }
}
