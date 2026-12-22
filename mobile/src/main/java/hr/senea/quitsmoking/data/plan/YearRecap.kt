package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

// One month of a year recap: the plan days in it, what was smoked, and the smoke-free days.
data class MonthTotal(val month: YearMonth, val days: Int, val cutDownDays: Int, val smoked: Int, val smokeFreeDays: Int) {
    val averagePerDay: Double get() = if (days > 0) smoked.toDouble() / days else 0.0
}

// A calendar year of the plan, finished days only (like the Plan tab): the current year runs up
// to yesterday.
data class YearRecap(
    val year: Int,
    // False while the year is still going.
    val complete: Boolean,
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val days: Int,
    val smoked: Int,
    // Against the old daily amount.
    val notSmoked: Int,
    val spent: Double?,
    val notSpent: Double?,
    val resisted: Int,
    // Cutting-down days: how many, how many within the limit, and each cigarette against the
    // timer (on time, early, over the limit).
    val cutDownDays: Int,
    val daysWithinLimit: Int,
    val onTime: Int,
    val early: Int,
    val overLimit: Int,
    // Days after quitting: how many, how many without a cigarette, and the slips.
    val afterQuitDays: Int,
    val smokeFreeDays: Int,
    val slips: Int,
    // Chain smoking (see ChainSmoking): how many times, and the cigarettes in those runs.
    val chains: Int,
    val inChains: Int,
    val months: List<MonthTotal>,
    // The cutting-down month with the fewest a day (needs two months to compare).
    val bestMonth: MonthTotal?,
    val topTrigger: Trigger?,
    val topCravingTrigger: Trigger?
)

object YearRecaps {

    // Years with at least one finished day of the plan, newest first.
    fun years(plan: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): List<Int> {
        val start = plan.startDate(zone)
        val last = PlanStats.activeDay(plan, nowMillis, zone).minusDays(1)
        if (last.isBefore(start)) return emptyList()
        return (last.year downTo start.year).toList()
    }

    // The year to open on: this one, unless it has barely started and last year has more.
    fun defaultYear(plan: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int? {
        val years = years(plan, nowMillis, zone)
        val latest = years.firstOrNull() ?: return null
        val last = PlanStats.activeDay(plan, nowMillis, zone).minusDays(1)
        return if (latest == last.year && last.dayOfYear < 7 && years.size > 1) years[1] else latest
    }

    fun recap(
        plan: QuitPlan,
        year: Int,
        nowMillis: Long,
        log: SmokeLog,
        prices: List<PricePoint> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault()
    ): YearRecap? {
        val yesterday = PlanStats.activeDay(plan, nowMillis, zone).minusDays(1)
        val first = maxOf(plan.startDate(zone), LocalDate.of(year, 1, 1))
        val last = minOf(yesterday, LocalDate.of(year, 12, 31))
        if (last.isBefore(first)) return null
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()

        val counts = log.counts
        val pricing = PlanStats.Pricing(plan, prices, log)
        val smokeFreeSince = plan.smokeFreeDate.takeIf { plan.method == QuitMethod.GRADUAL } ?: plan.startDate(zone)
        val cutDown = days.filter { plan.method == QuitMethod.GRADUAL && it.isBefore(smokeFreeSince) }.toSet()
        val afterQuit = days.filter { it !in cutDown }
        val slips = PlanStats.smokeFreeSinceMillis(plan, nowMillis, zone)
            ?.let { SmokeFree.slipsByDay(plan, it, log) }.orEmpty()
        fun slipsOn(day: LocalDate) = slips[day.toEpochDay()] ?: 0

        val totals = Insights.periodTotals(plan, days, cutDown, pricing, counts, zone)
        val timed = cutDown.flatMap { PlanStats.timedCigarettes(plan, it, log, zone) }
        val months = days.groupBy { YearMonth.from(it) }.map { (month, monthDays) ->
            MonthTotal(
                month = month,
                days = monthDays.size,
                cutDownDays = monthDays.count { it in cutDown },
                smoked = monthDays.sumOf { counts[it.toEpochDay()] ?: 0 },
                smokeFreeDays = monthDays.count { it !in cutDown && slipsOn(it) == 0 }
            )
        }
        val triggers = Insights.triggers(log, first, last, zone)
        val chains = ChainSmoking.stats(log, first, last, zone)

        return YearRecap(
            year = year,
            complete = last == LocalDate.of(year, 12, 31),
            firstDay = first,
            lastDay = last,
            days = days.size,
            smoked = days.sumOf { counts[it.toEpochDay()] ?: 0 },
            notSmoked = totals.notSmoked.roundToInt().coerceAtLeast(0),
            spent = days.sumOf { pricing.spentOn(it) }.takeIf { pricing.known },
            notSpent = totals.notSpent.takeIf { pricing.known },
            resisted = Insights.resisted(log, first, last),
            cutDownDays = cutDown.size,
            daysWithinLimit = cutDown.count { (counts[it.toEpochDay()] ?: 0) <= PlanStats.limitFor(plan, it, counts, zone) },
            onTime = timed.count { it.onTime },
            early = timed.count { it.early },
            overLimit = timed.count { it.overLimit },
            afterQuitDays = afterQuit.size,
            smokeFreeDays = afterQuit.count { slipsOn(it) == 0 },
            slips = afterQuit.sumOf { slipsOn(it) },
            chains = chains.chains,
            inChains = chains.inChains,
            months = months,
            bestMonth = months.filter { it.cutDownDays == it.days && it.days >= 7 }
                .takeIf { it.size >= 2 }?.minByOrNull { it.averagePerDay },
            topTrigger = triggers.stats.firstOrNull { it.smoked > 0 }?.trigger,
            topCravingTrigger = triggers.stats.filter { it.resisted > 0 }.maxByOrNull { it.resisted }?.trigger
        )
    }
}
