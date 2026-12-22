package hr.senea.quitsmoking.debug

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import hr.senea.quitsmoking.data.local.restoreJson
import hr.senea.quitsmoking.data.local.snapshotJson
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.ui.theme.QuitSmokingTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

// Debug builds only. Fills the app with sample history (SampleData) after backing up the user's
// own plan and records to a file, and puts them back on "Restore". The backup is only written
// when there isn't one already, so filling twice never overwrites the real data with samples.
@AndroidEntryPoint
class SampleDataActivity : ComponentActivity() {

    @Inject lateinit var planStore: QuitPlanStore
    @Inject lateinit var logStore: SmokeLogStore

    private val backupFile get() = File(filesDir, "sample_data_backup.json")
    private var hasBackup by mutableStateOf(false)
    private var status by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hasBackup = backupFile.exists()

        // adb: --es action fill | restore
        when (intent.getStringExtra("action")) {
            "fill" -> lifecycleScope.launch { fill(); finish() }
            "restore" -> lifecycleScope.launch { restore(); finish() }
        }

        setContent {
            QuitSmokingTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.safeDrawingPadding().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("Sample data", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Fills the app with ${SampleData.DAYS_BACK} days of made-up history using your plan's " +
                                "settings. Your own plan and records are backed up first and come back with " +
                                "\"Restore my data\".",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { lifecycleScope.launch { fill() } }, modifier = Modifier.fillMaxWidth()) {
                            Text("Fill with sample data")
                        }
                        OutlinedButton(
                            onClick = { lifecycleScope.launch { restore() } },
                            enabled = hasBackup,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restore my data")
                        }
                        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }

    private suspend fun fill() {
        // Without a plan, a demo one: cutting down from 20 a day, €6 a pack of 20.
        val plan = planStore.plan.first() ?: QuitPlan(
            method = QuitMethod.GRADUAL,
            cigarettesPerDay = 20,
            cigarettesPerPack = 20,
            packPrice = 6.0,
            currencyCode = "EUR",
            startedAtMillis = System.currentTimeMillis(),
            smokeFreeDate = java.time.LocalDate.now().plusWeeks(8)
        )
        if (!backupFile.exists()) {
            val backup = JSONObject()
                .put("plan", planStore.dataStore.snapshotJson())
                .put("log", logStore.dataStore.snapshotJson())
            backupFile.writeText(backup.toString())
        }
        hasBackup = true
        val sample = SampleData.build(plan, System.currentTimeMillis())
        planStore.save(sample.plan)
        planStore.replacePriceHistory(sample.prices)
        logStore.replaceAll(sample.entries, sample.cravings)
        report("Sample data added: ${sample.entries.values.sumOf { it.size }} cigarettes over ${SampleData.DAYS_BACK + 1} days.")
    }

    private suspend fun restore() {
        if (!backupFile.exists()) {
            report("No backup to restore.")
            return
        }
        val backup = JSONObject(backupFile.readText())
        planStore.dataStore.restoreJson(backup.getJSONObject("plan"))
        logStore.dataStore.restoreJson(backup.getJSONObject("log"))
        backupFile.delete()
        hasBackup = false
        report("Your own data is back.")
    }

    private fun report(message: String) {
        status = message
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }
}
