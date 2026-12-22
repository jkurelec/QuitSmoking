package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.goal.GoalState
import hr.senea.quitsmoking.data.goal.SavingsGoal
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.common.formatMoney
import hr.senea.quitsmoking.ui.theme.StatusGood
import hr.senea.quitsmoking.data.plan.parseAmount
import java.text.NumberFormat

class GoalActions(
    val onSet: (SavingsGoal) -> Unit,
    val onRemove: () -> Unit,
    val onComplete: () -> Unit
)

// Something to save up for with the money not spent on cigarettes: progress from the long-term
// savings (minus what earlier goals used), and "I got it" once it's reached.
@Composable
fun GoalSection(plan: QuitPlan, saved: Double, state: GoalState, actions: GoalActions) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val goal = state.goal
    if (goal == null) {
        TextButton(onClick = { editing = true }) {
            Icon(Icons.Outlined.Savings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(if (state.completed > 0) R.string.goal_set_next else R.string.goal_set))
        }
    } else {
        val available = state.available(saved)
        val progress = (available / goal.amount).toFloat().coerceIn(0f, 1f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.goal_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(text = goal.name, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = { editing = true }) {
                Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.goal_edit))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = if (progress >= 1f) StatusGood else MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(
                R.string.goal_progress,
                formatMoney(available.coerceAtMost(goal.amount), plan.currencyCode),
                formatMoney(goal.amount, plan.currencyCode)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (progress >= 1f) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = stringResource(R.string.goal_reached), style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = actions.onComplete, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.goal_complete))
            }
        }
    }

    if (editing) {
        GoalDialog(
            plan = plan,
            initial = goal,
            onSave = {
                editing = false
                actions.onSet(it)
            },
            onRemove = if (goal != null) {
                {
                    editing = false
                    actions.onRemove()
                }
            } else null,
            onDismiss = { editing = false }
        )
    }
}

@Composable
private fun GoalDialog(
    plan: QuitPlan,
    initial: SavingsGoal?,
    onSave: (SavingsGoal) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val format = NumberFormat.getNumberInstance()
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var amountText by rememberSaveable { mutableStateOf(initial?.amount?.let { format.format(it) }.orEmpty()) }
    val amount = parseAmount(amountText, format)
    val valid = name.isNotBlank() && amount != null && amount > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Savings, contentDescription = null) },
        title = { Text(stringResource(if (initial == null) R.string.goal_set else R.string.goal_edit)) },
        text = {
            Column {
                Text(stringResource(R.string.goal_explain), style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.goal_name)) },
                    placeholder = { Text(stringResource(R.string.goal_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(10) },
                    label = { Text(stringResource(R.string.goal_amount)) },
                    suffix = { plan.currencyCode?.let { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(SavingsGoal(name.trim(), amount!!)) }, enabled = valid) {
                Text(stringResource(R.string.goal_save))
            }
        },
        dismissButton = {
            Row {
                if (onRemove != null) TextButton(onClick = onRemove) { Text(stringResource(R.string.goal_remove)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    )
}
