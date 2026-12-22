package hr.senea.quitsmoking.data.log

import hr.senea.quitsmoking.data.plan.PaceChange
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

// What's stored must read back exactly, and bad or old data must not crash anything.
class RecordCodecTest {

    @Test
    fun smokeEntry_roundTrips() {
        val full = SmokeEntry(1_797_869_479_120L, 0.235, "EUR", Trigger.COFFEE)
        assertEquals(full, SmokeEntry.decode(full.encode()))
        val bare = SmokeEntry(42L, null, null)
        assertEquals(bare, SmokeEntry.decode(bare.encode()))
        // Written before triggers existed.
        assertEquals(SmokeEntry(42L, 0.25, "EUR"), SmokeEntry.decode("42;0.25;EUR"))
        assertNull(SmokeEntry.decode("not a time;1;EUR"))
    }

    @Test
    fun cravingAndNrt_roundTrip() {
        val craving = CravingEntry(7L, Trigger.STRESS)
        assertEquals(craving, CravingEntry.decode(craving.encode()))
        assertEquals(CravingEntry(7L), CravingEntry.decode("7;"))
        val nrt = NrtEntry(9L, NrtType.LOZENGE)
        assertEquals(nrt, NrtEntry.decode(nrt.encode()))
        assertNull(NrtEntry.decode("9;unknown"))
        assertNull(NrtEntry.decode(""))
    }

    @Test
    fun keys_areStable() {
        // Stored keys must never change.
        assertEquals(listOf("coffee", "meal", "stress", "break", "social", "alcohol", "boredom", "driving", "other"), Trigger.entries.map { it.key })
        assertEquals(listOf("patch", "gum", "lozenge", "inhaler", "spray"), NrtType.entries.map { it.key })
        assertNull(Trigger.fromKey(null))
        assertNull(Trigger.fromKey(""))
    }

    @Test
    fun pricePointsAndPaceChanges_roundTrip() {
        val point = PricePoint(20808L, 0.235, "EUR")
        assertEquals(point, PricePoint.decode(point.encode()))
        assertEquals(PricePoint(1L, null, null), PricePoint.decode("1;;"))
        assertNull(PricePoint.decode("x;1;EUR"))
        val changes = listOf(PaceChange(LocalDate.of(2026, 12, 1), 12, LocalDate.of(2027, 1, 1)))
        assertEquals(changes, QuitPlan.decodePaceChanges(QuitPlan.encodePaceChanges(changes)))
        assertEquals(emptyList<PaceChange>(), QuitPlan.decodePaceChanges(null))
    }

    @Test
    fun parseLog_readsEveryKindOfRecord() {
        val log = parseLog(
            mapOf(
                "t_100" to "1;0.25;EUR;coffee,2;0.25;EUR;",
                "day_100" to 3, // old untimed count, same day
                "day_99" to 5,
                "c_100" to "3;stress",
                "n_101" to "4;gum,bad",
                "t_x" to "1;0.25;EUR", // unreadable day: skipped
                "something_else" to "ignored"
            )
        )
        assertEquals(2, log.entries[100L]!!.size)
        assertEquals(Trigger.COFFEE, log.entries[100L]!![0].trigger)
        assertEquals(mapOf(100L to 5, 99L to 5), log.counts)
        assertEquals(listOf(CravingEntry(3L, Trigger.STRESS)), log.cravings[100L])
        assertEquals(listOf(NrtEntry(4L, NrtType.GUM)), log.nrt[101L])
        assertEquals(listOf(1L, 2L), log.times[100L])
    }
}
