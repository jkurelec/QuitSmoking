package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.max

// The WHO timeline of what happens after the last cigarette (texts in HealthCard / strings).
enum class HealthMilestone(val afterMillis: Long) {
    MINUTES_20(20 * MINUTE),
    HOURS_12(12 * HOUR),
    WEEKS_12(12 * 7 * DAY),
    MONTHS_9(270 * DAY),
    YEAR_1(365 * DAY),
    YEARS_5(5 * 365 * DAY),
    YEARS_10(10 * 365 * DAY),
    YEARS_15(15 * 365 * DAY)
}

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR

data class Streaks(
    // Cutting down: finished days in a row within the limit (0 once today goes over).
    // Smoke-free: whole days without smoking.
    val current: Int,
    val best: Int,
    val smokeFree: Boolean,
    // The longest time between two cigarettes since the start (the current gap included).
    val longestGapMillis: Long
)

data class TriggerStat(val trigger: Trigger, val smoked: Int, val resisted: Int, val peakHour: Int?) {
    val total: Int get() = smoked + resisted
}

data class TriggerSummary(
    // Most frequent first; only triggers that came up.
    val stats: List<TriggerStat>,
    val untaggedSmoked: Int,
    val untaggedResisted: Int
) {
    val resisted: Int get() = stats.sumOf { it.resisted } + untaggedResisted
}

// Last week (Monday to Sunday) at a glance.
data class WeekRecap(
    val weekStart: LocalDate,
    // Days of the week that were part of the plan (fewer if it started mid-week).
    val days: Int,
    val smoked: Int,
    // Cutting-down days only; null when the whole week was smoke-free.
    val limitTotal: Int?,
    val daysWithinLimit: Int?,
    val resisted: Int,
    // Money (null without a price): spent, not spent against the old habit, and against the plan.
    val spent: Double?,
    val notSpent: Double?,
    val planMoney: Double?,
    val averagePerDay: Double,
    // Days of the week after quitting: how many without a cigarette, and the cigarettes smoked
    // (slips). Null when the whole week was spent cutting down.
    val smokeFreeDays: Int?,
    val slips: Int?,
    // What cravings came with most (resisted ones).
    val topCravingTrigger: Trigger?,
    // The week before, for the trend; null if the plan hadn't started.
    val previousAverage: Double?,
    // The day with the fewest cigarettes (the latest of equals), while cutting down.
    val bestDay: LocalDate?,
    val bestDaySmoked: Int?,
    val topTrigger: Trigger?
)

sealed interface PaceSuggestion {
    // Over the limit on overDays of the last `days` days: a slower pace might be kinder.
    data class SlowDown(val overDays: Int, val days: Int) : PaceSuggestion

    // Comfortably under the limit every day of the last week: could go faster.
    data class SpeedUp(val days: Int) : PaceSuggestion
}

// Something worth a notification. The id is stable, so each is announced once (per plan).
sealed class ReachedMilestone(val id: String) {
    class Health(val milestone: HealthMilestone) : ReachedMilestone("health_${milestone.name}")
    class Money(val amount: Int) : ReachedMilestone("money_$amount")
    class Streak(val days: Int, startDay: Long) : ReachedMilestone("streak_${startDay}_$days")
    class Resisted(val count: Int) : ReachedMilestone("resisted_$count")
}

// Stats beyond the plan itself: streaks, triggers and cravings, the weekly recap, the pace
// suggestion and milestones. Pure functions over the plan and the record, like PlanStats.
object Insights {

    val MONEY_MILESTONES = listOf(10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000)
    val STREAK_MILESTONES = listOf(3, 7, 14, 30, 60, 100, 200, 365)
    val RESISTED_MILESTONES = listOf(10, 25, 50, 100, 250, 500, 1000)

