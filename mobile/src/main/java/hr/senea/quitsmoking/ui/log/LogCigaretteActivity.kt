package hr.senea.quitsmoking.ui.log

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import hr.senea.quitsmoking.MainActivity
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.CravingWait
import hr.senea.quitsmoking.data.plan.Insights
import hr.senea.quitsmoking.data.settings.SettingsStore
import hr.senea.quitsmoking.notify.CravingWaitWorker
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.ui.theme.QuitSmokingTheme
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

// Opened by the widgets' buttons: just the dialog over the home screen, without opening the app.
// The cigarette button asks "Having one now?" (cut-down plans only), then plays the cigarette
// burning down; with EXTRA_CRAVING it records
// a resisted craving instead. The widgets update themselves.
@AndroidEntryPoint
class LogCigaretteActivity : ComponentActivity() {

    @Inject lateinit var planStore: QuitPlanStore
    @Inject lateinit var logStore: SmokeLogStore
    @Inject lateinit var settingsStore: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val craving = intent.getBooleanExtra(EXTRA_CRAVING, false)
        lifecycleScope.launch {
            val plan = planStore.plan.first()
            val now = System.currentTimeMillis()
            if (plan == null) {
                openApp()
                return@launch
            }
            val day = PlanStats.activeDay(plan, now)

            if (craving) {
                val waiting = CravingWait.state(settingsStore.settings.first().cravingWaitStartedAt, now) != CravingWait.State.None
                val triggers = Insights.triggersForCraving(logStore.log.first())
                setContent {
                    QuitSmokingTheme {
                        CravingDialog(
                            triggers = triggers,
                            onConfirm = { trigger ->
                                lifecycleScope.launch {
                                    logStore.addCraving(day, CravingEntry(System.currentTimeMillis(), trigger))
                                    val total = Insights.resisted(logStore.log.first(), day, day)
                                    toast(resources.getQuantityString(R.plurals.craving_done, total, total))
                                    finish()
                                }
                            },
                            onDismiss = ::finish,
                            onWait = { trigger: Trigger? ->
                                lifecycleScope.launch launch@{
                                    val started = System.currentTimeMillis()
                                    settingsStore.startCravingWait(started, trigger?.key)
                                    CravingWaitWorker.schedule(applicationContext, started)
                                    toast(resources.getQuantityString(R.plurals.wait_started, CravingWait.MINUTES, CravingWait.MINUTES))
                                    finish()
                                }
                                Unit
                            }.takeIf { !waiting }
                        )
                    }
                }
                return@launch
            }

            // Only a cut-down plan that's still running records cigarettes; otherwise show the app.
            if (plan.method != QuitMethod.GRADUAL || PlanStats.smokeFreeSinceMillis(plan, now) != null) {
                openApp()
                return@launch
            }
            val log = logStore.log.first()
            val counts = log.counts
            val triggers = Insights.triggersForSmoking(log)
            val smoked = counts[day.toEpochDay()] ?: 0
            val limit = PlanStats.limitFor(plan, day, counts)
            setContent {
                QuitSmokingTheme {
                    // Saved, so rotating while it burns doesn't ask (and record) again.
                    var noted by rememberSaveable { mutableStateOf<String?>(null) }
                    val message = noted
                    if (message != null) {
                        CigaretteBurnDialog(message = message, onFinished = ::finish)
                    } else {
                        LogCigaretteDialog(
                            plan = plan,
                            nowMillis = now,
                            counts = counts,
                            triggers = triggers,
                            onConfirm = { trigger ->
                                val done = getString(R.string.log_done, smoked + 1, limit)
                                noted = done
                                toast(done)
                                // Not tied to this screen: skipping the animation can't lose the record.
                                lifecycleScope.launch {
                                    withContext(NonCancellable) {
                                        logStore.add(day, PlanStats.newEntry(plan, System.currentTimeMillis(), trigger))
                                    }
                                }
                            },
                            onDismiss = ::finish
                        )
                    }
                }
            }
        }
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_CRAVING = "craving"
    }
}
