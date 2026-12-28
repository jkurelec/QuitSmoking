package hr.senea.quitsmoking.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.remember
import androidx.compose.ui.text.input.KeyboardType
import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.plan.CravingWait
import hr.senea.quitsmoking.data.plan.parseAmount
import java.text.NumberFormat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SmokingRooms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.common.rememberClockFormatter

// "Having one now?" — asked before a cigarette is recorded, from the app or the widget. The message
// says where the user stands (within the plan, ahead of the timer, or past today's limit), and the
// user can say what it's with.
@Composable
fun LogCigaretteDialog(
    plan: QuitPlan,
    nowMillis: Long,
    counts: Map<Long, Int>,
    triggers: List<Trigger>,
    onConfirm: (Trigger?) -> Unit,
    onDismiss: () -> Unit
) {
    val clock = rememberClockFormatter()
    val day = PlanStats.activeDay(plan, nowMillis)
    val limit = PlanStats.limitFor(plan, day, counts)
    val smokedToday = counts[day.toEpochDay()] ?: 0
    val message = when (val pace = PlanStats.pace(plan, nowMillis, counts)) {
        Pace.Allowed -> stringResource(R.string.log_confirm_allowed, smokedToday + 1, limit)
        is Pace.NextAt -> stringResource(R.string.log_confirm_early, clock.ofMillis(pace.millis))
        Pace.LimitReached -> pluralStringResource(R.plurals.log_confirm_over_limit, limit, limit)
    }
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SmokingRooms, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
        title = { Text(stringResource(R.string.log_confirm_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(message)
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.trigger_question_smoke), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TriggerChips(triggers, selected = trigger, onSelect = { trigger = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(trigger) }) { Text(stringResource(R.string.log_confirm_yes)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// "I wanted one, but didn't": a resisted craving, with what set it off if the user wants to say.
// With onWait, it also offers to wait the craving out for 10 minutes first.
@Composable
fun CravingDialog(triggers: List<Trigger>, onConfirm: (Trigger?) -> Unit, onDismiss: () -> Unit, onWait: ((Trigger?) -> Unit)? = null) {
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SelfImprovement, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.craving_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.craving_body))
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.trigger_question_craving), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TriggerChips(triggers, selected = trigger, onSelect = { trigger = it })
                if (onWait != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(pluralStringResource(R.plurals.wait_offer, CravingWait.MINUTES, CravingWait.MINUTES), style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { onWait(trigger) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.HourglassTop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(pluralStringResource(R.plurals.wait_action, CravingWait.MINUTES, CravingWait.MINUTES))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(trigger) }) { Text(stringResource(R.string.craving_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// "I had one", after quitting: recorded honestly as a slip, without wiping out the time smoke-free.
@Composable
fun SlipDialog(triggers: List<Trigger>, onConfirm: (Trigger?) -> Unit, onDismiss: () -> Unit) {
    var trigger by rememberSaveable { mutableStateOf<Trigger?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SmokingRooms, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
        title = { Text(stringResource(R.string.slip_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.slip_body))
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.trigger_question_smoke), style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                TriggerChips(triggers, selected = trigger, onSelect = { trigger = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(trigger) }) { Text(stringResource(R.string.log_confirm_yes)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

// Nicotine replacement just used: which kind.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NrtDialog(onConfirm: (NrtType) -> Unit, onDismiss: () -> Unit) {
    var type by rememberSaveable { mutableStateOf<NrtType?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Medication, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.nrt_dialog_title)) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NrtType.entries.forEach { entry ->
                    FilterChip(
                        selected = type == entry,
                        onClick = { type = entry },
                        label = { Text(stringResource(entry.label)) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { type?.let(onConfirm) }, enabled = type != null) { Text(stringResource(R.string.nrt_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

val NrtType.label: Int
    get() = when (this) {
        NrtType.PATCH -> R.string.nrt_patch
        NrtType.GUM -> R.string.nrt_gum
        NrtType.LOZENGE -> R.string.nrt_lozenge
        NrtType.INHALER -> R.string.nrt_inhaler
        NrtType.SPRAY -> R.string.nrt_spray
    }

// A new pack price, from today on; earlier cigarettes keep the cost they were recorded with.
@Composable
fun PriceDialog(current: Double, currencyCode: String?, onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    val format = remember { NumberFormat.getNumberInstance().apply { minimumFractionDigits = 2; maximumFractionDigits = 2 } }
    var text by rememberSaveable { mutableStateOf(format.format(current)) }
    val amount = parseAmount(text, format)?.takeIf { it > 0 && it <= MAX_PACK_PRICE }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.price_dialog_title)) },
        text = {
            Column {
                Text(stringResource(R.string.price_dialog_body))
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.setup_label_pack_price)) },
                    suffix = currencyCode?.let { code -> { Text(code) } },
                    isError = text.isNotBlank() && amount == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { amount?.let(onSave) }, enabled = amount != null) { Text(stringResource(R.string.price_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

private const val MAX_PACK_PRICE = 1000.0
