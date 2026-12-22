package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PlanCalendarTest {

    private val zone = ZoneId.systemDefault()
    private val start = LocalDate.of(2026, 11, 30)

    private fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun logOf(counts: Map<LocalDate, Int>): SmokeLog {
        val entries = counts.map { (day, n) -> day.toEpochDay() to (0 until n).map { SmokeEntry(at(day, 8 + it % 14), 0.25, "EUR") } }.toMap()
        return SmokeLog(entries, entries.mapValues { it.value.size })
    }

    private val gradual = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 5.0,
        currencyCode = "EUR", startedAtMillis = at(start, 8), smokeFreeDate = start.plusWeeks(4) // 16, 12, 8, 4
    )

    @Test
    fun cuttingDown_marksEachDayAgainstItsLimit() {
        val log = logOf(mapOf(start to 10, start.plusDays(1) to 20, start.plusDays(3) to 2))
        val days = PlanCalendar.days(gradual, at(start.plusDays(3), 12), log, zone)
        assertEquals(4, days.size)
        assertEquals(DayMark.WITHIN_LIMIT, days[0].mark)
        assertEquals(16, days[0].limit)
        assertEquals(DayMark.OVER_LIMIT, days[1].mark)
        // Nothing recorded counts as nothing smoked.
        assertEquals(DayMark.WITHIN_LIMIT, days[2].mark)
        assertEquals(0, days[2].smoked)
        assertTrue(days[3].isToday)
        assertTrue(days.dropLast(1).none { it.isToday })
    }

    @Test
    fun afterQuitting_daysAreSmokeFreeOrSlips() {
        val quitDay = start.plusWeeks(4)
        val log = logOf(mapOf(start to 15, quitDay.plusDays(2) to 1))
        val days = PlanCalendar.days(gradual, at(quitDay.plusDays(4), 12), log, zone)
        assertEquals(DayMark.WITHIN_LIMIT, days.first().mark)
        val after = days.filter { !it.day.isBefore(quitDay) }
        assertEquals(5, after.size)
        assertTrue(after.all { it.limit == null })
        assertEquals(listOf(DayMark.SMOKE_FREE, DayMark.SMOKE_FREE, DayMark.SLIP, DayMark.SMOKE_FREE, DayMark.SMOKE_FREE), after.map { it.mark })
        assertEquals(1, after[2].smoked)
    }

    @Test
    fun quitNow_startsOnTheQuitDay() {
        val plan = gradual.copy(method = QuitMethod.QUIT_NOW, smokeFreeDate = start)
        val days = PlanCalendar.days(plan, at(start.plusDays(2), 12), SmokeLog(), zone)
        assertEquals(listOf(start, start.plusDays(1), start.plusDays(2)), days.map { it.day })
        assertTrue(days.all { it.mark == DayMark.SMOKE_FREE })
        assertNull(days.first().limit)
    }
}
