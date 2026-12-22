package hr.senea.quitsmoking.presentation

import android.content.Context
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.PhoneLink
import hr.senea.quitsmoking.data.WatchState
import hr.senea.quitsmoking.data.WatchStateCache
import hr.senea.quitsmoking.data.WearContract
import hr.senea.quitsmoking.presentation.theme.QuitSmokingTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { PhoneLink.refresh(applicationContext) }
        setContent {
            QuitSmokingTheme {
                AppScaffold {
                    TodayScreen()
                }
            }
        }
    }
}

// Today on the watch: the count against the limit (or time smoke-free), when the next one is
// allowed, the cigarette button (with a confirmation) and the craving button. Everything is
// recorded on the phone.
@Composable
private fun TodayScreen() {
    val context = LocalContext.current
    val state by remember { WatchStateCache.flow(context) }.collectAsState(initial = WatchStateCache.load(context))
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    var confirming by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(4_000)
            feedback = null
        }
    }

    fun send(path: String, done: Int) {
        scope.launch {
            feedback = if (PhoneLink.send(context, path)) done else R.string.watch_phone_unreachable
        }
    }

    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { padding ->
        TransformingLazyColumn(contentPadding = padding, state = listState) {
            val current = state
            if (current == null || !current.hasPlan) {
                item {
                    ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                        Text(stringResource(R.string.app_name))
                    }
                }
                item {
                    Text(
                        text = stringResource(if (current == null) R.string.watch_no_data else R.string.watch_no_plan),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                return@TransformingLazyColumn
            }

            item {
                ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(if (current.smokeFree) R.string.watch_smoke_free else R.string.watch_today))
                }
            }
            item {
                Text(
                    text = if (current.smokeFree) smokeFreeText(context, now - current.smokeFreeSince)
                    else stringResource(R.string.watch_count, current.smoked, current.limit),
                    style = if (current.smokeFree) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displayMedium,
                    color = if (current.effectiveStatus(now) == WearContract.STATUS_OVER) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!current.smokeFree) {
                item {
                    Text(
                        text = statusText(context, current, now),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Button(
                        onClick = { confirming = true },
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                            iconColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        icon = { Icon(painterResource(R.drawable.ic_smoking), contentDescription = null) },
                        label = { Text(stringResource(R.string.watch_smoke)) }
                    )
                }
            }
            item {
                Button(
                    onClick = { send(WearContract.PATH_CRAVING, R.string.watch_craving_done) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    icon = { Icon(painterResource(R.drawable.ic_craving), contentDescription = null) },
                    label = { Text(stringResource(R.string.watch_craving)) },
                    secondaryLabel = if (current.resisted > 0) {
                        { Text(pluralStringResource(R.plurals.watch_resisted_today, current.resisted, current.resisted)) }
                    } else null
                )
            }
            feedback?.let { message ->
                item {
                    Text(
                        text = stringResource(message),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    val current = state
    AlertDialog(
        visible = confirming && current != null,
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.watch_confirm_title)) },
        text = { current?.let { Text(confirmText(context, it, now), textAlign = TextAlign.Center) } },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onClick = {
                confirming = false
                send(WearContract.PATH_SMOKE, R.string.watch_smoke_done)
            })
        },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = { confirming = false }) }
    )
}

private fun time(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

private fun statusText(context: Context, state: WatchState, now: Long): String = when (state.effectiveStatus(now)) {
    WearContract.STATUS_ALLOWED -> context.getString(R.string.watch_allowed)
    WearContract.STATUS_NEXT -> context.getString(R.string.watch_next_at, time(context, state.nextAt))
    WearContract.STATUS_OVER -> context.getString(R.string.watch_over)
    else -> context.getString(R.string.watch_done)
}

private fun confirmText(context: Context, state: WatchState, now: Long): String = when (state.effectiveStatus(now)) {
    WearContract.STATUS_ALLOWED -> context.getString(R.string.watch_confirm_allowed, state.smoked + 1, state.limit)
    WearContract.STATUS_NEXT -> context.getString(R.string.watch_confirm_early, time(context, state.nextAt))
    else -> context.resources.getQuantityString(R.plurals.watch_confirm_over, state.limit, state.limit)
}

private fun smokeFreeText(context: Context, millis: Long): String {
    val days = (millis / 86_400_000L).toInt()
    val hours = (millis / 3_600_000L % 24).toInt()
    return if (days > 0) context.resources.getQuantityString(R.plurals.watch_days, days, days)
    else context.resources.getQuantityString(R.plurals.watch_hours, hours, hours)
}
