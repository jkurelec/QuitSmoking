package hr.senea.quitsmoking.ui.log

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SmokingRooms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.common.rememberClockFormatter

// "Smoking one now?" — asked before a cigarette is logged, from the app or the widget. The message
// says where the user stands: within the plan, ahead of the timer, or past today's limit.
@Composable
fun LogCigaretteDialog(
    plan: QuitPlan,
    nowMillis: Long,
    counts: Map<Long, Int>,
    onConfirm: () -> Unit,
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
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SmokingRooms, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
        title = { Text(stringResource(R.string.log_confirm_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.log_confirm_yes)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
