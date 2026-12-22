package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val MILLIS_PER_DAY = 24 * 60 * 60 * 1000.0

// Smoke-free milestones shown on Home, in days.
val MILESTONE_DAYS = listOf(1, 3, 7, 14, 30, 90, 182, 365)

// Whether the user may smoke now, on a gradual plan.
sealed interface Pace {
    // The next cigarette's slot has opened.
    data object Allowed : Pace

    // The next slot opens at this time.
    data class NextAt(val millis: Long) : Pace

    // Today's allowance is used up (or today's limit is zero).
    data object LimitReached : Pace
}

// The recent days of a gradual plan, for the weekly card on Home.
data class WeekSummary(
    // Days covered (up to 7: fewer while the plan is new).
    val days: Int,
    // True when the only day covered is today (a plan started today), so it's "so far".
    val includesToday: Boolean,
    val averagePerDay: Double,
    // Average of the daily limits (penalties included) over the same days.
    val averageGoal: Double,
    // Average cigarettes per day in each hour of the day, 0..23 (only timed logs).
    val hourlyAverage: List<Double>,
    // Limits minus cigarettes smoked, summed over the days: positive = under target.
    val underTarget: Int,
    // Money spent on the cigarettes logged in these days (their recorded costs). Null without a price.
    val spent: Double?,
    // The same days' difference from the limits in money: + under target, - over. Null without a price.
    val moneyUnderTarget: Double?
) {
    val status: TargetStatus
        get() = when {
            averagePerDay < averageGoal - ON_TARGET_MARGIN -> TargetStatus.BELOW
            averagePerDay > averageGoal + ON_TARGET_MARGIN -> TargetStatus.ABOVE
            else -> TargetStatus.ON_TARGET
        }

    private companion object {
        // Within half a cigarette a day of the goal counts as "on target".
        const val ON_TARGET_MARGIN = 0.5
    }
}

enum class TargetStatus { BELOW, ON_TARGET, ABOVE }

// Money (and cigarettes) tracked two ways. Null money values mean no pack price was given.
data class Savings(
    // Long-term: against the old habit (cigarettesPerDay), from the start until now. Finished
    // cutting-down days and smoke-free time count; today's smoking counts once the day is over.
    val cigarettesNotSmoked: Int,
    val moneyNotSpent: Double?,
    // Sticking to the plan (cut-down plans only, else null): under (+) or over (-) the daily
    // limits, over finished days, plus anything already over today's limit.
    val planCigarettes: Int?,
    val planMoney: Double?,
    // Actually spent on logged cigarettes, from the cost recorded with each one: in total, today,
    // and over the last 7 days (today included).
    val spent: Double?,
    val spentToday: Double?,
    val spentLast7Days: Double?
)

// One day of a gradual plan, for the plan chart: what was smoked (null = nothing recorded) and
// the limit that applied.
data class PlanDay(val day: LocalDate, val smoked: Int?, val limit: Int)

// A cigarette from today's record, and whether it kept to the plan: within the day's limit and
// not before its slot on the timer.
data class TimedCigarette(val atMillis: Long, val early: Boolean, val overLimit: Boolean) {
    val onTime: Boolean get() = !early && !overLimit
}

// Totals for the Plan tab.
data class PlanTotals(
    // Smoked on finished days (today not included).
    val totalSmoked: Int,
    // Finished days of the plan so far (today not included).
    val days: Int,
    // Finished days with something recorded, and how many of those stayed within the limit.
    val recordedDays: Int,
    val daysWithinLimit: Int
)

data class Milestone(
    // The milestone being worked towards, in days; null once every milestone is behind the user.
    val nextDays: Int?,
    // Progress from the previous milestone (or the quit moment) to the next one, 0..1.
    val progress: Float,
    // Time left until the next milestone.
    val remaining: Duration
)

// Progress figures derived from a plan, the current time, and the cigarette log. Pure functions,
// so they can be unit-tested without Android.
object PlanStats {

