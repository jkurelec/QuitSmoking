package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.SmokeLog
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
import java.time.ZoneId

@Composable
fun PlanTab(
    plan: QuitPlan,
    nowMillis: Long,
    log: SmokeLog,
    prices: List<PricePoint>,
    onChangePlan: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val today = PlanStats.activeDay(plan, nowMillis, zone)
    val cuttingDown = plan.method == QuitMethod.GRADUAL && today.isBefore(plan.smokeFreeDate)

    TabPage(title = stringResource(R.string.nav_plan)) {
        if (plan.method == QuitMethod.GRADUAL) {
            // Finished days only: today is still going and would skew the figures.
            ProgressCard(plan, nowMillis, log, zone)
            val savings = PlanStats.savings(plan, nowMillis, log, prices, zone, excludeToday = true)
            val week = PlanStats.weekSummary(plan, nowMillis, log, prices, zone).takeIf { !it.includesToday }
            PlanMoneyCard(plan, savings, weekMoney = week?.moneyUnderTarget, weekCigarettes = week?.underTarget)
        }

        InfoCard {
            Text(
                text = stringResource(
                    when (plan.method) {
                        QuitMethod.QUIT_NOW -> R.string.setup_method_now_title
                        QuitMethod.GRADUAL -> R.string.setup_method_gradual_title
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

        if (plan.method == QuitMethod.GRADUAL) {
            val weeks = PlanStats.paceWeeks(plan, zone)
            WeeklySchedule(
                limits = QuitPlan.weeklyLimits(plan.cigarettesPerDay, weeks),
                smokeFreeDate = plan.smokeFreeDate,
                currentWeek = PlanStats.planWeek(plan, today, zone).takeIf { cuttingDown }
            )
        }

        OutlinedButton(onClick = onChangePlan, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_change_plan))
        }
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
    Column(modifier = modifier) {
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
