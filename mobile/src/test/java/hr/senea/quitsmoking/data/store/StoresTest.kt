package hr.senea.quitsmoking.data.store

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import hr.senea.quitsmoking.data.backup.BackupManager
import hr.senea.quitsmoking.data.backup.InvalidBackupException
import hr.senea.quitsmoking.data.goal.GoalStore
import hr.senea.quitsmoking.data.goal.SavingsGoal
import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.NrtEntry
import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.data.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

// The on-phone stores and the backup file, on a test device (Robolectric).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class StoresTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val planStore = QuitPlanStore(context)
    private val logStore = SmokeLogStore(context)
    private val goalStore = GoalStore(context)
    private val settingsStore = SettingsStore(context)
    private val backup = BackupManager(planStore, logStore, goalStore, settingsStore)
    private val today = LocalDate.now()

    private val plan = QuitPlan(
        method = QuitMethod.GRADUAL, cigarettesPerDay = 25, cigarettesPerPack = 20, packPrice = 4.7,
        currencyCode = "EUR", startedAtMillis = 1_797_866_696_156L, smokeFreeDate = LocalDate.of(2027, 6, 14),
        wakeMinutes = 7 * 60, sleepMinutes = 15
    )

    private fun reset() = runBlocking {
        planStore.clear()
        logStore.replaceAll(emptyMap())
        goalStore.dataStore.updateData { it.toMutablePreferences().apply { clear() } }
        settingsStore.dataStore.updateData { it.toMutablePreferences().apply { clear() } }
    }

    @Test
    fun plan_savesAndKeepsPriceHistory() = runBlocking {
        reset()
        planStore.save(plan)
        assertEquals(plan, planStore.plan.first())
        assertEquals(0.235, planStore.prices.first().single().cost!!, 1e-9)
        // A new price is added from today; saving the same price again adds nothing.
        planStore.save(plan.copy(packPrice = 5.0))
        planStore.save(plan.copy(packPrice = 5.0))
        val prices = planStore.prices.first()
        assertEquals(1, prices.size) // same day: today's point is replaced
        assertEquals(0.25, prices.last().cost!!, 1e-9)
        planStore.clear()
        assertNull(planStore.plan.first())
    }

    @Test
    fun log_keepsCigarettesCravingsAndNrt() = runBlocking {
        reset()
        logStore.add(today, SmokeEntry(1L, 0.235, "EUR", Trigger.COFFEE))
        logStore.add(today, SmokeEntry(2L, 0.235, "EUR"))
        logStore.addCraving(today, CravingEntry(3L, Trigger.STRESS))
        logStore.addNrt(today, NrtEntry(4L, NrtType.PATCH))
        val log = logStore.log.first()
        val day = today.toEpochDay()
        assertEquals(2, log.counts[day])
        assertEquals(Trigger.COFFEE, log.entries[day]!!.first().trigger)
        assertEquals(listOf(CravingEntry(3L, Trigger.STRESS)), log.cravings[day])
        assertEquals(listOf(NrtEntry(4L, NrtType.PATCH)), log.nrt[day])
    }

    @Test
    fun settings_waitAndNrt() = runBlocking {
        reset()
        assertEquals(0L, settingsStore.settings.first().cravingWaitStartedAt)
        settingsStore.startCravingWait(100L, Trigger.MEAL.key)
        settingsStore.setNrtEnabled(true)
        settingsStore.settings.first().let {
            assertEquals(100L, it.cravingWaitStartedAt)
            assertEquals("meal", it.cravingWaitTrigger)
            assertTrue(it.nrtEnabled)
        }
        settingsStore.endCravingWait()
        settingsStore.settings.first().let {
            assertEquals(0L, it.cravingWaitStartedAt)
            assertNull(it.cravingWaitTrigger)
        }
    }

    @Test
    fun goal_completeKeepsWhatWasSpentOnIt() = runBlocking {
        reset()
        goalStore.setGoal(SavingsGoal("Headphones", 150.0))
        assertEquals("Headphones", goalStore.state.first().goal?.name)
        goalStore.complete()
        val state = goalStore.state.first()
        assertNull(state.goal)
        assertEquals(1, state.completed)
        assertEquals(150.0, state.redeemed, 1e-9)
    }

    @Test
    fun backup_restoresEverythingExactly() = runBlocking {
        reset()
        planStore.save(plan)
        logStore.add(today, SmokeEntry(1L, 0.235, "EUR", Trigger.COFFEE))
        logStore.addCraving(today, CravingEntry(3L))
        logStore.addNrt(today, NrtEntry(4L, NrtType.GUM))
        goalStore.setGoal(SavingsGoal("Bike", 300.0))
        settingsStore.setNrtEnabled(true)
        val file = backup.export()
        val planBefore = planStore.plan.first()
        val logBefore = logStore.log.first()

        reset()
        assertNull(planStore.plan.first())
        backup.import(file)
        assertEquals(planBefore, planStore.plan.first())
        assertEquals(logBefore, logStore.log.first())
        assertEquals("Bike", goalStore.state.first().goal?.name)
        assertTrue(settingsStore.settings.first().nrtEnabled)
    }

    @Test
    fun backup_refusesOtherFilesWithoutChangingAnything() = runBlocking {
        reset()
        planStore.save(plan)
        listOf("", "not json", "{}", """{"format":"something-else","version":1,"plan":{}}""", """{"format":"quitsmoking-backup","version":99,"plan":{}}""")
            .forEach { text ->
                try {
                    backup.import(text)
                    fail("Accepted: $text")
                } catch (expected: InvalidBackupException) {
                }
            }
        assertEquals(plan, planStore.plan.first())
    }
}