    // When the user became smoke-free: the quit moment for QUIT_NOW, and the start of the target
    // day for a gradual plan once that day has arrived. Null while still cutting down.
    fun smokeFreeSinceMillis(plan: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? =
        when (plan.method) {
            QuitMethod.QUIT_NOW -> plan.startedAtMillis
            QuitMethod.GRADUAL -> {
                val since = plan.smokeFreeDate.atStartOfDay(zone).toInstant().toEpochMilli()
                since.takeIf { nowMillis >= it }
            }
        }

    // Both ways of counting savings; see Savings. Money uses the price that applied on each day
    // (price history), and the cost recorded with each logged cigarette.
    fun savings(
        plan: QuitPlan,
        nowMillis: Long,
        log: SmokeLog,
        prices: List<PricePoint> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault(),
        // Finished days only (the Plan tab): leaves out today, which is still going and would
        // skew the totals.
        excludeToday: Boolean = false
    ): Savings {
        val pricing = Pricing(plan, prices, log)
        val counts = log.counts
        val perDay = plan.cigarettesPerDay
        val today = activeDay(plan, nowMillis, zone)
        val until = if (excludeToday) min(nowMillis, today.atStartOfDay(zone).toInstant().toEpochMilli()) else nowMillis
        var notSmoked = 0.0
        var notSpent = 0.0
        var planCigarettes = 0
        var planMoney = 0.0

        if (plan.method == QuitMethod.GRADUAL) {
            val end = minOf(today, plan.smokeFreeDate)
            var day = plan.startDate(zone)
            while (day.isBefore(end)) {
                val limit = limitFor(plan, day, counts, zone)
                val logged = counts[day.toEpochDay()]
                // Nothing logged: assume the plan was kept rather than guess zero.
                val smoked = logged ?: limit
                val smokedCost = if (logged != null) pricing.spentOn(day) else limit * pricing.priceOn(day)
                notSmoked += perDay - smoked
                notSpent += perDay * pricing.priceOn(day) - smokedCost
                planCigarettes += limit - smoked
                planMoney += (limit - smoked) * pricing.averageCostOn(day)
                day = day.plusDays(1)
            }
            // Today: going over the limit counts against the plan straight away.
            if (!excludeToday && today.isBefore(plan.smokeFreeDate)) {
                val over = (counts[today.toEpochDay()] ?: 0) - limitFor(plan, today, counts, zone)
                if (over > 0) {
                    planCigarettes -= over
                    planMoney -= over * pricing.averageCostOn(today)
                }
            }
        }

        // Smoke-free time: the old daily amount, pro rata, at each day's price.
        smokeFreeSinceMillis(plan, nowMillis, zone)?.let { since ->
            var day = Instant.ofEpochMilli(since).atZone(zone).toLocalDate()
            while (true) {
                val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
                val dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val from = max(since, dayStart)
                val to = min(until, dayEnd)
                if (to <= from) break
                val cigarettes = (to - from).toDouble() / (dayEnd - dayStart) * perDay
                notSmoked += cigarettes
                notSpent += cigarettes * pricing.priceOn(day)
                if (to == until) break
                day = day.plusDays(1)
            }
            // Slips: those cigarettes were smoked (and paid for) after all.
            val lastDay = if (excludeToday) today.toEpochDay() - 1 else today.toEpochDay()
            SmokeFree.slipsByDay(plan, since, log).filterKeys { it <= lastDay }.forEach { (day, slips) ->
                val entries = log.entries[day].orEmpty().filter { it.atMillis >= since }
                val untimed = slips - entries.size
                notSmoked -= slips
                notSpent -= entries.sumOf { it.cost ?: pricing.priceOn(LocalDate.ofEpochDay(day)) } +
                    untimed * pricing.priceOn(LocalDate.ofEpochDay(day))
            }
        }

        val startDay = plan.startDate(zone).toEpochDay()
        val lastDay = if (excludeToday) today.toEpochDay() - 1 else Long.MAX_VALUE
        val spent = counts.keys.filter { it in startDay..lastDay }.sumOf { pricing.spentOn(LocalDate.ofEpochDay(it)) }
        val gradual = plan.method == QuitMethod.GRADUAL
        return Savings(
            cigarettesNotSmoked = floor(notSmoked).toInt(),
            moneyNotSpent = notSpent.takeIf { pricing.known },
            planCigarettes = planCigarettes.takeIf { gradual },
            planMoney = planMoney.takeIf { gradual && pricing.known },
            spent = spent.takeIf { pricing.known },
            spentToday = pricing.spentOn(today).takeIf { pricing.known },
            spentLast7Days = (0L..6L).sumOf { pricing.spentOn(today.minusDays(it)) }.takeIf { pricing.known }
        )
    }

    // Each finished day of a gradual plan, from its start to yesterday (at most the last maxDays).
    // Today is left out: it's still going, and a half-day would drag the line down.
    fun planDays(
        plan: QuitPlan,
        nowMillis: Long,
        counts: Map<Long, Int>,
        maxDays: Int = 30,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<PlanDay> {
        val today = activeDay(plan, nowMillis, zone)
        val first = maxOf(plan.startDate(zone), today.minusDays(maxDays.toLong()))
        return generateSequence(first) { it.plusDays(1) }.takeWhile { it.isBefore(today) }
            .map { PlanDay(it, counts[it.toEpochDay()], limitFor(plan, it, counts, zone)) }
            .toList()
    }

    fun planTotals(plan: QuitPlan, nowMillis: Long, counts: Map<Long, Int>, zone: ZoneId = ZoneId.systemDefault()): PlanTotals {
        val today = activeDay(plan, nowMillis, zone)
        val start = plan.startDate(zone)
        val finished = generateSequence(start) { it.plusDays(1) }.takeWhile { it.isBefore(today) }
            .filter { counts.containsKey(it.toEpochDay()) }.toList()
        return PlanTotals(
            totalSmoked = counts.filterKeys { it >= start.toEpochDay() && it < today.toEpochDay() }.values.sum(),
            days = (today.toEpochDay() - start.toEpochDay()).toInt().coerceAtLeast(0),
            recordedDays = finished.size,
            daysWithinLimit = finished.count { (counts[it.toEpochDay()] ?: 0) <= limitFor(plan, it, counts, zone) }
        )
    }

    // A day's cigarettes in order, each checked against its slot: the n-th one of the day is
    // early if it came before the n-th slot opened (see pace), and over if past the limit.
    fun timedCigarettes(plan: QuitPlan, day: LocalDate, log: SmokeLog, zone: ZoneId = ZoneId.systemDefault()): List<TimedCigarette> {
        val limit = limitFor(plan, day, log.counts, zone)
        val (start, end) = awakeWindow(plan, day, zone)
        return log.entries[day.toEpochDay()].orEmpty().sortedBy { it.atMillis }.mapIndexed { index, entry ->
            val overLimit = index >= limit
            val opensAt = if (limit > 0) start + (end - start) / limit * index else Long.MAX_VALUE
            TimedCigarette(entry.atMillis, early = !overLimit && entry.atMillis < opensAt, overLimit = overLimit)
        }
    }

    // The moment the health clock runs from: the last recorded cigarette; without one, the quit
    // moment (or the start of a gradual plan).
    fun lastCigaretteMillis(plan: QuitPlan, log: SmokeLog): Long =
        log.entries.values.flatten().maxOfOrNull { it.atMillis }?.let { maxOf(it, plan.startedAtMillis) }
            ?: plan.startedAtMillis

    // Cigarettes not smoked compared with the old daily amount (the long-term count).
    fun cigarettesAvoided(
        plan: QuitPlan,
        nowMillis: Long,
        counts: Map<Long, Int>,
        zone: ZoneId = ZoneId.systemDefault()
    ): Int = savings(plan, nowMillis, SmokeLog(counts = counts), zone = zone).cigarettesNotSmoked

    // Next milestone for someone who has been smoke-free for elapsedMillis.
    fun milestone(elapsedMillis: Long): Milestone {
        val elapsed = max(0L, elapsedMillis)
        val next = MILESTONE_DAYS.firstOrNull { it * MILLIS_PER_DAY > elapsed }
            ?: return Milestone(nextDays = null, progress = 1f, remaining = Duration.ZERO)
        val previous = MILESTONE_DAYS.lastOrNull { it < next } ?: 0
        val from = previous * MILLIS_PER_DAY
        val to = next * MILLIS_PER_DAY
        return Milestone(
            nextDays = next,
            progress = ((elapsed - from) / (to - from)).toFloat().coerceIn(0f, 1f),
            remaining = Duration.ofMillis((to - elapsed).toLong())
        )
    }

    // The day the user is in, for logging and daily limits. With a bedtime after midnight, the
    // hours between midnight and bedtime still belong to the day before.
    fun activeDay(plan: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val minute = now.hour * 60 + now.minute
        val crossesMidnight = plan.sleepMinutes <= plan.wakeMinutes
        return if (crossesMidnight && minute < plan.sleepMinutes) now.toLocalDate().minusDays(1) else now.toLocalDate()
    }

    // When the given day's waking hours start and end, as epoch millis.
    fun awakeWindow(plan: QuitPlan, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = day.atTime(timeOf(plan.wakeMinutes)).atZone(zone).toInstant().toEpochMilli()
        val endDay = if (plan.sleepMinutes <= plan.wakeMinutes) day.plusDays(1) else day
        val end = endDay.atTime(timeOf(plan.sleepMinutes)).atZone(zone).toInstant().toEpochMilli()
        return start to end
    }

    // Today's cigarettes are spread evenly over the waking hours: with 16 allowed between 07:00
    // and 23:00, one opens every hour from 07:00. Unused slots carry over, so after a long gap
    // several may be open at once.
    fun pace(plan: QuitPlan, nowMillis: Long, counts: Map<Long, Int>, zone: ZoneId = ZoneId.systemDefault()): Pace {
        val day = activeDay(plan, nowMillis, zone)
        val limit = limitFor(plan, day, counts, zone)
        val smokedToday = counts[day.toEpochDay()] ?: 0
        if (smokedToday >= limit) return Pace.LimitReached
        val (start, end) = awakeWindow(plan, day, zone)
        val opensAt = start + (end - start) / limit * smokedToday
        return if (nowMillis >= opensAt) Pace.Allowed else Pace.NextAt(opensAt)
    }

    // A day's limit on a gradual plan: the planned weekly step, minus one for every cigarette
    // smoked over the previous day's limit. Days with nothing logged carry no penalty.
    fun limitFor(plan: QuitPlan, day: LocalDate, counts: Map<Long, Int>, zone: ZoneId = ZoneId.systemDefault()): Int {
        if (plan.method != QuitMethod.GRADUAL) return 0
        var current = plan.startDate(zone)
        if (!day.isAfter(current)) return plan.dailyLimit(day)
        var limit = plan.dailyLimit(current)
        while (current.isBefore(day)) {
            val over = max(0, (counts[current.toEpochDay()] ?: 0) - limit)
            current = current.plusDays(1)
            limit = max(0, plan.dailyLimit(current) - over)
        }
        return limit
    }

    // How much lower the day's limit is than planned, because of the day before.
    fun penaltyFor(plan: QuitPlan, day: LocalDate, counts: Map<Long, Int>, zone: ZoneId = ZoneId.systemDefault()): Int =
        plan.dailyLimit(day) - limitFor(plan, day, counts, zone)

    // The last 7 finished days of a gradual plan (fewer if it's newer; today alone on day one).
    fun weekSummary(
        plan: QuitPlan,
        nowMillis: Long,
        log: SmokeLog,
        prices: List<PricePoint> = emptyList(),
        zone: ZoneId = ZoneId.systemDefault()
    ): WeekSummary {
        val pricing = Pricing(plan, prices, log)
        val counts = log.counts
        val today = activeDay(plan, nowMillis, zone)
        val first = maxOf(today.minusDays(7), plan.startDate(zone))
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it.isBefore(today) }.toList()
            .ifEmpty { listOf(today) }
        val smoked = days.sumOf { counts[it.toEpochDay()] ?: 0 }
        val goal = days.sumOf { limitFor(plan, it, counts, zone) }
        val hourly = IntArray(24)
        days.flatMap { log.entries[it.toEpochDay()].orEmpty() }
            .forEach { hourly[Instant.ofEpochMilli(it.atMillis).atZone(zone).hour]++ }
        val spent = days.sumOf { pricing.spentOn(it) }
        // A day still in progress hasn't saved anything yet; only going over its limit counts.
        val inProgress = days.last() == today
        val underTarget = (goal - smoked).let { if (inProgress) minOf(0, it) else it }
        val underTargetMoney = days.sumOf { day ->
            (limitFor(plan, day, counts, zone) - (counts[day.toEpochDay()] ?: 0)) * pricing.averageCostOn(day)
        }.let { if (inProgress) minOf(0.0, it) else it }
        return WeekSummary(
            days = days.size,
            includesToday = days.last() == today,
            averagePerDay = smoked.toDouble() / days.size,
            averageGoal = goal.toDouble() / days.size,
            hourlyAverage = hourly.map { it.toDouble() / days.size },
            underTarget = underTarget,
            spent = spent.takeIf { pricing.known },
            moneyUnderTarget = underTargetMoney.takeIf { pricing.known }
        )
    }

    // What one cigarette costs at the plan's current pack price, or null without a price.
    fun costPerCigarette(plan: QuitPlan): Double? =
        plan.packPrice?.let { price -> price / plan.cigarettesPerPack }

    // The record for a cigarette smoked now, with its cost at today's price.
    fun newEntry(plan: QuitPlan, atMillis: Long, trigger: Trigger? = null): SmokeEntry =
        SmokeEntry(atMillis = atMillis, cost = costPerCigarette(plan), currencyCode = plan.currencyCode, trigger = trigger)

    // Prices for past days: each logged cigarette's recorded cost, and for days without one, the
    // price that applied then (price history). Costs recorded in another currency than the
    // plan's (the user switched) can't be added up, so those are valued at that day's price.
    internal class Pricing(private val plan: QuitPlan, private val prices: List<PricePoint>, private val log: SmokeLog) {
        private val current = costPerCigarette(plan)
        val known: Boolean = current != null

        fun priceOn(day: LocalDate): Double {
            val point = prices.lastOrNull { it.fromDay <= day.toEpochDay() } ?: prices.firstOrNull()
            return point?.takeIf { it.currencyCode == plan.currencyCode }?.cost ?: current ?: 0.0
        }

        fun spentOn(day: LocalDate): Double {
            val entries = log.entries[day.toEpochDay()].orEmpty()
            val untimed = max(0, (log.counts[day.toEpochDay()] ?: 0) - entries.size)
            return entries.sumOf { entry ->
                entry.cost?.takeIf { entry.currencyCode == plan.currencyCode } ?: priceOn(day)
            } + untimed * priceOn(day)
        }

        // What a cigarette cost that day: the average of the logged ones, else the day's price.
        fun averageCostOn(day: LocalDate): Double {
            val smoked = log.counts[day.toEpochDay()] ?: 0
            return if (smoked > 0) spentOn(day) / smoked else priceOn(day)
        }
    }

    // When the next day begins, in the activeDay sense (midnight, or a bedtime after midnight).
    fun nextDayStartMillis(plan: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val next = activeDay(plan, nowMillis, zone).plusDays(1)
        val switchMinute = if (plan.sleepMinutes <= plan.wakeMinutes) plan.sleepMinutes else 0
        return next.atTime(timeOf(switchMinute)).atZone(zone).toInstant().toEpochMilli()
    }

    private fun timeOf(minutes: Int): LocalTime = LocalTime.of(minutes / 60 % 24, minutes % 60)

    // Zero-based week of a gradual plan that the given day falls in.
    fun planWeek(plan: QuitPlan, day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int =
        ((day.toEpochDay() - plan.startDate(zone).toEpochDay()).coerceAtLeast(0) / 7).toInt()

    fun paceWeeks(plan: QuitPlan, zone: ZoneId = ZoneId.systemDefault()): Int =
        ((plan.smokeFreeDate.toEpochDay() - plan.startDate(zone).toEpochDay()) / 7).toInt().coerceAtLeast(1)
}
