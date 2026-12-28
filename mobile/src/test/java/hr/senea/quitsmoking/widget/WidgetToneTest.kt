package hr.senea.quitsmoking.widget

import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.theme.PaceTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

// The widgets' background while cutting down, and none once smoke-free.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class WidgetToneTest {

    private val zone = ZoneId.systemDefault()
    private val day = LocalDate.of(2026, 12, 7)
    private fun at(hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private val plan = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 6.0,
        currencyCode = "EUR", startedAtMillis = at(0), smokeFreeDate = day.plusWeeks(8)
    )
    private val limit = plan.dailyLimit(day)

    private fun smoked(n: Int): SmokeLog {
        val entries = mapOf(day.toEpochDay() to List(n) { SmokeEntry(at(8) + it, 0.3, "EUR") })
        return SmokeLog(entries, entries.mapValues { it.value.size })
    }

    @Test
    fun followsTheTimerAndLimit() {
        assertEquals(PaceTone.ALLOWED, boxTone(plan, smoked(0), at(12)))
        assertEquals(PaceTone.NOT_YET, boxTone(plan, smoked(limit - 1), at(12)))
        assertEquals(PaceTone.NOT_YET, boxTone(plan, smoked(limit), at(12)))
        assertEquals(PaceTone.OVER, boxTone(plan, smoked(limit + 1), at(12)))
    }

    @Test
    fun plainWithoutARunningPlan() {
        assertNull(boxTone(null, SmokeLog(), at(12)))
        assertNull(boxTone(plan.copy(method = QuitMethod.QUIT_NOW, smokeFreeDate = day), SmokeLog(), at(12)))
    }
}
