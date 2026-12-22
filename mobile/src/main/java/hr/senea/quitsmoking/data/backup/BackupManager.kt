package hr.senea.quitsmoking.data.backup

import hr.senea.quitsmoking.data.goal.GoalStore
import hr.senea.quitsmoking.data.local.restoreJson
import hr.senea.quitsmoking.data.local.snapshotJson
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.data.settings.SettingsStore
import org.json.JSONException
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

// A backup of everything the app keeps on the phone (plan and price history, every cigarette and
// craving, the savings goal, settings) as one JSON file the user saves wherever they like. The
// account sign-in is not included. Importing replaces what's on the phone.
@Singleton
class BackupManager @Inject constructor(
    private val planStore: QuitPlanStore,
    private val logStore: SmokeLogStore,
    private val goalStore: GoalStore,
    private val settingsStore: SettingsStore
) {
    suspend fun export(nowMillis: Long = System.currentTimeMillis()): String = JSONObject()
        .put(FORMAT_KEY, FORMAT)
        .put(VERSION_KEY, VERSION)
        .put("exported_at", nowMillis)
        .put("plan", planStore.dataStore.snapshotJson())
        .put("log", logStore.dataStore.snapshotJson())
        .put("goals", goalStore.dataStore.snapshotJson())
        .put("settings", settingsStore.dataStore.snapshotJson())
        .toString(2)

    // Throws InvalidBackupException if the text isn't a backup from this app; nothing is changed then.
    suspend fun import(text: String) {
        val json = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw InvalidBackupException()
        }
        if (json.optString(FORMAT_KEY) != FORMAT || json.optInt(VERSION_KEY) !in 1..VERSION) throw InvalidBackupException()
        val plan = json.optJSONObject("plan") ?: throw InvalidBackupException()
        val log = json.optJSONObject("log") ?: JSONObject()
        planStore.dataStore.restoreJson(plan)
        logStore.dataStore.restoreJson(log)
        goalStore.dataStore.restoreJson(json.optJSONObject("goals") ?: JSONObject())
        settingsStore.dataStore.restoreJson(json.optJSONObject("settings") ?: JSONObject())
    }

    companion object {
        private const val FORMAT_KEY = "format"
        private const val VERSION_KEY = "version"
        private const val FORMAT = "quitsmoking-backup"
        private const val VERSION = 1
    }
}

class InvalidBackupException : Exception("Not a QuitSmoking backup")
