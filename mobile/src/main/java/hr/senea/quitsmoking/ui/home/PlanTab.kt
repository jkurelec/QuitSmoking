package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.plan.Insights
import hr.senea.quitsmoking.data.plan.PaceSuggestion
import hr.senea.quitsmoking.data.plan.PlanCalendar
import hr.senea.quitsmoking.data.plan.Savings
import hr.senea.quitsmoking.data.plan.SmokeFree
import hr.senea.quitsmoking.data.plan.SmokeFreeStatus
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.TabPage
import hr.senea.quitsmoking.ui.common.WeeklySchedule
import hr.senea.quitsmoking.ui.common.formatMoney
import hr.senea.quitsmoking.ui.common.mediumDateFormatter
import hr.senea.quitsmoking.ui.common.rememberClockFormatter
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun PlanTab(
    plan: QuitPlan,
    nowMillis: Long,
    log: SmokeLog,
    prices: List<PricePoint>,
    paceSuggestionHiddenUntil: Long,
    onChangePace: (weeks: Int) -> Unit,
    onHidePaceSuggestion: () -> Unit,
    onChangePlan: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val today = PlanStats.activeDay(plan, nowMillis, zone)
    val cuttingDown = plan.method == QuitMethod.GRADUAL && today.isBefore(plan.smokeFreeDate)
    val status = SmokeFree.status(plan, nowMillis, log, zone)

    // Once smoke-free this is the journey so far rather than a plan to follow.
    TabPage(title = stringResource(if (status != null) R.string.nav_journey else R.string.nav_plan)) {
        if (cuttingDown && today.toEpochDay() >= paceSuggestionHiddenUntil) {
            Insights.paceSuggestion(plan, nowMillis, log.counts, zone)?.let { suggestion ->
                PaceSuggestionCard(suggestion, onChangePace, onHidePaceSuggestion)
            }
        }
        if (status != null) {
            SinceQuitCard(plan, status, PlanStats.savings(plan, nowMillis, log, prices, zone), Insights.resistedTotal(log), nowMillis)
        } else if (plan.method == QuitMethod.GRADUAL) {
            // Finished days only: today is still going and would skew the figures.
            ProgressCard(plan, nowMillis, log, zone)
            val savings = PlanStats.savings(plan, nowMillis, log, prices, zone, excludeToday = true)
            val week = PlanStats.weekSummary(plan, nowMillis, log, prices, zone).takeIf { !it.includesToday }
            PlanMoneyCard(plan, savings, weekMoney = week?.moneyUnderTarget, weekCigarettes = week?.underTarget)
        }
        CalendarCard(PlanCalendar.days(plan, nowMillis, log, zone)) { day -> PlanStats.timedCigarettes(plan, day, log, zone) }

        InfoCard {
            Text(
                text = stringResource(
                    when {
                        status != null && plan.method == QuitMethod.QUIT_NOW -> R.string.journey_details
                        plan.method == QuitMethod.QUIT_NOW -> R.string.setup_method_now_title
                        else -> R.string.setup_method_gradual_title
                    }
                ),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(12.dp))
            when (plan.method) {
                QuitMethod.QUIT_NOW -> DetailRow(
                    stringResource(R.string.plan_quit_day),
                    plan.smokeFreeDate.format(mediumDateFormatter)
                )
                QuitMethod.GRADUAL -> {
                    val weeks = PlanStats.paceWeeks(plan, zone)
                    DetailRow(stringResource(R.string.plan_started), plan.startDate(zone).format(mediumDateFormatter))
                    DetailRow(stringResource(R.string.plan_pace), pluralStringResource(R.plurals.setup_pace_weeks, weeks, weeks))
                    DetailRow(stringResource(R.string.plan_smoke_free_day), plan.smokeFreeDate.format(mediumDateFormatter))
                    val clock = rememberClockFormatter()
                    DetailRow(
                        stringResource(R.string.plan_awake),
                        stringResource(R.string.plan_awake_range, clock(plan.wakeMinutes), clock(plan.sleepMinutes))
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            DetailRow(stringResource(R.string.plan_used_to_smoke), pluralStringResource(R.plurals.plan_per_day, plan.cigarettesPerDay, plan.cigarettesPerDay))
            DetailRow(stringResource(R.string.plan_pack_size), plan.cigarettesPerPack.toString())
            plan.packPrice?.let { price ->
                DetailRow(stringResource(R.string.setup_label_pack_price), formatMoney(price, plan.currencyCode))
            }
        }

        if (cuttingDown) {
            WeeklySchedule(
                limits = plan.weekLimits(zone),
                smokeFreeDate = plan.smokeFreeDate,
                currentWeek = PlanStats.planWeek(plan, today, zone).takeIf { cuttingDown }
            )
        }

        if (cuttingDown) PaceCard(plan, today, onChangePace)

        OutlinedButton(onClick = onChangePlan, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_change_plan))
        }
    }
}

// Smoke-free: the journey since quitting. Slips are counted plainly next to the rest.
@Composable
private fun SinceQuitCard(plan: QuitPlan, status: SmokeFreeStatus, savings: Savings, resisted: Int, nowMillis: Long) {
    val days = ((nowMillis - status.quitMillis) / (24 * 60 * 60 * 1000L)).toInt()
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.journey_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.clean_since, status.quitDay.format(mediumDateFormatter)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        val number = NumberFormat.getIntegerInstance()
        Row {
            Figure(number.format(days), stringResource(R.string.journey_days), Modifier.weight(1f))
            Figure(number.format(savings.cigarettesNotSmoked), stringResource(R.string.journey_not_smoked), Modifier.weight(1f))
            Figure(number.format(resisted), stringResource(R.string.journey_resisted), Modifier.weight(1f))
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
        savings.moneyNotSpent?.let { DetailRow(stringResource(R.string.money_long_term), formatMoney(it, plan.currencyCode)) }
        DetailRow(
            stringResource(R.string.journey_slips),
            if (status.slips == 0) stringResource(R.string.journey_no_slips)
            else listOf(
                pluralStringResource(R.plurals.clean_slips, status.slips, status.slips),
                pluralStringResource(R.plurals.journey_slip_days, status.slipDays, status.slipDays)
            ).joinToString(" · ")
        )
    }
}

// Offered when the last week suggests a different pace: often over the limit (slower), or
// comfortably under it every day (faster). Changing it only affects days from today.
@Composable
private fun PaceSuggestionCard(suggestion: PaceSuggestion, onChangePace: (Int) -> Unit, onHide: () -> Unit) {
    InfoCard(containerColor = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        val (title, body, weeks, action) = when (suggestion) {
            is PaceSuggestion.SlowDown -> listOf(
                stringResource(R.string.pace_slow_title),
                pluralStringResource(R.plurals.pace_slow_body, suggestion.days, suggestion.overDays, suggestion.days),
                1,
                stringResource(R.string.pace_slow_action)
            )
            is PaceSuggestion.SpeedUp -> listOf(
                stringResource(R.string.pace_fast_title),
                stringResource(R.string.pace_fast_body),
                -1,
                stringResource(R.string.pace_fast_action)
            )
        }
        Text(text = title as String, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = body as String, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onChangePace(weeks as Int) }) { Text(action as String) }
            TextButton(onClick = onHide) { Text(stringResource(R.string.pace_not_now)) }
        }
    }
}

