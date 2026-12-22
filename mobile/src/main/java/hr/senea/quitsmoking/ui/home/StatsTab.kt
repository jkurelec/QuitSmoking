package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.automirrored.outlined.TrendingFlat
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.plan.ChainSmoking
import hr.senea.quitsmoking.data.plan.ChainStats
import hr.senea.quitsmoking.data.plan.Insights
import hr.senea.quitsmoking.data.plan.MonthTotal
import hr.senea.quitsmoking.data.plan.NrtStats
import hr.senea.quitsmoking.data.plan.NrtWeek
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.Streaks
import hr.senea.quitsmoking.data.plan.TriggerSummary
import hr.senea.quitsmoking.data.plan.WeekRecap
import hr.senea.quitsmoking.data.plan.YearRecap
import hr.senea.quitsmoking.data.plan.YearRecaps
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.TabPage
import hr.senea.quitsmoking.ui.common.currentLocale
import hr.senea.quitsmoking.ui.common.formatDuration
import hr.senea.quitsmoking.ui.common.formatMoney
import hr.senea.quitsmoking.ui.common.rememberClockFormatter
import hr.senea.quitsmoking.ui.log.icon
import hr.senea.quitsmoking.ui.log.label
import hr.senea.quitsmoking.ui.theme.StatusCritical
import hr.senea.quitsmoking.ui.theme.StatusGood
import hr.senea.quitsmoking.ui.theme.StatusWarning
import java.text.NumberFormat
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TRIGGER_DAYS = 30L

// Stats: last week's recap, streaks, this week's pattern (cutting down), and triggers.
@Composable
fun StatsTab(plan: QuitPlan, nowMillis: Long, log: SmokeLog, prices: List<PricePoint>, nrtEnabled: Boolean = false) {
    val zone = ZoneId.systemDefault()
    val today = PlanStats.activeDay(plan, nowMillis, zone)
    val cuttingDown = plan.method == QuitMethod.GRADUAL && PlanStats.smokeFreeSinceMillis(plan, nowMillis, zone) == null

    TabPage(title = stringResource(R.string.nav_stats)) {
        RecapCard(plan, Insights.lastWeekRecap(plan, nowMillis, log, prices, zone))
        YearCard(plan, nowMillis, log, prices, zone)
        StreaksCard(Insights.streaks(plan, nowMillis, log, zone))
        if (cuttingDown) WeekCard(week = PlanStats.weekSummary(plan, nowMillis, log, prices, zone))
        TriggersCard(Insights.triggers(log, today.minusDays(TRIGGER_DAYS - 1), today, zone))
        ChainCard(ChainSmoking.stats(log, today.minusDays(TRIGGER_DAYS - 1), today, zone))
        val nrtWeeks = NrtStats.weeks(log, today)
        if (nrtEnabled || nrtWeeks.any { it.total > 0 }) NrtStatsCard(nrtWeeks)
    }
}

