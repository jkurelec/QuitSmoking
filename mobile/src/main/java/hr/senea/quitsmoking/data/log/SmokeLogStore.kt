package hr.senea.quitsmoking.data.log

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.smokeLogDataStore by preferencesDataStore(name = "smoke_log")

// Per day (LocalDate.toEpochDay(), in the PlanStats.activeDay sense): one record per cigarette,
// "millis;cost;currency", records separated by ",". The cost is what that one cigarette cost when
// it was logged (pack price / cigarettes per pack), so later price changes don't rewrite the past.
// Cost and currency are empty when no price was set.
private const val TIMES_PREFIX = "t_"

// Early builds stored only a count per day; still counted, but without times.
private const val LEGACY_COUNT_PREFIX = "day_"

// One logged cigarette: when, and what it cost at the time (null if no price was set).
data class SmokeEntry(val atMillis: Long, val cost: Double?, val currencyCode: String?) {
    fun encode(): String =
        listOf(atMillis.toString(), cost?.toBigDecimal()?.toPlainString().orEmpty(), currencyCode.orEmpty())
            .joinToString(";")

    companion object {
        fun decode(value: String): SmokeEntry? {
            val parts = value.split(';')
            val at = parts.getOrNull(0)?.toLongOrNull() ?: return null
            return SmokeEntry(
                atMillis = at,
                cost = parts.getOrNull(1)?.toDoubleOrNull(),
                currencyCode = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
            )
        }
    }
}

// Every cigarette the user logged, kept on the phone: this is the record everything else (counts,
// limits, the chart, expenses) is computed from. Only days with a log are present; a missing day
// means "nothing logged", not "zero smoked" (see PlanStats for how that's treated).
data class SmokeLog(
    // Each logged cigarette, oldest first, per day.
    val entries: Map<Long, List<SmokeEntry>> = emptyMap(),
    // Logged count per day (entries plus any old untimed counts).
    val counts: Map<Long, Int> = emptyMap()
) {
    val times: Map<Long, List<Long>>
        get() = entries.mapValues { (_, list) -> list.map { it.atMillis } }
}

@Singleton
class SmokeLogStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    // The underlying store, for backing up and restoring it as a whole (see PrefsSnapshot).
    val dataStore: DataStore<Preferences> get() = context.smokeLogDataStore

    val log: Flow<SmokeLog> = context.smokeLogDataStore.data.map { it.toLog() }

    val counts: Flow<Map<Long, Int>> = log.map { it.counts }

    suspend fun add(day: LocalDate, entry: SmokeEntry) {
        val key = timesKey(day)
        context.smokeLogDataStore.edit { prefs ->
            prefs[key] = (parseEntries(prefs[key]) + entry).joinToString(",") { it.encode() }
        }
    }

    // Replaces the whole record (sample data only).
    suspend fun replaceAll(entries: Map<Long, List<SmokeEntry>>) {
        context.smokeLogDataStore.edit { prefs ->
            prefs.clear()
            entries.forEach { (day, list) ->
                if (list.isNotEmpty()) prefs[stringPreferencesKey(TIMES_PREFIX + day)] = list.joinToString(",") { it.encode() }
            }
        }
    }

    // Undo: removes the latest cigarette logged for the day.
    suspend fun removeLast(day: LocalDate) {
        val key = timesKey(day)
        val legacyKey = intPreferencesKey(LEGACY_COUNT_PREFIX + day.toEpochDay())
        context.smokeLogDataStore.edit { prefs ->
            val entries = parseEntries(prefs[key])
            val legacy = prefs[legacyKey] ?: 0
            when {
                entries.isNotEmpty() -> {
                    val rest = entries.dropLast(1)
                    if (rest.isEmpty()) prefs.remove(key) else prefs[key] = rest.joinToString(",") { it.encode() }
                }
                legacy > 0 -> prefs[legacyKey] = legacy - 1
            }
        }
    }

    private fun timesKey(day: LocalDate) = stringPreferencesKey(TIMES_PREFIX + day.toEpochDay())

    private fun parseEntries(value: String?): List<SmokeEntry> =
        value.orEmpty().split(',').mapNotNull(SmokeEntry::decode)

    private fun Preferences.toLog(): SmokeLog {
        val entries = mutableMapOf<Long, List<SmokeEntry>>()
        val counts = mutableMapOf<Long, Int>()
        asMap().forEach { (key, value) ->
            val name = key.name
            when {
                name.startsWith(TIMES_PREFIX) -> {
                    val day = name.removePrefix(TIMES_PREFIX).toLongOrNull() ?: return@forEach
                    val list = parseEntries(value as? String)
                    entries[day] = list
                    counts[day] = (counts[day] ?: 0) + list.size
                }
                name.startsWith(LEGACY_COUNT_PREFIX) -> {
                    val day = name.removePrefix(LEGACY_COUNT_PREFIX).toLongOrNull() ?: return@forEach
                    counts[day] = (counts[day] ?: 0) + ((value as? Int) ?: 0)
                }
            }
        }
        return SmokeLog(entries, counts)
    }
}
