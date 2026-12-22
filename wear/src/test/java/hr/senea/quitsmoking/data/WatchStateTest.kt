package hr.senea.quitsmoking.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchStateTest {

    private fun state(status: String, nextAt: Long = 0L) = WatchState(
        hasPlan = true, gradual = true, smokeFreeSince = 0L, smoked = 3, limit = 12,
        status = status, nextAt = nextAt, resisted = 1, updated = 0L
    )

    @Test
    fun nextAt_turnsIntoAllowedOnceItsTimeComes() {
        val waiting = state(WearContract.STATUS_NEXT, nextAt = 1_000L)
        assertEquals(WearContract.STATUS_NEXT, waiting.effectiveStatus(999L))
        assertEquals(WearContract.STATUS_ALLOWED, waiting.effectiveStatus(1_000L))
    }

    @Test
    fun otherStatusesStayAsTheyAre() {
        listOf(WearContract.STATUS_ALLOWED, WearContract.STATUS_DONE, WearContract.STATUS_OVER, WearContract.STATUS_SMOKE_FREE)
            .forEach { assertEquals(it, state(it, nextAt = 1L).effectiveStatus(5_000L)) }
        assertTrue(state(WearContract.STATUS_SMOKE_FREE).smokeFree)
    }
}