    fun streaks(plan: QuitPlan, nowMillis: Long, log: SmokeLog, zone: ZoneId = ZoneId.systemDefault()): Streaks {
        val counts = log.counts
        val today = PlanStats.activeDay(plan, nowMillis, zone)
        val start = plan.startDate(zone)

        // Cutting-down days: runs of days within the limit (nothing recorded = nothing smoked).
        var run = 0
        var best = 0
        var day = start
        val cutDownEnd = if (plan.method == QuitMethod.GRADUAL) minOf(today, plan.smokeFreeDate) else start
        while (day.isBefore(cutDownEnd)) {
            run = if ((counts[day.toEpochDay()] ?: 0) <= PlanStats.limitFor(plan, day, counts, zone)) run + 1 else 0
            best = max(best, run)
            day = day.plusDays(1)
        }

        val gap = longestGap(plan, nowMillis, log)
        SmokeFree.status(plan, nowMillis, log, zone)?.let { status ->
            // Smoke-free: whole days since the last cigarette; the best is the longest such stretch.
            val days = ((nowMillis - status.cleanSinceMillis) / DAY).toInt()
            val slipTimes = log.entries.values.flatten().map { it.atMillis }
            val longest = SmokeFree.longestCleanDays(status, nowMillis, slipTimes)
            return Streaks(current = days, best = maxOf(best, days, longest), smokeFree = true, longestGapMillis = gap)
        }
        if ((counts[today.toEpochDay()] ?: 0) > PlanStats.limitFor(plan, today, counts, zone)) run = 0
        return Streaks(current = run, best = max(best, run), smokeFree = false, longestGapMillis = gap)
    }

    private fun longestGap(plan: QuitPlan, nowMillis: Long, log: SmokeLog): Long {
        val times = log.entries.values.flatten().map { it.atMillis }.filter { it >= plan.startedAtMillis }.sorted()
        var previous = plan.startedAtMillis
        var longest = 0L
        (times + nowMillis).forEach { time ->
            longest = max(longest, time - previous)
            previous = time
        }
        return longest
    }

    // All triggers in the order to offer them for a cigarette: the ones picked most often first.
    // Equal ones (such as those never picked) keep their usual order.
    fun triggersForSmoking(log: SmokeLog): List<Trigger> {
        val smoked = log.entries.values.flatten().groupingBy { it.trigger }.eachCount()
        return Trigger.entries.sortedByDescending { smoked[it] ?: 0 }
    }

    // The same for a craving: by past cravings, then by cigarettes.
    fun triggersForCraving(log: SmokeLog): List<Trigger> {
        val resisted = log.cravings.values.flatten().groupingBy { it.trigger }.eachCount()
        return triggersForSmoking(log).sortedByDescending { resisted[it] ?: 0 }
    }

    // Cigarettes and resisted cravings by trigger, from `from` to `to` (inclusive).
    fun triggers(log: SmokeLog, from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): TriggerSummary {
        val range = from.toEpochDay()..to.toEpochDay()
        val smoked = log.entries.filterKeys { it in range }.values.flatten()
        val resisted = log.cravings.filterKeys { it in range }.values.flatten()
        val stats = Trigger.entries.mapNotNull { trigger ->
            val s = smoked.filter { it.trigger == trigger }
            val r = resisted.filter { it.trigger == trigger }
            if (s.isEmpty() && r.isEmpty()) return@mapNotNull null
            val hours = (s.map { it.atMillis } + r.map { it.atMillis })
                .map { Instant.ofEpochMilli(it).atZone(zone).hour }
            val peak = hours.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            TriggerStat(trigger, s.size, r.size, peak)
        }.sortedByDescending { it.total }
        return TriggerSummary(
            stats = stats,
            untaggedSmoked = smoked.count { it.trigger == null },
            untaggedResisted = resisted.count { it.trigger == null }
        )
    }

    fun resisted(log: SmokeLog, from: LocalDate, to: LocalDate): Int =
        log.cravings.filterKeys { it in from.toEpochDay()..to.toEpochDay() }.values.sumOf { it.size }

    fun resistedTotal(log: SmokeLog): Int = log.cravings.values.sumOf { it.size }

