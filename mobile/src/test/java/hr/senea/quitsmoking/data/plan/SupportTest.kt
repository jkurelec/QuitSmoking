package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.NrtEntry
import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.log.SmokeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

class SupportTest {

    @Test
    fun cravingWait_countsDownThenAsks() {
        val start = 1_000_000L
        assertEquals(CravingWait.State.None, CravingWait.state(0L, start))
        assertEquals(CravingWait.State.Waiting(CravingWait.MILLIS), CravingWait.state(start, start))
        assertEquals(CravingWait.State.Waiting(60_000L), CravingWait.state(start, start + CravingWait.MILLIS - 60_000L))
        assertEquals(CravingWait.State.Done, CravingWait.state(start, start + CravingWait.MILLIS))
        // Forgotten after a while.
        assertEquals(CravingWait.State.None, CravingWait.state(start, start + CravingWait.FORGET_AFTER_MILLIS))
        // A clock that went backwards isn't a wait.
        assertEquals(CravingWait.State.None, CravingWait.state(start, start - 1))
    }

    @Test
    fun nrt_perDayAndPerWeek() {
        val today = LocalDate.of(2026, 12, 22) // a Tuesday
        fun entries(day: LocalDate, vararg types: NrtType) = day.toEpochDay() to types.map { NrtEntry(0L, it) }
        val log = SmokeLog(
            nrt = mapOf(
                entries(today, NrtType.GUM, NrtType.GUM, NrtType.PATCH),
                entries(today.minusWeeks(1), NrtType.GUM),
                entries(today.minusWeeks(3), NrtType.GUM, NrtType.GUM, NrtType.GUM, NrtType.SPRAY),
                entries(today.minusWeeks(5), NrtType.LOZENGE) // too old for 4 weeks
            )
        )
        assertEquals(mapOf(NrtType.GUM to 2, NrtType.PATCH to 1), NrtStats.onDay(log, today))
        val weeks = NrtStats.weeks(log, today)
        assertEquals(4, weeks.size)
        assertEquals(LocalDate.of(2026, 12, 21), weeks.last().weekStart)
        assertEquals(listOf(4, 0, 1, 3), weeks.map { it.total })
        assertEquals(listOf(NrtType.GUM, NrtType.PATCH, NrtType.SPRAY), NrtStats.typesUsed(weeks))
    }

    @Test
    fun parseAmount_acceptsCommaOrDot() {
        assertEquals(5.5, parseAmount("5,50")!!, 0.0)
        assertEquals(5.5, parseAmount(" 5.50 ")!!, 0.0)
        assertEquals(1234.5, parseAmount("1.234,50", NumberFormat.getNumberInstance(Locale.GERMANY))!!, 0.0)
        assertEquals(1234.5, parseAmount("1,234.50", NumberFormat.getNumberInstance(Locale.US))!!, 0.0)
        assertNull(parseAmount(""))
        assertNull(parseAmount("abc"))
    }
}
