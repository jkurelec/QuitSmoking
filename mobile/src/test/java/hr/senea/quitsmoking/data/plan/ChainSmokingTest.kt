package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ChainSmokingTest {

    private val zone = ZoneId.systemDefault()
    private val day = LocalDate.of(2026, 12, 10)
    private fun at(date: LocalDate, hour: Int, minute: Int = 0) =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun logOf(vararg entries: Pair<LocalDate, SmokeEntry>): SmokeLog {
        val byDay = entries.groupBy({ it.first.toEpochDay() }, { it.second })
        return SmokeLog(byDay, byDay.mapValues { it.value.size })
    }

    private fun cig(date: LocalDate, hour: Int, minute: Int = 0, trigger: Trigger? = null) =
        date to SmokeEntry(at(date, hour, minute), 0.25, "EUR", trigger)

    @Test
    fun fifteenMinutesOrLessApart_isAChain() {
        val times = listOf(at(day, 9), at(day, 9, 10), at(day, 9, 25), at(day, 9, 41), at(day, 12))
        // 9:10 is 10 minutes after 9:00 and 9:25 exactly 15 after 9:10; 9:41 is 16 after, so it's not.
        assertEquals(setOf(1, 2), ChainSmoking.chainedIndices(times))
        val chains = ChainSmoking.chains(times.map { SmokeEntry(it, 0.25, "EUR") })
        assertEquals(1, chains.size)
        assertEquals(3, chains.single().size)
        assertEquals(at(day, 9), chains.single().startMillis)
        assertEquals(at(day, 9, 25), chains.single().endMillis)
    }

    @Test
    fun stats_countRunsTheirCigarettesAndWhenTheyHappen() {
        val log = logOf(
            // Two runs in the evening with others, one in the morning with coffee.
            cig(day, 20, 0, Trigger.SOCIAL), cig(day, 20, 15, Trigger.SOCIAL), cig(day, 20, 30, Trigger.SOCIAL),
            cig(day.plusDays(1), 20, 5, Trigger.SOCIAL), cig(day.plusDays(1), 20, 20),
            cig(day.plusDays(2), 8, 0, Trigger.COFFEE), cig(day.plusDays(2), 8, 10, Trigger.COFFEE),
            // On their own.
            cig(day.plusDays(2), 13), cig(day.plusDays(2), 18)
        )
        val stats = ChainSmoking.stats(log, day, day.plusDays(2), zone)
        assertEquals(9, stats.cigarettes)
        assertEquals(3, stats.chains)
        assertEquals(7, stats.inChains)
        assertEquals(3, stats.longest)
        assertEquals(20, stats.peakHour)
        assertEquals(Trigger.SOCIAL, stats.topTrigger)
        assertEquals(7.0 / 9, stats.share, 1e-9)
        assertNull(stats.previousChains) // nothing in the 3 days before

        // Seen from three days later, the same runs are "the period before".
        val later = ChainSmoking.stats(log, day.plusDays(3), day.plusDays(5), zone)
        assertEquals(0, later.cigarettes)
        assertEquals(3, later.previousChains)
    }

    @Test
    fun aRunAcrossMidnightIsOneChain() {
        val log = logOf(cig(day, 23, 55), cig(day.plusDays(1), 0, 5))
        assertEquals(1, ChainSmoking.stats(log, day, day.plusDays(1), zone).chains)
    }
}
