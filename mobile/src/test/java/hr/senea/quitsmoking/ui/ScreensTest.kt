package hr.senea.quitsmoking.ui

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.goal.GoalState
import hr.senea.quitsmoking.data.goal.SavingsGoal
import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.NrtEntry
import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.settings.Settings
import hr.senea.quitsmoking.ui.home.GoalActions
import hr.senea.quitsmoking.ui.home.MoreTab
import hr.senea.quitsmoking.ui.home.PlanTab
import hr.senea.quitsmoking.ui.home.StatsTab
import hr.senea.quitsmoking.ui.home.TodayActions
import hr.senea.quitsmoking.ui.home.TodayTab
import hr.senea.quitsmoking.ui.log.CigaretteBurn
import hr.senea.quitsmoking.ui.log.burntFraction
import hr.senea.quitsmoking.ui.theme.PaceTone
import hr.senea.quitsmoking.ui.theme.QuitSmokingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

// The main screens rendered on the JVM with sample data: checks what's shown and what the buttons
// do, and saves a screenshot of each to build/screenshots for a look.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "w411dp-h2400dp-xxhdpi")
class ScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val zone = ZoneId.systemDefault()
    private val now = System.currentTimeMillis()
    private val today = LocalDate.now(zone)
    private val day = 24 * 60 * 60 * 1000L

    private fun at(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    // Quit 40 days ago; used to smoke 20 a day at €6 a pack.
    private val quitNow = QuitPlan(
        method = QuitMethod.QUIT_NOW, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 6.0,
        currencyCode = "EUR", startedAtMillis = now - 40 * day, smokeFreeDate = LocalDate.now(zone).minusDays(40)
    )

    // Cutting down from 20 over 8 weeks, started 24 days ago.
    private val gradual = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 6.0,
        currencyCode = "EUR", startedAtMillis = at(today.minusDays(24), 8), smokeFreeDate = today.minusDays(24).plusWeeks(8)
    )

    private fun slipsOn(vararg daysAgo: Long): SmokeLog {
        val entries = daysAgo.associate { ago ->
            val date = today.minusDays(ago)
            date.toEpochDay() to listOf(SmokeEntry(at(date, 15), 0.3, "EUR", Trigger.SOCIAL))
        }
        return SmokeLog(
            entries = entries,
            counts = entries.mapValues { it.value.size },
            cravings = (1L..12L).associate { ago ->
                today.minusDays(ago).toEpochDay() to listOf(CravingEntry(at(today.minusDays(ago), 10), Trigger.COFFEE))
            },
            nrt = (0L..20L).associate { ago ->
                today.minusDays(ago).toEpochDay() to List(((20 - ago) / 5 + 1).toInt()) { NrtEntry(at(today.minusDays(ago), 9), NrtType.GUM) }
            }
        )
    }

    private fun cuttingDownLog(): SmokeLog {
        val entries = (0L..24L).associate { ago ->
            val date = today.minusDays(ago)
            val limit = PlanStats.limitFor(gradual, date, emptyMap())
            val smoked = if (ago % 6 == 3L) limit + 2 else (limit - (ago % 4).toInt()).coerceAtLeast(0)
            date.toEpochDay() to List(if (ago == 0L) 3 else smoked) { SmokeEntry(at(date, 8 + it % 14), 0.3, "EUR") }
        }
        return SmokeLog(entries, entries.mapValues { it.value.size })
    }

    private var smoked = 0
    private var startedWait = false

    private val actions = TodayActions(
        onSmoke = { _, _ -> smoked++ },
        onResist = {},
        onStartWait = { startedWait = true },
        onEndWait = {},
        onNrt = {},
        onChangePrice = {},
        onNewQuitDay = {},
        onCutDownAgain = {},
        onOpenStats = {},
        goal = GoalActions({}, {}, {})
    )

    // On the app's background, as inside the home screen's Scaffold.
    private fun show(content: @Composable () -> Unit) = compose.setContent {
        QuitSmokingTheme(darkTheme = true) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
    }

    private fun snap(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Test
    fun today_smokeFree_withASlip() {
        val log = slipsOn(5)
        show {
            TodayTab(quitNow, now, log, emptyList(), GoalState(SavingsGoal("Headphones", 150.0), 0.0, 0), Settings(nrtEnabled = true), actions)
        }
        compose.onNodeWithText(text(R.string.today_smoke_free_for)).assertExists()
        compose.onNodeWithText("40 days").assertExists()
        compose.onNodeWithText(text(R.string.nrt_title)).assertExists()
        snap("today_smoke_free")

        // "I had one" asks first, then records it.
        compose.onNodeWithText(text(R.string.slip_action)).performClick()
        compose.onNodeWithText(text(R.string.slip_title)).assertExists()
        compose.onNodeWithText(text(R.string.log_confirm_yes)).performClick()
        assertEquals(1, smoked)
    }

    @Test
    fun today_smokingOne_burnsACigaretteThenCloses() {
        show { TodayTab(gradual, now, cuttingDownLog(), emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithContentDescription(text(R.string.log_action)).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(text(R.string.log_confirm_yes)).performClick()
        compose.mainClock.advanceTimeBy(500)
        // Recorded right away, not when the animation ends.
        assertEquals(1, smoked)
        compose.onNodeWithTag("cigarette_burn").assertExists()
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithTag("cigarette_burn").assertDoesNotExist()
        assertEquals(1, smoked)
    }

    @Test
    fun cigaretteBurn_onlyEverGetsShorter() {
        val steps = (0..100).map { burntFraction(it / 100f) }
        assertEquals(0f, steps.first(), 0.001f)
        assertEquals(1f, steps.last(), 0.001f)
        assertTrue(steps.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun cigaretteBurn_frames() {
        show {
            Column {
                listOf(0.3f, 0.6f, 0.66f, 0.72f, 0.77f, 0.84f, 1f).forEach { p ->
                    CigaretteBurn(progress = { p }, modifier = Modifier.fillMaxWidth().height(190.dp))
                }
            }
        }
        snap("cigarette_burn_frames")
    }

    @Test
    fun cigaretteBurn_framesInLight() {
        compose.setContent {
            QuitSmokingTheme(darkTheme = false) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column {
                        listOf(0.3f, 0.66f, 0.77f, 1f).forEach { p ->
                            CigaretteBurn(progress = { p }, modifier = Modifier.fillMaxWidth().height(190.dp))
                        }
                    }
                }
            }
        }
        snap("cigarette_burn_frames_light")
    }

    @Test
    fun today_cuttingDown_inLight() {
        compose.setContent {
            QuitSmokingTheme(darkTheme = false) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    TodayTab(gradual, now, cuttingDownLog(), emptyList(), GoalState(null, 0.0, 0), Settings(), actions)
                }
            }
        }
        snap("today_cutting_down_light")
    }

    @Test
    fun today_triggersMostUsedFirst() {
        val entries = mapOf(today.toEpochDay() to List(3) { SmokeEntry(at(today, 8 + it), 0.3, "EUR", Trigger.DRIVING) })
        show { TodayTab(gradual, now, SmokeLog(entries, entries.mapValues { it.value.size }), emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithContentDescription(text(R.string.log_action)).performClick()
        fun place(id: Int) = compose.onNodeWithText(text(id)).fetchSemanticsNode().positionInRoot
        val driving = place(R.string.trigger_driving)
        val coffee = place(R.string.trigger_coffee)
        assertTrue(driving.y < coffee.y || (driving.y == coffee.y && driving.x < coffee.x))
    }

    // The box's color: allowed now, not yet, all used up, and over.
    @Test
    fun paceTone_followsTheTimerAndLimit() {
        assertEquals(PaceTone.ALLOWED, PaceTone.of(Pace.Allowed, over = false))
        assertEquals(PaceTone.NOT_YET, PaceTone.of(Pace.NextAt(1L), over = false))
        assertEquals(PaceTone.NOT_YET, PaceTone.of(Pace.LimitReached, over = false))
        assertEquals(PaceTone.OVER, PaceTone.of(Pace.LimitReached, over = true))
    }

    // Text on every box is readable (WCAG AA) in light and dark.
    @Test
    fun paceTone_textIsReadable() {
        for (tone in PaceTone.entries) for (dark in listOf(false, true)) {
            val a = tone.box(dark).luminance()
            val b = tone.content(dark).luminance()
            assertTrue("$tone dark=$dark", (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f) >= 4.5f)
        }
    }

    private fun showToday(smoked: Int, at: Long, dark: Boolean = true) {
        val entries = mapOf(today.toEpochDay() to List(smoked) { SmokeEntry(at(today, 7) + it * 60_000L, 0.3, "EUR") })
        val log = SmokeLog(entries, entries.mapValues { it.value.size })
        compose.setContent {
            QuitSmokingTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    TodayTab(gradual, at, log, emptyList(), GoalState(null, 0.0, 0), Settings(), actions)
                }
            }
        }
    }

    @Test
    fun today_boxAllowed() {
        showToday(smoked = 0, at = at(today, 12))
        compose.onNodeWithText(text(R.string.pace_allowed)).assertExists()
        snap("box_allowed")
    }

    @Test
    fun today_boxOverLimit() {
        showToday(smoked = 20, at = at(today, 12))
        compose.onNodeWithText(text(R.string.today_over_limit)).assertExists()
        snap("box_over")
    }

    @Test
    fun today_boxOverLimit_inLight() {
        showToday(smoked = 20, at = at(today, 12), dark = false)
        snap("box_over_light")
    }

    // One left: its slot is late in the evening. (The timer itself runs on the real clock.)
    @Test
    fun today_boxNotYet() {
        showToday(smoked = 11, at = at(today, 12))
        snap("box_not_yet")
    }

    @Test
    fun today_boxNotYet_inLight() {
        showToday(smoked = 11, at = at(today, 12), dark = false)
        snap("box_not_yet_light")
    }

    @Test
    fun today_cravingOffersToWaitItOut() {
        show { TodayTab(quitNow, now, SmokeLog(), emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithText(text(R.string.craving_action)).performClick()
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.wait_action, 10, 10)).performClick()
        assertEquals(true, startedWait)
    }

    @Test
    fun today_slipsAddingUp() {
        show { TodayTab(quitNow, now, slipsOn(0, 2, 4), emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithText(text(R.string.at_risk_title)).assertExists()
        snap("today_at_risk")
    }

    @Test
    fun today_smokingAgain() {
        show { TodayTab(quitNow, now, slipsOn(0, 1, 2, 3, 4, 5, 6), emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithText(text(R.string.again_title)).assertExists()
        compose.onNodeWithText(text(R.string.again_new_quit_day)).assertExists()
        snap("today_smoking_again")
    }

    @Test
    fun today_cuttingDown_whileWaiting() {
        show {
            TodayTab(
                gradual, now, cuttingDownLog(), emptyList(), GoalState(null, 0.0, 0),
                Settings(cravingWaitStartedAt = System.currentTimeMillis() - 4 * 60_000L, nrtEnabled = true), actions
            )
        }
        compose.onNodeWithText(text(R.string.wait_title)).assertExists()
        compose.onNodeWithText(text(R.string.wait_passed)).assertExists()
        snap("today_cutting_down_waiting")
    }

    @Test
    fun stats_smokeFree() {
        show { StatsTab(quitNow, now, slipsOn(5, 9), emptyList(), nrtEnabled = true) }
        // In both last week's recap and the year's.
        compose.onAllNodesWithText(text(R.string.recap_smoke_free_days)).onFirst().assertExists()
        compose.onNodeWithTag("year_recap").assertExists()
        snap("stats_smoke_free")
    }

    @Test
    fun journey_withCalendar() {
        show { PlanTab(quitNow, now, slipsOn(5, 9), emptyList(), 0L, {}, {}, {}) }
        compose.onNodeWithText(text(R.string.nav_journey)).assertExists()
        compose.onNodeWithText(text(R.string.journey_title)).assertExists()
        snap("journey")
        // Tapping a day says what it was.
        compose.onNodeWithTag("calendar_${today.minusDays(5)}").performClick()
        compose.onNodeWithText(text(R.string.calendar_hint)).assertDoesNotExist()
    }

    @Test
    fun plan_cuttingDown_withCalendar() {
        show { PlanTab(gradual, now, cuttingDownLog(), emptyList(), 0L, {}, {}, {}) }
        compose.onNodeWithText(text(R.string.calendar_title)).assertExists()
        snap("plan_cutting_down")
    }

    @Test
    fun today_cuttingDown_listsTodaysCigarettes() {
        show { TodayTab(gradual, now, cuttingDownLog(), emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithTag("today_cigarettes").assertExists()
        compose.onNodeWithText(text(R.string.cigarettes_today_title)).assertExists()
        snap("today_cutting_down")
    }

    @Test
    fun today_backToBackCigarettesAreGrouped() {
        // 8:00 and 8:12 are back to back (12 minutes); 8:40 is 28 minutes later, on its own.
        val times = listOf(at(today, 8), at(today, 8) + 12 * 60_000L, at(today, 8) + 40 * 60_000L)
        val entries = mapOf(today.toEpochDay() to times.map { SmokeEntry(it, 0.3, "EUR") })
        val log = SmokeLog(entries, entries.mapValues { it.value.size })
        show { TodayTab(gradual, now, log, emptyList(), GoalState(null, 0.0, 0), Settings(), actions) }
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.cigarettes_chains, 1, 1)).assertExists()
        snap("today_back_to_back")
    }

    @Test
    fun stats_cuttingDown_withYearRecap() {
        show { StatsTab(gradual, now, cuttingDownLog(), emptyList()) }
        compose.onNodeWithTag("year_recap").assertExists()
        compose.onNodeWithText(text(R.string.year_smoked)).assertExists()
        snap("stats_cutting_down")
    }

    @Test
    fun plan_tappingADayShowsItsCigarettes() {
        val log = cuttingDownLog()
        val day = today.minusDays(2)
        val cigarettes = PlanStats.timedCigarettes(gradual, day, log, zone)
        show { PlanTab(gradual, now, log, emptyList(), 0L, {}, {}, {}) }
        compose.onNodeWithTag("calendar_$day").performClick()
        val onTime = cigarettes.count { it.onTime }
        val early = cigarettes.count { it.early }
        if (onTime > 0) compose.onNodeWithText(text(R.string.cigarettes_on_time, onTime)).assertExists()
        if (early > 0) compose.onNodeWithText(text(R.string.cigarettes_early, early)).assertExists()
        snap("plan_day_selected")
    }

    @Test
    fun stats_chainSmoking() {
        // Today's three plus two pairs smoked 10 minutes apart yesterday.
        val base = cuttingDownLog()
        val yesterday = today.minusDays(1)
        val pairs = listOf(at(yesterday, 20), at(yesterday, 20) + 10 * 60_000L, at(yesterday, 22), at(yesterday, 22) + 5 * 60_000L)
            .map { SmokeEntry(it, 0.3, "EUR", Trigger.SOCIAL) }
        val entries = base.entries + (yesterday.toEpochDay() to pairs)
        val log = SmokeLog(entries, entries.mapValues { it.value.size })
        show { StatsTab(gradual, now, log, emptyList()) }
        compose.onNodeWithTag("chain_smoking").assertExists()
        compose.onNodeWithText(text(R.string.chain_times)).assertExists()
        snap("stats_chain_smoking")
    }

    @Test
    fun more() {
        show {
            MoreTab(null, {}, {}, {}, Settings(nrtEnabled = true), {}, {}, {}, {}, {}, null, {})
        }
        compose.onNodeWithText(text(R.string.more_nrt)).assertExists()
        snap("more")
    }

    @Test
    @Config(qualifiers = "hr-w411dp-h2400dp-xxhdpi")
    fun today_smokeFree_inCroatian() {
        show { TodayTab(quitNow, now, slipsOn(5), emptyList(), GoalState(null, 0.0, 0), Settings(nrtEnabled = true), actions) }
        compose.onNodeWithText("40 dana").assertExists()
        snap("today_smoke_free_hr")
    }
}