    // Monday of the week before the one `nowMillis` falls in.
    fun lastWeekStart(plan: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        PlanStats.activeDay(plan, nowMillis, zone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)

    // Last full week, Monday to Sunday; null if the plan started after it.
    fun lastWeekRecap(
        plan: QuitPlan,
        nowMillis: Long,
        log: SmokeLog,
        prices: List<PricePoint> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault()
    ): WeekRecap? {
        val weekStart = lastWeekStart(plan, nowMillis, zone)
        val days = weekDays(plan, weekStart, zone).ifEmpty { return null }
        val pricing = PlanStats.Pricing(plan, prices, log)
        val counts = log.counts
        val smokeFreeSince = plan.smokeFreeDate.takeIf { plan.method == QuitMethod.GRADUAL }
            ?: plan.startDate(zone)
        val cutDown = days.filter { plan.method == QuitMethod.GRADUAL && it.isBefore(smokeFreeSince) }
        val afterQuit = days.filter { it !in cutDown }
        val slips = PlanStats.smokeFreeSinceMillis(plan, nowMillis, zone)
            ?.let { SmokeFree.slipsByDay(plan, it, log) }.orEmpty()

        val (_, notSpent, planMoney) = periodTotals(plan, days, cutDown.toSet(), pricing, counts, zone)

        val smoked = days.sumOf { counts[it.toEpochDay()] ?: 0 }
        val previousDays = weekDays(plan, weekStart.minusWeeks(1), zone)
        val best = cutDown.minWithOrNull(compareBy<LocalDate> { counts[it.toEpochDay()] ?: 0 }.thenByDescending { it })
        val triggers = triggers(log, days.first(), days.last(), zone)
        return WeekRecap(
            weekStart = weekStart,
            days = days.size,
            smoked = smoked,
            limitTotal = cutDown.takeIf { it.isNotEmpty() }?.sumOf { PlanStats.limitFor(plan, it, counts, zone) },
            daysWithinLimit = cutDown.takeIf { it.isNotEmpty() }
                ?.count { (counts[it.toEpochDay()] ?: 0) <= PlanStats.limitFor(plan, it, counts, zone) },
            resisted = resisted(log, days.first(), days.last()),
            spent = days.sumOf { pricing.spentOn(it) }.takeIf { pricing.known },
            notSpent = notSpent.takeIf { pricing.known },
            planMoney = planMoney.takeIf { pricing.known && cutDown.isNotEmpty() },
            averagePerDay = smoked.toDouble() / days.size,
            smokeFreeDays = afterQuit.takeIf { it.isNotEmpty() }?.count { (slips[it.toEpochDay()] ?: 0) == 0 },
            slips = afterQuit.takeIf { it.isNotEmpty() }?.sumOf { slips[it.toEpochDay()] ?: 0 },
            topCravingTrigger = triggers.stats.filter { it.resisted > 0 }.maxByOrNull { it.resisted }?.trigger,
            previousAverage = previousDays.takeIf { it.isNotEmpty() }
                ?.let { list -> list.sumOf { counts[it.toEpochDay()] ?: 0 }.toDouble() / list.size },
            bestDay = best,
            bestDaySmoked = best?.let { counts[it.toEpochDay()] ?: 0 },
            topTrigger = triggers.stats.firstOrNull { it.smoked > 0 }?.trigger
        )
    }

    // Cigarettes not smoked and money over some days of the plan, as in PlanStats.savings:
    // against the old daily amount, and (cutting-down days) against the limit. A cutting-down
    // day with nothing recorded counts as the plan kept.
    internal data class PeriodTotals(val notSmoked: Double, val notSpent: Double, val planMoney: Double)

    internal fun periodTotals(
        plan: QuitPlan,
        days: List<LocalDate>,
        cutDown: Set<LocalDate>,
        pricing: PlanStats.Pricing,
        counts: Map<Long, Int>,
        zone: ZoneId
    ): PeriodTotals {
        var notSmoked = 0.0
        var notSpent = 0.0
        var planMoney = 0.0
        days.forEach { day ->
            val logged = counts[day.toEpochDay()]
            if (day in cutDown) {
                val limit = PlanStats.limitFor(plan, day, counts, zone)
                val spent = if (logged != null) pricing.spentOn(day) else limit * pricing.priceOn(day)
                notSmoked += plan.cigarettesPerDay - (logged ?: limit)
                notSpent += plan.cigarettesPerDay * pricing.priceOn(day) - spent
                planMoney += (limit - (logged ?: limit)) * pricing.averageCostOn(day)
            } else {
                // Smoke-free (part of) day: the old daily amount not bought.
                val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
                val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val from = max(dayStart, plan.startedAtMillis.takeIf { plan.method == QuitMethod.QUIT_NOW } ?: dayStart)
                val share = (dayEnd - from).coerceAtLeast(0).toDouble() / (dayEnd - dayStart)
                notSmoked += share * plan.cigarettesPerDay - (logged ?: 0)
                notSpent += share * plan.cigarettesPerDay * pricing.priceOn(day) - pricing.spentOn(day)
            }
        }
        return PeriodTotals(notSmoked, notSpent, planMoney)
    }

    private fun weekDays(plan: QuitPlan, weekStart: LocalDate, zone: ZoneId): List<LocalDate> {
        val start = plan.startDate(zone)
        return (0L..6L).map { weekStart.plusDays(it) }.filter { !it.isBefore(start) }
    }

    // Whether to suggest a different pace, from the last 7 finished days (at least 5).
    fun paceSuggestion(plan: QuitPlan, nowMillis: Long, counts: Map<Long, Int>, zone: ZoneId = ZoneId.systemDefault()): PaceSuggestion? {
        if (plan.method != QuitMethod.GRADUAL) return null
        val today = PlanStats.activeDay(plan, nowMillis, zone)
        if (!today.isBefore(plan.smokeFreeDate)) return null
        val first = maxOf(plan.startDate(zone), today.minusDays(7))
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it.isBefore(today) }.toList()
        if (days.size < 5) return null
        val results = days.map { (counts[it.toEpochDay()] ?: 0) to PlanStats.limitFor(plan, it, counts, zone) }
        val overDays = results.count { (smoked, limit) -> smoked > limit }
        if (overDays >= 4) return PaceSuggestion.SlowDown(overDays, days.size)
        val weeksLeft = (plan.smokeFreeDate.toEpochDay() - today.toEpochDay()) / 7
        val comfortable = days.size == 7 && results.all { (smoked, limit) -> smoked <= limit - 2 }
        if (comfortable && weeksLeft >= 2) return PaceSuggestion.SpeedUp(days.size)
        return null
    }

