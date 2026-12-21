package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PlanStatsTest {

    private val zone = ZoneId.systemDefault()
    private val day = 24 * 60 * 60 * 1000L
    private val start = LocalDate.of(2026, 12, 1)
    private val startMillis = start.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun quitNow(perDay: Int = 20, price: Double? = 5.0) = QuitPlan(
        method = QuitMethod.QUIT_NOW, cigarettesPerDay = perDay, cigarettesPerPack = 20,
        packPrice = price, currencyCode = "EUR", startedAtMillis = startMillis, smokeFreeDate = start
    )

    private fun gradual(perDay: Int = 20, weeks: Long = 4) = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = perDay, cigarettesPerPack = 20,
        packPrice = 5.0, currencyCode = "EUR", startedAtMillis = startMillis,
        smokeFreeDate = start.plusWeeks(weeks)
    )

    @Test
    fun quitNow_countsFullDailyAmountProRata() {
        val plan = quitNow()
        assertEquals(30, PlanStats.cigarettesAvoided(plan, startMillis + day + day / 2, emptyMap(), zone))
        assertEquals(0, PlanStats.cigarettesAvoided(plan, startMillis, emptyMap(), zone))
    }

    @Test
    fun quitNow_moneyNotSpentAtPackPrice() {
        val savings = PlanStats.savings(quitNow(), startMillis + day + day / 2, SmokeLog(), zone = zone)
        assertEquals(7.5, savings.moneyNotSpent!!, 1e-9) // 30 cigarettes × 0.25
        assertNull(savings.planMoney)
        assertNull(PlanStats.savings(quitNow(price = null), startMillis + day, SmokeLog(), zone = zone).moneyNotSpent)
    }

    @Test
    fun savings_trackedAgainstPlanAndAgainstOldHabit() {
        // 20 a day before; 0.25 a cigarette on day 1, 0.40 from day 2 (price history).
        val plan = gradual().copy(packPrice = 8.0)
        val d1 = start; val d2 = start.plusDays(1); val d3 = start.plusDays(2)
        val prices = listOf(PricePoint(d1.toEpochDay(), 0.25, "EUR"), PricePoint(d2.toEpochDay(), 0.40, "EUR"))
        val log = SmokeLog(
            entries = mapOf(d1.toEpochDay() to List(3) { SmokeEntry(at(d1, 9 + it), 0.25, "EUR") }),
            counts = mapOf(d1.toEpochDay() to 3, d3.toEpochDay() to 18) // day 2 not logged; today 2 over
        )
        val savings = PlanStats.savings(plan, at(d3, 20), log, prices, zone)
        // Old habit: day 1 20×0.25 − 0.75 spent; day 2 assumed at its limit: (20 − 16) × 0.40. Today waits.
        assertEquals(5.85, savings.moneyNotSpent!!, 1e-9)
        assertEquals(21, savings.cigarettesNotSmoked)
        // Plan: day 1 13 under at 0.25; day 2 on plan; today already 2 over at 0.40.
        assertEquals(11, savings.planCigarettes)
        assertEquals(3.25 - 0.8, savings.planMoney!!, 1e-9)
        // Spent: day 1's recorded costs, today's untimed ones at today's price.
        assertEquals(0.75 + 7.2, savings.spent!!, 1e-9)
    }

    @Test
    fun gradual_isNotSmokeFreeUntilTargetDay() {
        val plan = gradual()
        assertNull(PlanStats.smokeFreeSinceMillis(plan, startMillis + 10 * day, zone))
        val target = plan.smokeFreeDate.atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(target, PlanStats.smokeFreeSinceMillis(plan, target + 1, zone))
    }

    @Test
    fun gradual_usesLogsAndAssumesLimitForUnloggedDays() {
        val plan = gradual() // week 1 limit: ceil(20 * 4 / 5) = 16
        // Two full days over: day 1 logged 10 (avoided 10), day 2 unlogged → limit 16 (avoided 4).
        val logs = mapOf(start.toEpochDay() to 10)
        assertEquals(14, PlanStats.cigarettesAvoided(plan, startMillis + 2 * day + 1000, logs, zone))
        // Today (day 3) isn't counted while it's still going.
        assertEquals(14, PlanStats.cigarettesAvoided(plan, startMillis + 2 * day + day / 2, logs + (start.plusDays(2).toEpochDay() to 0), zone))
    }

    @Test
    fun gradual_smokingMoreThanBeforeCountsAgainstSavings() {
        val logs = mapOf(start.toEpochDay() to 40)
        assertEquals(-20, PlanStats.cigarettesAvoided(gradual(), startMillis + day + 1000, logs, zone))
    }

    @Test
    fun milestone_progressBetweenMilestones() {
        val m = PlanStats.milestone(2 * day) // between 1 and 3 days: halfway
        assertEquals(3, m.nextDays)
        assertEquals(0.5f, m.progress, 1e-4f)
        assertEquals(day, m.remaining.toMillis())
        assertEquals(1, PlanStats.milestone(0).nextDays)
        assertNull(PlanStats.milestone(400 * day).nextDays)
    }

    @Test
    fun weekSummary_dayInProgressOnlyCountsGoingOver() {
        val plan = gradual() // 16 a day, plan started today
        val under = PlanStats.weekSummary(plan, at(start, 12), SmokeLog(counts = mapOf(start.toEpochDay() to 2)), zone = zone)
        assertEquals(true, under.includesToday)
        assertEquals(0, under.underTarget)
        assertEquals(0.0, under.moneyUnderTarget!!, 1e-9)
        val over = PlanStats.weekSummary(plan, at(start, 22), SmokeLog(counts = mapOf(start.toEpochDay() to 18)), zone = zone)
        assertEquals(-2, over.underTarget)
        assertEquals(-0.5, over.moneyUnderTarget!!, 1e-9)
    }

    @Test
    fun planWeek_andPace() {
        val plan = gradual(weeks = 6)
        assertEquals(6, PlanStats.paceWeeks(plan, zone))
        assertEquals(0, PlanStats.planWeek(plan, start.plusDays(6), zone))
        assertEquals(1, PlanStats.planWeek(plan, start.plusDays(7), zone))
    }

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun pace_spreadsCigarettesOverWakingHours() {
        val plan = gradual() // week 1: 16 a day, awake 07:00–23:00 → one per hour from 07:00
        assertEquals(Pace.NextAt(at(start, 7)), PlanStats.pace(plan, at(start, 6), mapOf(start.toEpochDay() to 0), zone))
        assertEquals(Pace.Allowed, PlanStats.pace(plan, at(start, 7), mapOf(start.toEpochDay() to 0), zone))
        assertEquals(Pace.NextAt(at(start, 8)), PlanStats.pace(plan, at(start, 7, 30), mapOf(start.toEpochDay() to 1), zone))
        // Unused slots carry over: at 12:00 with 2 smoked, the third (09:00) is long open.
        assertEquals(Pace.Allowed, PlanStats.pace(plan, at(start, 12), mapOf(start.toEpochDay() to 2), zone))
        assertEquals(Pace.LimitReached, PlanStats.pace(plan, at(start, 22), mapOf(start.toEpochDay() to 16), zone))
    }

    @Test
    fun pace_bedtimeAfterMidnightBelongsToPreviousDay() {
        val plan = gradual().copy(wakeMinutes = 9 * 60, sleepMinutes = 60) // awake 09:00–01:00
        val night = at(start.plusDays(1), 0, 30)
        assertEquals(start, PlanStats.activeDay(plan, night, zone))
        assertEquals(start.plusDays(1), PlanStats.activeDay(plan, at(start.plusDays(1), 2), zone))
        assertEquals(at(start.plusDays(1), 1), PlanStats.nextDayStartMillis(plan, night, zone))
        // 16 in 16 h from 09:00: the 16th slot opens at 00:00, still allowed at 00:30.
        assertEquals(Pace.Allowed, PlanStats.pace(plan, night, mapOf(start.toEpochDay() to 15), zone))
    }

    @Test
    fun pace_nextDayStartsAtMidnightForNormalBedtime() {
        assertEquals(at(start.plusDays(1), 0), PlanStats.nextDayStartMillis(gradual(), at(start, 15), zone))
    }

    @Test
    fun limit_dropsByOneForEachCigaretteOverYesterday() {
        val plan = gradual() // 16 a day in week 1
        val counts = mapOf(start.toEpochDay() to 19) // 3 over
        assertEquals(13, PlanStats.limitFor(plan, start.plusDays(1), counts, zone))
        assertEquals(3, PlanStats.penaltyFor(plan, start.plusDays(1), counts, zone))
        // Only the next day: the day after is back to 16 if day 2 kept to its (lowered) limit.
        assertEquals(16, PlanStats.limitFor(plan, start.plusDays(2), counts + (start.plusDays(1).toEpochDay() to 13), zone))
        // Going over the lowered limit counts against that lowered limit.
        assertEquals(14, PlanStats.limitFor(plan, start.plusDays(2), counts + (start.plusDays(1).toEpochDay() to 15), zone))
        // The timer uses the lowered limit.
        assertEquals(Pace.LimitReached, PlanStats.pace(plan, at(start.plusDays(1), 20), counts + (start.plusDays(1).toEpochDay() to 13), zone))
    }

    @Test
    fun weekSummary_averagesFinishedDaysAndHours() {
        val plan = gradual() // 16 a day
        val d1 = start; val d2 = start.plusDays(1)
        // Day 1 at the old price (0.25 a cigarette), day 2 after a price rise (0.40).
        val entries = mapOf(
            d1.toEpochDay() to listOf(at(d1, 8), at(d1, 8, 30), at(d1, 13)).map { SmokeEntry(it, 0.25, "EUR") },
            d2.toEpochDay() to listOf(SmokeEntry(at(d2, 8, 10), 0.40, "EUR"))
        )
        val counts = mapOf(d1.toEpochDay() to 3, d2.toEpochDay() to 1)
        val week = PlanStats.weekSummary(plan, at(start.plusDays(2), 12), SmokeLog(entries, counts), zone = zone)
        assertEquals(2, week.days)
        assertEquals(2.0, week.averagePerDay, 1e-9)
        assertEquals(16.0, week.averageGoal, 1e-9)
        assertEquals(1.5, week.hourlyAverage[8], 1e-9)
        assertEquals(0.5, week.hourlyAverage[13], 1e-9)
        assertEquals(28, week.underTarget)
        assertEquals(TargetStatus.BELOW, week.status)
        // Spending comes from the recorded costs, not today's price.
        assertEquals(1.15, week.spent!!, 1e-9)
        // Under target, valued at what each day's cigarettes cost: 13 × 0.25 + 15 × 0.40.
        assertEquals(9.25, week.moneyUnderTarget!!, 1e-9)
        assertEquals(0.25, PlanStats.costPerCigarette(plan)!!, 1e-9)
    }

    @Test
    fun timedCigarettes_flagEarlyAndOverLimit() {
        val plan = gradual(perDay = 4, weeks = 1) // week 1: 2 a day, awake 07:00–23:00 → slots 07:00, 15:00
        val entries = listOf(at(start, 8), at(start, 12), at(start, 16)).map { SmokeEntry(it, null, null) }
        val log = SmokeLog(mapOf(start.toEpochDay() to entries), mapOf(start.toEpochDay() to 3))
        val timed = PlanStats.timedCigarettes(plan, start, log, zone)
        assertEquals(listOf(true, false, false), timed.map { it.onTime })
        assertEquals(true, timed[1].early)     // 12:00, before the 15:00 slot
        assertEquals(true, timed[2].overLimit) // third of two
    }

    @Test
    fun planTab_leavesTodayOut() {
        val plan = gradual(perDay = 20, weeks = 4)
        val d1 = start.plusDays(1)
        val today = start.plusDays(2)
        val counts = mapOf(start.toEpochDay() to 10, d1.toEpochDay() to 12, today.toEpochDay() to 30)
        val log = SmokeLog(counts = counts)
        val now = at(today, 20)

        assertEquals(listOf(start, d1), PlanStats.planDays(plan, now, counts, zone = zone).map { it.day })
        val totals = PlanStats.planTotals(plan, now, counts, zone)
        assertEquals(22, totals.totalSmoked)
        assertEquals(2, totals.days)

        // 0.25 a cigarette: spent 22 × 0.25; saved = 2 days × 20 × 0.25 − spent.
        val finished = PlanStats.savings(plan, now, log, zone = zone, excludeToday = true)
        assertEquals(5.5, finished.spent!!, 1e-9)
        assertEquals(4.5, finished.moneyNotSpent!!, 1e-9)
        val limits = listOf(start, d1).sumOf { PlanStats.limitFor(plan, it, counts, zone) }
        assertEquals((limits - 22) * 0.25, finished.planMoney!!, 1e-9)
        // With today, its cigarettes over the limit count against the plan straight away.
        val withToday = PlanStats.savings(plan, now, log, zone = zone)
        val over = 30 - PlanStats.limitFor(plan, today, counts, zone)
        assertEquals(finished.planMoney!! - over * 0.25, withToday.planMoney!!, 1e-9)
    }
}
