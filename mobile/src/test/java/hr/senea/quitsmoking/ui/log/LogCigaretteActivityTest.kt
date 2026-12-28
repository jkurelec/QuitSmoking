package hr.senea.quitsmoking.ui.log

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.internal.managers.ApplicationComponentManager
import dagger.hilt.android.internal.modules.ApplicationContextModule
import dagger.hilt.internal.GeneratedComponentManagerHolder
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

// Hilt's injection as in the real app, without the widget, watch and notification jobs it starts.
class InjectingApp : Application(), GeneratedComponentManagerHolder {
    private val components = ApplicationComponentManager {
        val builder = Class.forName("hr.senea.quitsmoking.DaggerQuitSmokingApp_HiltComponents_SingletonC")
            .getMethod("builder").invoke(null)!!
        builder.javaClass.getMethod("applicationContextModule", ApplicationContextModule::class.java)
            .apply { isAccessible = true }
            .invoke(builder, ApplicationContextModule(this))
        builder.javaClass.getMethod("build").apply { isAccessible = true }.invoke(builder)!!
    }

    override fun componentManager() = components
    override fun generatedComponent(): Any = components.generatedComponent()
}

// What the widgets' cigarette button opens: ask, record, then play the cigarette burning.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = InjectingApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class LogCigaretteActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val planStore = QuitPlanStore(context)
    private val logStore = SmokeLogStore(context)

    private fun log(): SmokeLog = runBlocking { logStore.log.first() }
    private fun recorded() = log().entries.values.flatten()

    @Before
    fun cuttingDownPlan() = runBlocking {
        logStore.replaceAll(emptyMap())
        planStore.save(
            QuitPlan(
                method = QuitMethod.GRADUAL, cigarettesPerDay = 20, cigarettesPerPack = 20, packPrice = 6.0,
                currencyCode = "EUR", startedAtMillis = System.currentTimeMillis(), smokeFreeDate = LocalDate.now().plusWeeks(8)
            )
        )
    }

    private fun open(): ActivityScenario<LogCigaretteActivity> {
        val scenario = ActivityScenario.launch<LogCigaretteActivity>(Intent(context, LogCigaretteActivity::class.java))
        val title = context.getString(R.string.log_confirm_title)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        return scenario
    }

    // With the animation clock held, the main thread's other work (loading, saving) is run by hand.
    private fun waitWithHeldClock(condition: () -> Boolean) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    @Test
    fun confirming_recordsOnceEvenWhenTheAnimationIsSkipped() {
        open().use {
            compose.onNodeWithText(context.getString(R.string.trigger_coffee)).performClick()
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText(context.getString(R.string.log_confirm_yes)).performClick()
            compose.mainClock.advanceTimeBy(100)
            compose.onNodeWithTag("cigarette_burn").assertIsDisplayed().performClick()
            compose.mainClock.autoAdvance = true
            compose.waitUntil(10_000) { recorded().isNotEmpty() }
        }
        assertEquals(listOf(Trigger.COFFEE), recorded().map { it.trigger })
    }

    // Turning the phone while it burns must not ask (and record) again.
    @Test
    fun rotatingWhileItBurns_doesNotAskAgain() {
        open().use { scenario ->
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText(context.getString(R.string.log_confirm_yes)).performClick()
            compose.mainClock.advanceTimeBy(100)
            waitWithHeldClock { recorded().isNotEmpty() }
            scenario.recreate()
            waitWithHeldClock {
                compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).size > 1
            }
            compose.onNodeWithTag("cigarette_burn").assertExists()
            compose.onNodeWithText(context.getString(R.string.log_confirm_title)).assertDoesNotExist()
        }
        assertEquals(1, recorded().size)
    }

    @Test
    fun cancelling_recordsNothing() {
        open().use { compose.onNodeWithText(context.getString(R.string.action_cancel)).performClick() }
        assertEquals(0, recorded().size)
    }
}
