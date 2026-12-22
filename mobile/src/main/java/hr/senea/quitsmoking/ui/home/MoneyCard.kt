package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingFlat
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import hr.senea.quitsmoking.ui.log.PriceDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.goal.GoalState
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.Savings
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.formatMoney
import hr.senea.quitsmoking.ui.theme.StatusCritical
import hr.senea.quitsmoking.ui.theme.StatusGood
import hr.senea.quitsmoking.ui.theme.StatusWarning
import kotlin.math.abs
import kotlin.math.roundToInt

// Today's money card: the long-term figure (not spent compared with the old habit) and what was
// actually spent recently, from the cost recorded with each cigarette. Without a pack price the
// long-term figure is shown in cigarettes.
@Composable
fun MoneyCard(
    plan: QuitPlan,
    savings: Savings,
    goal: GoalState,
    goalActions: GoalActions,
    // Recent spending is shown while cutting down; once smoke-free it's about what's not spent.
    showSpent: Boolean = true,
    onChangePrice: ((Double) -> Unit)? = null
) {
    var changingPrice by rememberSaveable { mutableStateOf(false) }
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.money_title), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(12.dp))

        Label(stringResource(R.string.money_long_term))
        Text(
            text = savings.moneyNotSpent?.let { signedMoney(it, plan, plusSign = false) }
                ?: pluralStringResource(R.plurals.money_not_smoked, savings.cigarettesNotSmoked, savings.cigarettesNotSmoked),
            style = MaterialTheme.typography.headlineMedium
        )
        Caption(
            buildList {
                add(pluralStringResource(R.plurals.money_baseline, plan.cigarettesPerDay, plan.cigarettesPerDay))
                if (savings.moneyNotSpent != null) {
                    add(pluralStringResource(R.plurals.money_not_smoked, savings.cigarettesNotSmoked, savings.cigarettesNotSmoked))
                }
            }.joinToString(" · ")
        )

        if (showSpent && savings.planCigarettes != null && savings.spentToday != null && savings.spentLast7Days != null) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            AmountRow(stringResource(R.string.money_spent_today), formatMoney(savings.spentToday, plan.currencyCode))
            Spacer(modifier = Modifier.height(4.dp))
            AmountRow(stringResource(R.string.money_spent_week), formatMoney(savings.spentLast7Days, plan.currencyCode))
        }

        // Saving up for something (needs a pack price).
        savings.moneyNotSpent?.let { saved ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            GoalSection(plan = plan, saved = saved, state = goal, actions = goalActions)
        }

        // A new pack price applies from today; past cigarettes keep the cost they had.
        if (onChangePrice != null && plan.packPrice != null) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = { changingPrice = true }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.price_action, formatMoney(plan.packPrice, plan.currencyCode)))
            }
        }
    }
    if (changingPrice && plan.packPrice != null && onChangePrice != null) {
        PriceDialog(
            current = plan.packPrice,
            currencyCode = plan.currencyCode,
            onSave = { price ->
                changingPrice = false
                onChangePrice(price)
            },
            onDismiss = { changingPrice = false }
        )
    }
}

// Plan tab: money saved by staying under the daily limits, or lost by going over them. Having a
// cigarette earlier than the timer suggests costs nothing here; only the daily total counts.
@Composable
fun PlanMoneyCard(plan: QuitPlan, savings: Savings, weekMoney: Double?, weekCigarettes: Int?) {
    val cigarettes = savings.planCigarettes ?: return
    val money = savings.planMoney
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.money_plan), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(12.dp))
        // Compare in cents (or cigarettes), so a rounding crumb doesn't read as "over".
        val sign = if (money != null) (money * 100).roundToInt().coerceIn(-1, 1) else cigarettes.coerceIn(-1, 1)
        val (icon, tint, caption) = when (sign) {
            1 -> Triple(Icons.AutoMirrored.Outlined.TrendingDown, StatusGood, R.string.money_plan_under)
            -1 -> Triple(Icons.AutoMirrored.Outlined.TrendingUp, StatusCritical, R.string.money_plan_over)
            else -> Triple(Icons.AutoMirrored.Outlined.TrendingFlat, StatusWarning, R.string.money_plan_even)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = money?.let { signedMoney(it, plan, plusSign = true) }
                    ?: pluralStringResource(R.plurals.money_plan_cigarettes, abs(cigarettes), signed(cigarettes)),
                style = MaterialTheme.typography.headlineMedium
            )
        }
        Caption(
            listOfNotNull(
                stringResource(caption),
                if (money != null && cigarettes != 0) {
                    pluralStringResource(R.plurals.money_plan_cigarettes, abs(cigarettes), signed(cigarettes))
                } else null
            ).joinToString(" · ")
        )
        if (weekCigarettes != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.money_plan_this_week,
                    weekMoney?.let { signedMoney(it, plan, plusSign = true) }
                        ?: pluralStringResource(R.plurals.money_plan_cigarettes, abs(weekCigarettes), signed(weekCigarettes))
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Since the start, against carrying on with the old habit: what was spent, and what
        // smoking the old amount would have cost on top of that.
        val spent = savings.spent
        val saved = savings.moneyNotSpent
        if (spent != null && saved != null) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            Label(stringResource(R.string.money_total_title))
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = formatMoney(spent, plan.currencyCode), style = MaterialTheme.typography.headlineSmall)
                    Caption(stringResource(R.string.money_total_spent))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = signedMoney(saved, plan, plusSign = false),
                        style = MaterialTheme.typography.headlineSmall,
                        color = if ((saved * 100).roundToInt() < 0) StatusCritical else MaterialTheme.colorScheme.onSurface
                    )
                    Caption(stringResource(R.string.money_total_saved))
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Caption(pluralStringResource(R.plurals.money_total_caption, plan.cigarettesPerDay, plan.cigarettesPerDay))
        }
    }
}

@Composable
private fun AmountRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, style = MaterialTheme.typography.titleMedium)
    }
}

private fun signed(value: Int): String = when {
    value > 0 -> "+$value"
    value < 0 -> "−${-value}"
    else -> "0"
}

private fun signedMoney(amount: Double, plan: QuitPlan, plusSign: Boolean): String {
    val text = formatMoney(abs(amount), plan.currencyCode)
    return when {
        (amount * 100).roundToInt() < 0 -> "−$text"
        plusSign && (amount * 100).roundToInt() > 0 -> "+$text"
        else -> text
    }
}

@Composable
private fun Label(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Caption(text: String) {
    Spacer(modifier = Modifier.height(2.dp))
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
