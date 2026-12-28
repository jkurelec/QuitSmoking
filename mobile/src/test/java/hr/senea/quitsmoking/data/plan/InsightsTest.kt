package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class InsightsTest {

    private val zone = ZoneId.systemDefault()
    private val start = LocalDate.of(2026, 11, 30) // a Monday
    private val startMillis = start.atStartOfDay(zone).toInstant().toEpochMilli()

    private fun gradual(perDay: Int = 20, weeks: Long = 4, price: Double? = 5.0) = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = perDay, cigarettesPerPack = 20,
        packPrice = price, currencyCode = "EUR", startedAtMillis = startMillis,
        smokeFreeDate = start.plusWeeks(weeks)
    )

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    // Builds a log from per-day counts, spreading each day's cigarettes from 08:00 hourly.
    private fun logOf(counts: Map<LocalDate, Int>, trigger: Trigger? = null): SmokeLog {
        val entries = counts.map { (day, n) ->
            day.toEpochDay() to (0 until n).map { SmokeEntry(at(day, 8 + it % 14), 0.25, "EUR", trigger) }
        }.toMap()
        return SmokeLog(entries, entries.mapValues { it.value.size })
    }

    @Test
    fun triggers_areOfferedMostUsedFirst() {
        assertEquals(Trigger.entries.toList(), Insights.triggersForSmoking(SmokeLog()))

        fun smoked(day: LocalDate, vararg triggers: Trigger?) =
            day.toEpochDay() to triggers.mapIndexed { i, t -> SmokeEntry(at(day, 8 + i), 0.25, "EUR", t) }
        val log = SmokeLog(
            entries = mapOf(
                smoked(start, Trigger.DRIVING, Trigger.STRESS, null, null, null),
                smoked(start.plusDays(1), Trigger.DRIVING, Trigger.DRIVING, Trigger.STRESS, Trigger.OTHER)
            ),
            cravings = mapOf(start.toEpochDay() to listOf(CravingEntry(at(start, 10), Trigger.SOCIAL)))
        )
        // Across all days; untagged ones don't count, and unused ones keep their usual order.
        assertEquals(
            listOf(Trigger.DRIVING, Trigger.STRESS, Trigger.OTHER, Trigger.COFFEE, Trigger.MEAL, Trigger.BREAK, Trigger.SOCIAL, Trigger.ALCOHOL, Trigger.BOREDOM),
            Insights.triggersForSmoking(log)
        )
        // Cravings go by past cravings first, then by cigarettes.
        assertEquals(listOf(Trigger.SOCIAL, Trigger.DRIVING, Trigger.STRESS), Insights.triggersForCraving(log).take(3))
    }

    @Test
    fun paceChange_keepsPastLimitsAndStepsDownFromToday() {
        val plan = gradual(perDay = 20, weeks = 4) // 16, 12, 8, 4
        val today = start.plusDays(10) // week 2: 12
        val slower = plan.withPaceChange(today, weeks = 2)

        assertEquals(start.plusWeeks(6), slower.smokeFreeDate)
        // Earlier days keep the original schedule.
        assertEquals(16, slower.dailyLimit(start))
        assertEquals(12, slower.dailyLimit(start.plusDays(9)))
        // From today: from 12 down to 0 over the 32 days to the new target (5 weekly steps).
        assertEquals(12, slower.dailyLimit(today))
        assertTrue(slower.dailyLimit(today.plusWeeks(1)) in 9..10)
        assertEquals(0, slower.dailyLimit(slower.smokeFreeDate))
        // The step-down never rises above where it started.
        assertTrue((0..31).all { slower.dailyLimit(today.plusDays(it.toLong())) <= 12 })

        // A second change keeps the first change's stretch as it was.
        val again = slower.withPaceChange(today.plusWeeks(2), weeks = -1)
        assertEquals(slower.dailyLimit(today.plusWeeks(1)), again.dailyLimit(today.plusWeeks(1)))
        assertEquals(start.plusWeeks(5), again.smokeFreeDate)

        // Saved and read back.
        assertEquals(again.paceChanges, QuitPlan.decodePaceChanges(QuitPlan.encodePaceChanges(again.paceChanges)))
    }

    @Test
    fun streaks_countDaysWithinLimitAndResetWhenTodayGoesOver() {
        val plan = gradual(perDay = 20, weeks = 4) // 16 a day in week 1
        val counts = mapOf(start to 10, start.plusDays(1) to 20, start.plusDays(2) to 12, start.plusDays(3) to 16)
        val now = at(start.plusDays(4), 12)
        val streaks = Insights.streaks(plan, now, logOf(counts), zone)
        assertEquals(2, streaks.current)
        assertEquals(2, streaks.best)

        val overToday = logOf(counts + (start.plusDays(4) to 17))
        // Day 1 over 16 also lowers later limits (penalty), so use a generous check: today is over.
        assertEquals(0, Insights.streaks(plan, now, overToday, zone).current)
    }

    @Test
    fun triggers_groupSmokedAndResisted() {
        val day = start.plusDays(1)
        val log = SmokeLog(
            entries = mapOf(
                day.toEpochDay() to listOf(
                    SmokeEntry(at(day, 8), 0.25, "EUR", Trigger.COFFEE),
                    SmokeEntry(at(day, 8, 30), 0.25, "EUR", Trigger.COFFEE),
                    SmokeEntry(at(day, 13), 0.25, "EUR", Trigger.MEAL),
                    SmokeEntry(at(day, 20), 0.25, "EUR", null)
                )
            ),
            counts = mapOf(day.toEpochDay() to 4),
            cravings = mapOf(day.toEpochDay() to listOf(CravingEntry(at(day, 9), Trigger.COFFEE), CravingEntry(at(day, 22))))
        )
        val summary = Insights.triggers(log, start, start.plusDays(6), zone)
        assertEquals(Trigger.COFFEE, summary.stats.first().trigger)
        assertEquals(2, summary.stats.first().smoked)
        assertEquals(1, summary.stats.first().resisted)
        assertEquals(8, summary.stats.first().peakHour)
        assertEquals(1, summary.untaggedSmoked)
        assertEquals(2, summary.resisted)
    }

    @Test
    fun lastWeekRecap_summarisesMondayToSunday() {
        val plan = gradual(perDay = 20, weeks = 4) // 16 a day in week 1, 12 in week 2
        val counts = (0L..6L).associate { start.plusDays(it) to if (it == 3L) 18 else 12 }
        val now = at(start.plusDays(8), 10) // Tuesday of week 2
        val recap = Insights.lastWeekRecap(plan, now, logOf(counts, Trigger.STRESS), zone = zone)!!

        assertEquals(start, recap.weekStart)
        assertEquals(7, recap.days)
        assertEquals(6 * 12 + 18, recap.smoked)
        // Thursday's 18 is over 16, and lowers Friday's limit to 15 (still within at 12).
        assertEquals(6, recap.daysWithinLimit)
        assertEquals(Trigger.STRESS, recap.topTrigger)
        assertNull(recap.previousAverage)
        // Spent 90 × 0.25; not spent = 7 × 20 × 0.25 − spent.
        assertEquals(22.5, recap.spent!!, 1e-9)
        assertEquals(35.0 - 22.5, recap.notSpent!!, 1e-9)

        // A plan that started this week has no recap yet.
        assertNull(Insights.lastWeekRecap(plan, at(start.plusDays(2), 10), SmokeLog(), zone = zone))
    }

    @Test
    fun paceSuggestion_slowDownWhenOftenOverAndSpeedUpWhenComfortable() {
        val plan = gradual(perDay = 20, weeks = 6) // 18 a day in week 1
        val now = at(start.plusDays(7), 10)
        val over = (0L..6L).associate { start.plusDays(it) to if (it < 5) 25 else 10 }
        assertTrue(Insights.paceSuggestion(plan, now, logOf(over).counts, zone) is PaceSuggestion.SlowDown)

        val comfortable = (0L..6L).associate { start.plusDays(it) to 5 }
        assertTrue(Insights.paceSuggestion(plan, now, logOf(comfortable).counts, zone) is PaceSuggestion.SpeedUp)

        val normal = (0L..6L).associate { start.plusDays(it) to 17 }
        assertNull(Insights.paceSuggestion(plan, now, logOf(normal).counts, zone))
    }

    @Test
    fun milestones_moneyAndResistedAreReached() {
        val plan = gradual(perDay = 20, weeks = 4)
        // 7 days at 10 a day: 7 × 10 × 0.25 = 17.5 not spent.
        val counts = (0L..6L).associate { start.plusDays(it) to 10 }
        val log = logOf(counts).copy(cravings = mapOf(start.toEpochDay() to List(10) { CravingEntry(at(start, 9)) }))
        val ids = Insights.reachedMilestones(plan, at(start.plusDays(7), 10), log, zone = zone).map { it.id }
        assertTrue("money_10" in ids)
        assertTrue("money_25" !in ids)
        assertTrue("resisted_10" in ids)
        assertTrue(ids.any { it.startsWith("streak_") && it.endsWith("_7") })
        assertTrue(ids.none { it.startsWith("health_") })
    }
}