// Nicotine replacement per week, for the last 4 weeks: a small table, each cell shaded by how
// much (one hue, darker = more), with the count in it. Tapering off shows as cells fading.
@Composable
private fun NrtStatsCard(weeks: List<NrtWeek>) {
    val colors = MaterialTheme.colorScheme
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.nrt_title), style = MaterialTheme.typography.titleMedium)
        Caption(pluralStringResource(R.plurals.nrt_stats_caption, weeks.size, weeks.size))
        Spacer(modifier = Modifier.height(12.dp))
        val types = NrtStats.typesUsed(weeks)
        if (types.isEmpty()) {
            Caption(stringResource(R.string.nrt_stats_empty))
            return@InfoCard
        }
        val dateFormat = DateTimeFormatter.ofPattern("d MMM", currentLocale())
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.weight(1.4f))
            weeks.forEach { week ->
                Text(
                    text = week.weekStart.format(dateFormat),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        val max = weeks.maxOf { week -> types.maxOf { week.counts[it] ?: 0 } }.coerceAtLeast(1)
        types.forEach { type ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(stringResource(type.label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.4f))
                weeks.forEach { week ->
                    val count = week.counts[type] ?: 0
                    val share = count.toFloat() / max
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (count == 0) colors.surfaceVariant.copy(alpha = 0.4f) else colors.primary.copy(alpha = 0.25f + 0.75f * share))
                    ) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (share > 0.5f) colors.onPrimary else colors.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapCard(plan: QuitPlan, recap: WeekRecap?) {
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.recap_title), style = MaterialTheme.typography.titleMedium)
        if (recap == null) {
            Spacer(modifier = Modifier.height(4.dp))
            Caption(stringResource(R.string.recap_none))
            return@InfoCard
        }
        val range = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        Caption(stringResource(R.string.recap_range, recap.weekStart.format(range), recap.weekStart.plusDays(6).format(range)))
        Spacer(modifier = Modifier.height(12.dp))

        val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        val smokeFreeWeek = recap.limitTotal == null && recap.smokeFreeDays != null
        if (smokeFreeWeek) Row {
            // A week after quitting: smoke-free days, cravings resisted, slips.
            Figure(
                value = stringResource(R.string.plan_days_within_value, recap.smokeFreeDays, recap.days),
                label = stringResource(R.string.recap_smoke_free_days),
                modifier = Modifier.weight(1f)
            )
            Figure(recap.resisted.toString(), stringResource(R.string.recap_resisted), Modifier.weight(1f))
            Figure((recap.slips ?: 0).toString(), stringResource(R.string.recap_slips), Modifier.weight(1f))
        } else Row {
            Figure(
                value = number.format(recap.averagePerDay),
                label = stringResource(R.string.recap_average),
                modifier = Modifier.weight(1f),
                trend = recap.previousAverage?.let { previous -> recap.averagePerDay - previous }
            )
            if (recap.daysWithinLimit != null && recap.limitTotal != null) {
                Figure(
                    value = stringResource(R.string.plan_days_within_value, recap.daysWithinLimit, recap.days),
                    label = stringResource(R.string.plan_days_within),
                    modifier = Modifier.weight(1f)
                )
            }
            Figure(recap.resisted.toString(), stringResource(R.string.recap_resisted), Modifier.weight(1f))
        }

        val lines = buildList {
            recap.notSpent?.let { add(stringResource(R.string.recap_not_spent) to formatMoney(it, plan.currencyCode)) }
            recap.planMoney?.let { add(stringResource(R.string.recap_plan_money) to signedAmount(it, plan)) }
            recap.spent?.takeIf { !smokeFreeWeek || it > 0.005 }?.let { add(stringResource(R.string.recap_spent) to formatMoney(it, plan.currencyCode)) }
            if (!smokeFreeWeek && recap.smokeFreeDays != null) {
                add(stringResource(R.string.recap_smoke_free_days) to stringResource(R.string.plan_days_within_value, recap.smokeFreeDays, recap.days))
            }
            if (recap.bestDay != null && recap.bestDaySmoked != null) {
                add(
                    stringResource(R.string.recap_best_day) to pluralStringResource(
                        R.plurals.recap_best_day_value,
                        recap.bestDaySmoked,
                        recap.bestDay.dayOfWeek.getDisplayName(TextStyle.FULL, currentLocale()),
                        recap.bestDaySmoked
                    )
                )
            }
            recap.topTrigger?.let { add(stringResource(R.string.recap_top_trigger) to stringResource(it.label)) }
            if (smokeFreeWeek) {
                recap.topCravingTrigger?.let { add(stringResource(R.string.recap_top_craving) to stringResource(it.label)) }
            }
        }
        if (lines.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            lines.forEach { (label, value) -> ValueRow(label, value) }
        }
    }
}

@Composable
private fun StreaksCard(streaks: Streaks) {
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.streaks_title), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Row {
            Figure(
                value = pluralStringResource(R.plurals.streak_days, streaks.current, streaks.current),
                label = stringResource(if (streaks.smokeFree) R.string.streak_current_smoke_free else R.string.streak_current),
                modifier = Modifier.weight(1f)
            )
            Figure(
                value = pluralStringResource(R.plurals.streak_days, streaks.best, streaks.best),
                label = stringResource(R.string.streak_best),
                modifier = Modifier.weight(1f)
            )
        }
        // Once smoke-free, the best streak already is the longest time without one.
        if (!streaks.smokeFree) {
            Spacer(modifier = Modifier.height(8.dp))
            ValueRow(stringResource(R.string.streak_longest_gap), formatDuration(streaks.longestGapMillis))
            Spacer(modifier = Modifier.height(8.dp))
            Caption(stringResource(R.string.streak_explain))
        }
    }
}