// Change the pace by hand: a week more or less to the smoke-free day, from today on.
@Composable
private fun PaceCard(plan: QuitPlan, today: LocalDate, onChangePace: (Int) -> Unit) {
    var confirm by rememberSaveable { mutableStateOf<Int?>(null) }
    val weeksLeft = ((plan.smokeFreeDate.toEpochDay() - today.toEpochDay()) / 7).toInt()
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.pace_card_title), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.pace_card_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { confirm = 1 }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.pace_add_week))
            }
            OutlinedButton(onClick = { confirm = -1 }, enabled = weeksLeft >= 2, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.pace_remove_week))
            }
        }
    }
    confirm?.let { weeks ->
        val newDate = plan.smokeFreeDate.plusWeeks(weeks.toLong())
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(if (weeks > 0) R.string.pace_add_week else R.string.pace_remove_week)) },
            text = {
                Text(
                    stringResource(
                        R.string.pace_confirm_body,
                        newDate.format(mediumDateFormatter),
                        plan.withPaceChange(today, weeks).dailyLimit(today.plusWeeks(1))
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    onChangePace(weeks)
                }) { Text(stringResource(R.string.pace_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

// Totals so far and the smoked-vs-limit chart.
@Composable
private fun ProgressCard(plan: QuitPlan, nowMillis: Long, log: SmokeLog, zone: ZoneId) {
    val totals = PlanStats.planTotals(plan, nowMillis, log.counts, zone)
    val average = if (totals.days == 0) "–" else NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        .format(totals.totalSmoked.toDouble() / totals.days)
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.plan_progress_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(if (totals.days == 0) R.string.plan_first_day else R.string.plan_until_yesterday),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row {
            Figure(totals.totalSmoked.toString(), stringResource(R.string.plan_total_smoked), Modifier.weight(1f))
            Figure(average, stringResource(R.string.plan_average), Modifier.weight(1f))
            Figure(
                stringResource(R.string.plan_days_within_value, totals.daysWithinLimit, totals.recordedDays),
                stringResource(R.string.plan_days_within),
                Modifier.weight(1f)
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        PlanChart(PlanStats.planDays(plan, nowMillis, log.counts, zone = zone))
    }
}

@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(end = 8.dp)) {
        Text(text = value, style = MaterialTheme.typography.headlineSmall)
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}
