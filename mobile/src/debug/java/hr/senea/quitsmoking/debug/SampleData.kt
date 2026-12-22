package hr.senea.quitsmoking.debug

import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.random.Random

// Sample history for trying the app out: the user's own plan settings, moved back DAYS_BACK days,
// with believable cigarettes on each day so far.
//  - Most days under or at the limit, some over (so penalties show up), some cigarettes early.
//  - Times cluster after waking, around lunch and in the evening.
//  - The pack price was 10% lower for the first PRICE_CHANGE_DAY days (price history).
object SampleData {
    const val DAYS_BACK = 24L
    private const val PRICE_CHANGE_DAY = 10L
    private const val MIN_WEEKS = 8

    data class Result(
        val plan: QuitPlan,
        val prices: List<PricePoint>,
        val entries: Map<Long, List<SmokeEntry>>,
        val cravings: Map<Long, List<CravingEntry>> = emptyMap()
    )

    fun build(current: QuitPlan, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Result {
        val random = Random(42)
        val today = LocalDate.now(zone)
        val start = today.minusDays(DAYS_BACK)

        if (current.method == QuitMethod.QUIT_NOW) {
            val quitAt = start.atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
            val plan = current.copy(startedAtMillis = quitAt, smokeFreeDate = start)
            return Result(plan, pricesFor(plan, start), emptyMap())
        }

        val weeks = maxOf(PlanStats.paceWeeks(current, zone), MIN_WEEKS).toLong()
        val plan = current.copy(
            startedAtMillis = start.atTime(timeOf(current.wakeMinutes)).atZone(zone).toInstant().toEpochMilli(),
            smokeFreeDate = start.plusWeeks(weeks)
        )
        val prices = pricesFor(plan, start)
        val counts = mutableMapOf<Long, Int>()
        val entries = mutableMapOf<Long, List<SmokeEntry>>()
        val cravings = mutableMapOf<Long, List<CravingEntry>>()

        var day = start
        while (!day.isAfter(today)) {
            val limit = PlanStats.limitFor(plan, day, counts, zone)
            val roll = random.nextDouble()
            val target = when {
                roll < 0.55 -> limit - random.nextInt(0, 4)
                roll < 0.80 -> limit
                else -> limit + random.nextInt(1, 4)
            }.coerceAtLeast(0)
            val cost = prices.lastOrNull { it.fromDay <= day.toEpochDay() }?.cost
            val times = timesFor(plan, day, target, random, zone).filter { it <= nowMillis }
            if (times.isNotEmpty() || day.isBefore(today)) {
                entries[day.toEpochDay()] = times.map { SmokeEntry(it, cost, plan.currencyCode, triggerAt(it, random, zone)) }
                counts[day.toEpochDay()] = times.size
            }
            // A few resisted cravings, more as the plan goes on.
            val resisted = timesFor(plan, day, random.nextInt(0, 2 + (day.toEpochDay() - start.toEpochDay()).toInt() / 6), random, zone)
                .filter { it <= nowMillis }
            if (resisted.isNotEmpty()) cravings[day.toEpochDay()] = resisted.map { CravingEntry(it, triggerAt(it, random, zone)) }
            day = day.plusDays(1)
        }
        return Result(plan, prices, entries, cravings)
    }

    // Most get a trigger that fits the time of day; some none.
    private fun triggerAt(millis: Long, random: Random, zone: ZoneId): Trigger? {
        if (random.nextInt(10) < 2) return null
        val hour = java.time.Instant.ofEpochMilli(millis).atZone(zone).hour
        val likely = when (hour) {
            in 5..9 -> listOf(Trigger.COFFEE, Trigger.COFFEE, Trigger.DRIVING)
            in 10..11, in 15..16 -> listOf(Trigger.BREAK, Trigger.COFFEE, Trigger.STRESS)
            in 12..14 -> listOf(Trigger.MEAL, Trigger.MEAL, Trigger.BREAK)
            in 17..19 -> listOf(Trigger.STRESS, Trigger.DRIVING, Trigger.MEAL)
            else -> listOf(Trigger.SOCIAL, Trigger.ALCOHOL, Trigger.BOREDOM)
        }
        return likely[random.nextInt(likely.size)]
    }

    private fun pricesFor(plan: QuitPlan, start: LocalDate): List<PricePoint> {
        val cost = PlanStats.costPerCigarette(plan) ?: return listOf(PricePoint(start.toEpochDay(), null, plan.currencyCode))
        return listOf(
            PricePoint(start.toEpochDay(), (cost * 0.9 * 10_000).roundToInt() / 10_000.0, plan.currencyCode),
            PricePoint(start.plusDays(PRICE_CHANGE_DAY).toEpochDay(), cost, plan.currencyCode)
        )
    }

    // `count` times within the day's waking hours: one soon after waking, the rest spread over
    // the day with extra weight around lunch and the evening, and some jitter either way.
    private fun timesFor(plan: QuitPlan, day: LocalDate, count: Int, random: Random, zone: ZoneId): List<Long> {
        if (count == 0) return emptyList()
        val (start, end) = PlanStats.awakeWindow(plan, day, zone)
        val span = end - start
        val minute = 60_000L
        val result = mutableListOf(start + random.nextLong(5, 25) * minute)
        repeat(count - 1) {
            val u = when (random.nextInt(10)) {
                0, 1 -> 0.30 + random.nextDouble() * 0.10 // lunch
                2, 3 -> 0.65 + random.nextDouble() * 0.15 // evening
                else -> random.nextDouble()
            }
            result += start + (u * span).toLong()
        }
        return result.map { it.coerceIn(start, end - minute) }.sorted()
    }

    private fun timeOf(minutes: Int) = java.time.LocalTime.of(minutes / 60 % 24, minutes % 60)
}
