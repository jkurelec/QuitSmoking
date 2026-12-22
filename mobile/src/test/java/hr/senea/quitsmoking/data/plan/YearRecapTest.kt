package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class YearRecapTest {

    private val zone = ZoneId.systemDefault()
    private fun at(date: LocalDate, hour: Int, minute: Int = 0) =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    // Cutting down from 20 a day over 12 weeks, from 1 Dec 2026; €5 a pack of 20.
    private val start = LocalDate.of(2026, 12, 1)
    private val gradual = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 5.0,
        currencyCode = "EUR", startedAtMillis = at(start, 8), smokeFreeDate = start.plusWeeks(12)
    )

    // Every day from the start until `until`: 10 cigarettes, one an hour from 8:00.
    private fun tenADay(until: LocalDate): SmokeLog {
        val entries = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(until) }.associate { date ->
            date.toEpochDay() to List(10) { SmokeEntry(at(date, 8 + it), 0.25, "EUR", Trigger.COFFEE) }
        }
        return SmokeLog(entries, entries.mapValues { it.value.size })
    }

    @Test
    fun years_newestFirst_andTheDefaultSkipsABarelyStartedYear() {
        val midJanuary = at(LocalDate.of(2027, 1, 20), 12)
        assertEquals(listOf(2027, 2026), YearRecaps.years(gradual, midJanuary, zone))
        assertEquals(2027, YearRecaps.defaultYear(gradual, midJanuary, zone))
        // On 3 January there are only two finished days of 2027: open last year instead.
        assertEquals(2026, YearRecaps.defaultYear(gradual, at(LocalDate.of(2027, 1, 3), 12), zone))
        // On the first day of the plan nothing has finished yet.
        assertEquals(emptyList<Int>(), YearRecaps.years(gradual, at(start, 12), zone))
        assertNull(YearRecaps.recap(gradual, 2026, at(start, 12), SmokeLog(), zone = zone))
    }

    @Test
    fun cuttingDownYear_addsUpEveryDay() {
        val now = at(LocalDate.of(2027, 1, 20), 12)
        val log = tenADay(LocalDate.of(2027, 1, 20))
        val recap = YearRecaps.recap(gradual, 2026, now, log, zone = zone)!!
        assertTrue(recap.complete)
        assertEquals(start, recap.firstDay)
        assertEquals(LocalDate.of(2026, 12, 31), recap.lastDay)
        assertEquals(31, recap.days)
        assertEquals(310, recap.smoked)
        assertEquals(31 * 10, recap.notSmoked) // 20 a day before, 10 now
        assertEquals(310 * 0.25, recap.spent!!, 1e-9)
        assertEquals(31 * 10 * 0.25, recap.notSpent!!, 1e-9)
        assertEquals(31, recap.cutDownDays)
        assertEquals(0, recap.afterQuitDays)
        // Every cigarette is either on time, early or over, and matches the per-day check.
        assertEquals(310, recap.onTime + recap.early + recap.overLimit)
        val expected = generateSequence(start) { it.plusDays(1) }.take(31)
            .flatMap { PlanStats.timedCigarettes(gradual, it, log, zone) }.toList()
        assertEquals(expected.count { it.early }, recap.early)
        assertEquals(expected.count { it.overLimit }, recap.overLimit)
        assertEquals(listOf(YearMonth.of(2026, 12)), recap.months.map { it.month })
        assertNull(recap.bestMonth) // one month: nothing to compare
        assertEquals(Trigger.COFFEE, recap.topTrigger)

        // The current year runs up to yesterday.
        val thisYear = YearRecaps.recap(gradual, 2027, now, log, zone = zone)!!
        assertFalse(thisYear.complete)
        assertEquals(LocalDate.of(2027, 1, 19), thisYear.lastDay)
        assertEquals(19, thisYear.days)
    }

    @Test
    fun smokeFreeYear_countsSmokeFreeDaysAndSlips() {
        val quitDay = LocalDate.of(2026, 11, 30)
        val quitNow = QuitPlan(
            method = QuitMethod.QUIT_NOW, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 5.0,
            currencyCode = "EUR", startedAtMillis = at(quitDay, 9), smokeFreeDate = quitDay
        )
        val slipDays = listOf(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 24))
        val entries = slipDays.associate { it.toEpochDay() to listOf(SmokeEntry(at(it, 20), 0.25, "EUR")) }
        val cravings = mapOf(LocalDate.of(2026, 12, 5).toEpochDay() to listOf(CravingEntry(at(LocalDate.of(2026, 12, 5), 10), Trigger.STRESS)))
        val log = SmokeLog(entries, entries.mapValues { 1 }, cravings)

        val recap = YearRecaps.recap(quitNow, 2026, at(LocalDate.of(2027, 1, 10), 12), log, zone = zone)!!
        assertEquals(32, recap.days) // 30 Nov to 31 Dec
        assertEquals(0, recap.cutDownDays)
        assertEquals(32, recap.afterQuitDays)
        assertEquals(30, recap.smokeFreeDays)
        assertEquals(2, recap.slips)
        assertEquals(1, recap.resisted)
        assertEquals(Trigger.STRESS, recap.topCravingTrigger)
        assertEquals(0, recap.onTime + recap.early + recap.overLimit) // no timer after quitting
        assertEquals(listOf(1, 29), recap.months.map { it.smokeFreeDays })
        // The quit day counts from 9:00 on: 15/24 of a day, then 31 full days, less the 2 slips.
        assertEquals(Math.round(20 * 15.0 / 24 + 31 * 20 - 2).toInt(), recap.notSmoked)
    }
}