    // Everything reached so far that's worth announcing.
    fun reachedMilestones(
        plan: QuitPlan,
        nowMillis: Long,
        log: SmokeLog,
        prices: List<PricePoint> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<ReachedMilestone> {
        val reached = mutableListOf<ReachedMilestone>()
        SmokeFree.status(plan, nowMillis, log, zone)?.let { status ->
            HealthMilestone.entries.filter { SmokeFree.healthStartMillis(status, it) + it.afterMillis <= nowMillis }
                .forEach { reached += ReachedMilestone.Health(it) }
        }
        PlanStats.savings(plan, nowMillis, log, prices, zone).moneyNotSpent?.let { saved ->
            MONEY_MILESTONES.filter { saved >= it }.forEach { reached += ReachedMilestone.Money(it) }
        }
        val streaks = streaks(plan, nowMillis, log, zone)
        if (streaks.current > 0) {
            val startDay = PlanStats.activeDay(plan, nowMillis, zone).toEpochDay() - streaks.current
            STREAK_MILESTONES.filter { streaks.current >= it }.forEach { reached += ReachedMilestone.Streak(it, startDay) }
        }
        val resisted = resistedTotal(log)
        RESISTED_MILESTONES.filter { resisted >= it }.forEach { reached += ReachedMilestone.Resisted(it) }
        return reached
    }

    // When the next health milestone falls (smoke-free only), for scheduling its notification.
    // Only once smoke-free (not between cigarettes while cutting down).
    fun nextHealthMilestoneMillis(plan: QuitPlan, nowMillis: Long, log: SmokeLog, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val status = SmokeFree.status(plan, nowMillis, log, zone) ?: return null
        return HealthMilestone.entries.map { SmokeFree.healthStartMillis(status, it) + it.afterMillis }
            .filter { it > nowMillis }.minOrNull()
    }
}