// Triggers over the last 30 days: what went with the cigarettes smoked and the cravings resisted.
// Two series (smoked, resisted) in one bar per trigger, with a legend; counts as text.
@Composable
private fun TriggersCard(summary: TriggerSummary) {
    val colors = MaterialTheme.colorScheme
    val smokedColor = colors.tertiary
    val resistedColor = colors.primary
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.triggers_title), style = MaterialTheme.typography.titleMedium)
        Caption(pluralStringResource(R.plurals.triggers_range, TRIGGER_DAYS.toInt(), TRIGGER_DAYS.toInt()))
        Spacer(modifier = Modifier.height(12.dp))
        if (summary.stats.isEmpty()) {
            Caption(stringResource(R.string.triggers_empty))
            return@InfoCard
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendSwatch(smokedColor)
            Text(stringResource(R.string.triggers_smoked), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Spacer(modifier = Modifier.width(16.dp))
            LegendSwatch(resistedColor)
            Text(stringResource(R.string.triggers_resisted), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(12.dp))
        val clock = rememberClockFormatter()
        val max = summary.stats.maxOf { it.total }.coerceAtLeast(1)
        summary.stats.forEach { stat ->
            val label = stringResource(stat.trigger.label)
            val description = stringResource(R.string.triggers_row_description, label, stat.smoked, stat.resisted)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                Icon(stat.trigger.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(R.string.triggers_counts, stat.smoked, stat.resisted),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .semantics { contentDescription = description }
                    ) {
                        val gap = 2.dp.toPx()
                        val radius = CornerRadius(4.dp.toPx())
                        val full = size.width * stat.total / max
                        val smokedWidth = full * stat.smoked / stat.total
                        val resistedWidth = full - smokedWidth
                        if (smokedWidth > 0) {
                            drawRoundRect(smokedColor, Offset.Zero, Size(smokedWidth - if (resistedWidth > 0) gap / 2 else 0f, size.height), radius)
                        }
                        if (resistedWidth > 0) {
                            val start = smokedWidth + if (smokedWidth > 0) gap / 2 else 0f
                            drawRoundRect(resistedColor, Offset(start, 0f), Size(full - start, size.height), radius)
                        }
                    }
                    stat.peakHour?.let { hour ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.triggers_usually, clock(hour * 60)),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
        val untagged = summary.untaggedSmoked + summary.untaggedResisted
        if (untagged > 0) {
            Spacer(modifier = Modifier.height(4.dp))
            Caption(pluralStringResource(R.plurals.triggers_untagged, untagged, untagged))
        }
    }
}

@Composable
private fun LegendSwatch(color: Color) {
    Canvas(modifier = Modifier.width(14.dp).height(8.dp)) {
        drawRoundRect(color, cornerRadius = CornerRadius(4.dp.toPx()))
    }
    Spacer(modifier = Modifier.width(6.dp))
}

// A figure with its label; with a trend (change in cigarettes a day vs the week before), an arrow
// and a word, coloured as a status (fewer is good).
@Composable
private fun Figure(value: String, label: String, modifier: Modifier = Modifier, trend: Double? = null) {
    // A gap on the right, so long labels in neighbouring columns don't run together.
    Column(modifier = modifier.padding(end = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall)
            if (trend != null) {
                val rounded = (trend * 10).roundToInt()
                val (icon, tint) = when {
                    rounded < 0 -> Icons.AutoMirrored.Outlined.TrendingDown to StatusGood
                    rounded > 0 -> Icons.AutoMirrored.Outlined.TrendingUp to StatusCritical
                    else -> Icons.AutoMirrored.Outlined.TrendingFlat to StatusWarning
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (trend != null) {
            val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
            val rounded = (trend * 10).roundToInt()
            Text(
                text = when {
                    rounded < 0 -> stringResource(R.string.recap_trend_down, number.format(abs(trend)))
                    rounded > 0 -> stringResource(R.string.recap_trend_up, number.format(trend))
                    else -> stringResource(R.string.recap_trend_same)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ValueRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Caption(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun signedAmount(amount: Double, plan: QuitPlan): String {
    val text = formatMoney(abs(amount), plan.currencyCode)
    return when {
        (amount * 100).roundToInt() < 0 -> "−$text"
        (amount * 100).roundToInt() > 0 -> "+$text"
        else -> text
    }
}

// A calendar year at a glance (finished days, like the Plan tab), with a chip per year once
// there's more than one: the headline figures, money, how the cigarettes went against the
// timer, slips, the best month, and a bar per month.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearCard(plan: QuitPlan, nowMillis: Long, log: SmokeLog, prices: List<PricePoint>, zone: ZoneId) {
    val years = YearRecaps.years(plan, nowMillis, zone)
    if (years.isEmpty()) return
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val year = chosen?.takeIf { it in years } ?: YearRecaps.defaultYear(plan, nowMillis, zone) ?: return
    val recap = YearRecaps.recap(plan, year, nowMillis, log, prices, zone) ?: return
    val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    val locale = currentLocale()
    fun monthName(month: YearMonth) =
        month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }

    InfoCard(modifier = Modifier.fillMaxWidth().testTag("year_recap")) {
        Text(
            text = stringResource(if (recap.complete) R.string.year_title else R.string.year_title_so_far, year.toString()),
            style = MaterialTheme.typography.titleMedium
        )
        val range = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        Caption(stringResource(R.string.recap_range, recap.firstDay.format(range), recap.lastDay.format(range)))
        if (years.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                years.sorted().forEach { option ->
                    FilterChip(selected = option == year, onClick = { chosen = option }, label = { Text(option.toString()) })
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        val cuttingDown = recap.cutDownDays > 0
        Row {
            if (cuttingDown) {
                Figure(recap.smoked.toString(), stringResource(R.string.year_smoked), Modifier.weight(1f))
            } else {
                Figure(
                    value = stringResource(R.string.plan_days_within_value, recap.smokeFreeDays, recap.days),
                    label = stringResource(R.string.recap_smoke_free_days),
                    modifier = Modifier.weight(1f)
                )
            }
            Figure(recap.notSmoked.toString(), stringResource(R.string.year_not_smoked), Modifier.weight(1f))
            Figure(recap.resisted.toString(), stringResource(R.string.recap_resisted), Modifier.weight(1f))
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        recap.notSpent?.let { ValueRow(stringResource(R.string.recap_not_spent), formatMoney(it, plan.currencyCode)) }
        recap.spent?.takeIf { cuttingDown || it > 0.005 }?.let { ValueRow(stringResource(R.string.recap_spent), formatMoney(it, plan.currencyCode)) }
        if (cuttingDown) {
            ValueRow(
                stringResource(R.string.plan_days_within),
                stringResource(R.string.plan_days_within_value, recap.daysWithinLimit, recap.cutDownDays)
            )
        }
        if (cuttingDown && recap.afterQuitDays > 0) {
            ValueRow(
                stringResource(R.string.recap_smoke_free_days),
                stringResource(R.string.plan_days_within_value, recap.smokeFreeDays, recap.afterQuitDays)
            )
        }
        if (recap.afterQuitDays > 0) {
            ValueRow(stringResource(R.string.recap_slips), recap.slips.toString())
        }
        recap.bestMonth?.let {
            ValueRow(
                stringResource(R.string.year_best_month),
                stringResource(R.string.year_best_month_value, monthName(it.month), number.format(it.averagePerDay))
            )
        }
        recap.topTrigger?.let { ValueRow(stringResource(R.string.recap_top_trigger), stringResource(it.label)) }
        recap.topCravingTrigger?.let { ValueRow(stringResource(R.string.recap_top_craving), stringResource(it.label)) }
        if (recap.chains > 0) {
            ValueRow(
                stringResource(R.string.chain_title),
                pluralStringResource(R.plurals.chain_count, recap.chains, recap.chains) + " · " +
                    pluralStringResource(R.plurals.chain_cigarette_count, recap.inChains, recap.inChains)
            )
        }

        if (recap.onTime + recap.early + recap.overLimit > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = stringResource(R.string.year_timer), style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            CigaretteSummary(recap.onTime, recap.early, recap.overLimit)
        }

        if (recap.months.size >= 2) {
            Spacer(modifier = Modifier.height(16.dp))
            MonthChart(recap, cuttingDown, ::monthName)
        }
    }
}

// One bar per month of the year: the average a day while cutting down, or the smoke-free days
// once quit. Months outside the plan have no bar. Tap a bar for its value.
@Composable
private fun MonthChart(recap: YearRecap, cuttingDown: Boolean, monthName: (YearMonth) -> String) {
    val colors = MaterialTheme.colorScheme
    val locale = currentLocale()
    val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    var selected by rememberSaveable(recap.year) { mutableStateOf<Int?>(null) }
    val byMonth = recap.months.associateBy { it.month.monthValue }
    fun value(month: MonthTotal) = if (cuttingDown) month.averagePerDay else month.smokeFreeDays.toDouble()
    val maxValue = recap.months.maxOf { value(it) }.takeIf { it > 0 } ?: 1.0

    Text(
        text = stringResource(if (cuttingDown) R.string.year_by_month_average else R.string.year_by_month_smoke_free),
        style = MaterialTheme.typography.titleSmall
    )
    Spacer(modifier = Modifier.height(4.dp))
    val chosen = selected?.let { byMonth[it] }
    Text(
        text = when {
            chosen == null -> stringResource(R.string.year_month_hint)
            cuttingDown -> stringResource(R.string.year_month_average, monthName(chosen.month), number.format(chosen.averagePerDay))
            else -> pluralStringResource(R.plurals.year_month_smoke_free, chosen.days, monthName(chosen.month), chosen.smokeFreeDays, chosen.days)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(12.dp))
    val description = stringResource(R.string.year_chart_description)
    val barColor = colors.primary
    val selectedColor = colors.onSurface
    val baseline = colors.outlineVariant
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .semantics { contentDescription = description }
            .pointerInput(recap) {
                detectTapGestures { offset ->
                    val month = (offset.x / size.width * 12).toInt().coerceIn(0, 11) + 1
                    if (month in byMonth) selected = if (selected == month) null else month
                }
            }
    ) {
        val gap = 2.dp.toPx()
        val slot = size.width / 12
        val radius = CornerRadius(4.dp.toPx())
        byMonth.forEach { (monthValue, month) ->
            val height = (value(month) / maxValue).toFloat() * (size.height - 2.dp.toPx())
            if (height <= 0f) return@forEach
            val left = (monthValue - 1) * slot + gap / 2
            val rect = RoundRect(
                left = left,
                top = size.height - height,
                right = left + slot - gap,
                bottom = size.height,
                topLeftCornerRadius = radius,
                topRightCornerRadius = radius,
                bottomRightCornerRadius = CornerRadius.Zero,
                bottomLeftCornerRadius = CornerRadius.Zero
            )
            drawPath(Path().apply { addRoundRect(rect) }, if (monthValue == selected) selectedColor else barColor)
        }
        drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
    Spacer(modifier = Modifier.height(4.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        java.time.Month.entries.forEach { month ->
            Text(
                text = month.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// Chain smoking over the last 30 days: cigarettes at most 15 minutes after the one before.
// How often it happened, how many cigarettes it took, the longest run, when and with what it
// usually happens, and the trend against the 30 days before. Hidden with nothing smoked.
@Composable
private fun ChainCard(stats: ChainStats) {
    if (stats.cigarettes == 0) return
    val clock = rememberClockFormatter()
    InfoCard(modifier = Modifier.fillMaxWidth().testTag("chain_smoking")) {
        Text(text = stringResource(R.string.chain_title), style = MaterialTheme.typography.titleMedium)
        Caption(pluralStringResource(R.plurals.chain_caption, ChainSmoking.GAP_MINUTES, ChainSmoking.GAP_MINUTES))
        Spacer(modifier = Modifier.height(12.dp))
        if (stats.chains == 0) {
            Text(text = stringResource(R.string.chain_none), style = MaterialTheme.typography.bodyMedium)
            return@InfoCard
        }
        Row {
            Figure(stats.chains.toString(), stringResource(R.string.chain_times), Modifier.weight(1f))
            Figure(stats.inChains.toString(), stringResource(R.string.chain_cigarettes), Modifier.weight(1f))
            Figure(stats.longest.toString(), stringResource(R.string.chain_longest), Modifier.weight(1f))
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        ValueRow(stringResource(R.string.chain_share), NumberFormat.getPercentInstance().format(stats.share))
        stats.peakHour?.let { ValueRow(stringResource(R.string.chain_peak), clock(it * 60)) }
        stats.topTrigger?.let { ValueRow(stringResource(R.string.recap_top_trigger), stringResource(it.label)) }
        stats.previousChains?.let { previous ->
            ValueRow(
                stringResource(R.string.chain_trend),
                stringResource(
                    when {
                        stats.chains < previous -> R.string.chain_trend_down
                        stats.chains > previous -> R.string.chain_trend_up
                        else -> R.string.chain_trend_same
                    }
                )
            )
        }
    }
}
