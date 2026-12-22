package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SmokeFreeTest {

    private val zone = ZoneId.systemDefault()
    private val quitDay = LocalDate.of(2026, 11, 30) // a Monday
    private val quitMillis = at(quitDay, 9)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    // Stopped on quitDay at 09:00; used to smoke 20 a day at €5 a pack of 20 (€0.25 each).
    private val quitNow = QuitPlan(
        method = QuitMethod.QUIT_NOW, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 5.0,
        currencyCode = "EUR", startedAtMillis = quitMillis, smokeFreeDate = quitDay
    )

    private fun logOf(vararg slips: Long): SmokeLog {
        val entries = slips.toList().groupBy { PlanStats.activeDay(quitNow, it, zone).toEpochDay() }
            .mapValues { (_, times) -> times.map { SmokeEntry(it, 0.25, "EUR") } }
        return SmokeLog(entries, entries.mapValues { it.value.size })
    }

    @Test
    fun noSlips_isClean() {
        val now = at(quitDay.plusDays(10), 12)
        val status = SmokeFree.status(quitNow, now, SmokeLog(), zone)!!
        assertEquals(CleanState.CLEAN, status.state)
        assertEquals(0, status.slips)
        assertEquals(quitMillis, status.cleanSinceMillis)
        assertNull(status.lastSlipMillis)
    }

    @Test
    fun oneSlip_isRecordedButKeepsTheQuitDay() {
        val slip = at(quitDay.plusDays(5), 20)
        val now = at(quitDay.plusDays(10), 12)
        val status = SmokeFree.status(quitNow, now, logOf(slip), zone)!!
        assertEquals(CleanState.SLIPPED, status.state)
        assertEquals(1, status.slips)
        assertEquals(1, status.slipDays)
        assertEquals(slip, status.cleanSinceMillis)
        assertEquals(quitMillis, status.quitMillis)
        // The first hours restart with the slip; the longer-term benefits keep counting from the quit.
        assertEquals(slip, SmokeFree.healthStartMillis(status, HealthMilestone.MINUTES_20))
        assertEquals(slip, SmokeFree.healthStartMillis(status, HealthMilestone.HOURS_12))
        assertEquals(quitMillis, SmokeFree.healthStartMillis(status, HealthMilestone.WEEKS_12))
    }

    @Test
    fun oldSlip_isCleanAgain() {
        val slip = at(quitDay.plusDays(1), 20)
        val now = at(quitDay.plusDays(1 + SmokeFree.RECENT_SLIP_DAYS.toLong() + 1), 12)
        val status = SmokeFree.status(quitNow, now, logOf(slip), zone)!!
        assertEquals(CleanState.CLEAN, status.state)
        assertEquals(1, status.slips)
    }

    @Test
    fun slipsOnThreeDaysOfAWeek_areAWarning() {
        val today = quitDay.plusDays(20)
        val log = logOf(at(today.minusDays(5), 18), at(today.minusDays(3), 18), at(today, 10), at(today, 11))
        val status = SmokeFree.status(quitNow, at(today, 15), log, zone)!!
        assertEquals(CleanState.AT_RISK, status.state)
        assertEquals(3, status.smokingDaysLastWeek)
        assertEquals(4, status.slips)
        assertEquals(1, status.smokingDaysInARow)
    }

    @Test
    fun smokingEveryDayForAWeek_isSmokingAgain() {
        val today = quitDay.plusDays(30)
        // Yesterday and the 6 days before; today hasn't had one yet.
        val slips = (1L..7L).map { at(today.minusDays(it), 18) }.toLongArray()
        val status = SmokeFree.status(quitNow, at(today, 9, 30), logOf(*slips), zone)!!
        assertEquals(CleanState.SMOKING_AGAIN, status.state)
        assertEquals(7, status.smokingDaysInARow)
        // Every benefit counts from the last cigarette then.
        assertEquals(at(today.minusDays(1), 18), SmokeFree.healthStartMillis(status, HealthMilestone.YEAR_1))
    }

    @Test
    fun cuttingDown_hasNoStatus_andItsCigarettesArentSlips() {
        val start = quitDay
        val gradual = QuitPlan(
            method = QuitMethod.GRADUAL, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 5.0,
            currencyCode = "EUR", startedAtMillis = at(start, 8), smokeFreeDate = start.plusWeeks(2)
        )
        val log = SmokeLog(
            entries = mapOf(start.plusDays(13).toEpochDay() to listOf(SmokeEntry(at(start.plusDays(13), 12), 0.25, "EUR"))),
            counts = mapOf(start.plusDays(13).toEpochDay() to 1)
        )
        assertNull(SmokeFree.status(gradual, at(start.plusDays(13), 15), log, zone))
        val status = SmokeFree.status(gradual, at(start.plusDays(16), 15), log, zone)
        assertNotNull(status)
        assertEquals(0, status!!.slips)
        assertEquals(CleanState.CLEAN, status.state)
    }

    @Test
    fun savings_subtractSlips() {
        val now = at(quitDay.plusDays(10), 9) // exactly 10 days after quitting
        val clean = PlanStats.savings(quitNow, now, SmokeLog(), zone = zone)
        assertEquals(200, clean.cigarettesNotSmoked)
        assertEquals(50.0, clean.moneyNotSpent!!, 0.01)

        val slipped = PlanStats.savings(quitNow, now, logOf(at(quitDay.plusDays(3), 20)), zone = zone)
        assertEquals(199, slipped.cigarettesNotSmoked)
        assertEquals(49.75, slipped.moneyNotSpent!!, 0.01)
        assertEquals(0.25, slipped.spent!!, 0.001)
    }

    @Test
    fun streaks_bestIncludesTheStretchBeforeASlip() {
        val slip = at(quitDay.plusDays(12), 9)
        val now = at(quitDay.plusDays(15), 9)
        val streaks = Insights.streaks(quitNow, now, logOf(slip), zone)
        assertTrue(streaks.smokeFree)
        assertEquals(3, streaks.current)
        assertEquals(12, streaks.best)
    }

    @Test
    fun healthMilestones_followTheSlipRules() {
        val slip = at(quitDay.plusDays(30), 12)
        val now = slip + 10 * 60_000L // 10 minutes after the slip
        val log = logOf(slip)
        val reached = Insights.reachedMilestones(quitNow, now, log, zone = zone).filterIsInstance<ReachedMilestone.Health>()
        // 12 weeks isn't due yet, 20 minutes was reset by the slip.
        assertTrue(reached.none { it.milestone == HealthMilestone.MINUTES_20 })
        assertEquals(slip + 20 * 60_000L, Insights.nextHealthMilestoneMillis(quitNow, now, log, zone))
    }

    @Test
    fun recap_ofASmokeFreeWeek() {
        // The week of Dec 7–13 with one slip and two cravings resisted.
        val slip = at(LocalDate.of(2026, 12, 9), 20)
        val log = logOf(slip).copy(
            cravings = mapOf(
                LocalDate.of(2026, 12, 8).toEpochDay() to listOf(CravingEntry(at(LocalDate.of(2026, 12, 8), 10), Trigger.COFFEE)),
                LocalDate.of(2026, 12, 10).toEpochDay() to listOf(CravingEntry(at(LocalDate.of(2026, 12, 10), 10), Trigger.COFFEE))
            )
        )
        val recap = Insights.lastWeekRecap(quitNow, at(LocalDate.of(2026, 12, 15), 12), log, zone = zone)!!
        assertNull(recap.limitTotal)
        assertEquals(7, recap.days)
        assertEquals(6, recap.smokeFreeDays)
        assertEquals(1, recap.slips)
        assertEquals(2, recap.resisted)
        assertEquals(Trigger.COFFEE, recap.topCravingTrigger)
    }
}
