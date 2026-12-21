package hr.senea.quitsmoking.ui.log

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import hr.senea.quitsmoking.MainActivity
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.ui.theme.QuitSmokingTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

// Opened by the widget's "I'm smoking one" button: just the confirmation dialog over the home
// screen, without opening the app. Confirming logs the cigarette; the widget updates itself.
@AndroidEntryPoint
class LogCigaretteActivity : ComponentActivity() {

    @Inject lateinit var planStore: QuitPlanStore
    @Inject lateinit var logStore: SmokeLogStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val plan = planStore.plan.first()
            val now = System.currentTimeMillis()
            // Only a cut-down plan that's still running logs cigarettes; otherwise show the app.
            if (plan == null || plan.method != QuitMethod.GRADUAL || PlanStats.smokeFreeSinceMillis(plan, now) != null) {
                startActivity(Intent(this@LogCigaretteActivity, MainActivity::class.java))
                finish()
                return@launch
            }
            val day = PlanStats.activeDay(plan, now)
            val counts = logStore.counts.first()
            val smoked = counts[day.toEpochDay()] ?: 0
            val limit = PlanStats.limitFor(plan, day, counts)

            setContent {
                QuitSmokingTheme {
                    LogCigaretteDialog(
                        plan = plan,
                        nowMillis = now,
                        counts = counts,
                        onConfirm = {
                            lifecycleScope.launch {
                                logStore.add(day, PlanStats.newEntry(plan, System.currentTimeMillis()))
                                Toast.makeText(
                                    applicationContext,
                                    getString(R.string.log_done, smoked + 1, limit),
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                        },
                        onDismiss = ::finish
                    )
                }
            }
        }
    }
}
