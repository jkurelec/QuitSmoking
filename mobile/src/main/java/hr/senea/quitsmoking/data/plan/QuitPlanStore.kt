package hr.senea.quitsmoking.data.plan

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private val Context.planDataStore by preferencesDataStore(name = "quit_plan")

// The price of one cigarette from a given day on (pack price / cigarettes per pack). Kept as a
// history so money figures for past days use the price that applied then, not today's.
data class PricePoint(val fromDay: Long, val cost: Double?, val currencyCode: String?) {
    fun encode(): String =
        listOf(fromDay.toString(), cost?.toBigDecimal()?.toPlainString().orEmpty(), currencyCode.orEmpty())
            .joinToString(";")

    companion object {
        fun decode(value: String): PricePoint? {
            val parts = value.split(';')
            return PricePoint(
                fromDay = parts.getOrNull(0)?.toLongOrNull() ?: return null,
                cost = parts.getOrNull(1)?.toDoubleOrNull(),
                currencyCode = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
            )
        }
    }
}

// The quit plan, stored on the device. No plan saved means setup hasn't been finished yet.
@Singleton
class QuitPlanStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val methodKey = stringPreferencesKey("method")
    private val cigarettesPerDayKey = intPreferencesKey("cigarettes_per_day")
    private val cigarettesPerPackKey = intPreferencesKey("cigarettes_per_pack")
    private val packPriceKey = doublePreferencesKey("pack_price")
    private val currencyKey = stringPreferencesKey("currency_code")
    private val startedAtKey = longPreferencesKey("started_at_millis")
    private val smokeFreeDayKey = longPreferencesKey("smoke_free_epoch_day")
    private val wakeKey = intPreferencesKey("wake_minutes")
    private val sleepKey = intPreferencesKey("sleep_minutes")
    private val priceHistoryKey = stringPreferencesKey("price_history")
    private val paceChangesKey = stringPreferencesKey("pace_changes")

    // The underlying store, for backing up and restoring it as a whole (see PrefsSnapshot).
    val dataStore: DataStore<Preferences> get() = context.planDataStore

    val plan: Flow<QuitPlan?> = context.planDataStore.data.map { it.toPlan() }

    // Oldest first. Empty for plans saved before price history existed (the current price is used).
    val prices: Flow<List<PricePoint>> = context.planDataStore.data.map { parsePrices(it[priceHistoryKey]) }

    suspend fun save(plan: QuitPlan) {
        context.planDataStore.edit { prefs ->
            prefs[methodKey] = plan.method.name
            prefs[cigarettesPerDayKey] = plan.cigarettesPerDay
            prefs[cigarettesPerPackKey] = plan.cigarettesPerPack
            if (plan.packPrice != null) prefs[packPriceKey] = plan.packPrice else prefs.remove(packPriceKey)
            if (plan.currencyCode != null) prefs[currencyKey] = plan.currencyCode else prefs.remove(currencyKey)
            prefs[startedAtKey] = plan.startedAtMillis
            prefs[smokeFreeDayKey] = plan.smokeFreeDate.toEpochDay()
            prefs[wakeKey] = plan.wakeMinutes
            prefs[sleepKey] = plan.sleepMinutes
            if (plan.paceChanges.isEmpty()) prefs.remove(paceChangesKey)
            else prefs[paceChangesKey] = QuitPlan.encodePaceChanges(plan.paceChanges)

            // A new price (or currency) applies from today; earlier days keep theirs.
            val history = parsePrices(prefs[priceHistoryKey])
            val point = PricePoint(
                fromDay = LocalDate.now().toEpochDay(),
                cost = PlanStats.costPerCigarette(plan),
                currencyCode = plan.currencyCode
            )
            val last = history.lastOrNull()
            if (last == null || last.cost != point.cost || last.currencyCode != point.currencyCode) {
                val updated = history.filterNot { it.fromDay == point.fromDay } + point
                prefs[priceHistoryKey] = updated.joinToString(",") { it.encode() }
            }
        }
    }

    // Replaces the price history (sample data, restores); normal saves append to it.
    suspend fun replacePriceHistory(points: List<PricePoint>) {
        context.planDataStore.edit { it[priceHistoryKey] = points.joinToString(",") { point -> point.encode() } }
    }

    suspend fun clear() {
        context.planDataStore.edit { it.clear() }
    }

    private fun parsePrices(value: String?): List<PricePoint> =
        value.orEmpty().split(',').mapNotNull(PricePoint::decode)

    // Any missing or unreadable value counts as "no plan", which sends the user back to setup
    // rather than crashing on a half-written plan.
    private fun Preferences.toPlan(): QuitPlan? {
        val method = this[methodKey]?.let { name -> QuitMethod.entries.firstOrNull { it.name == name } }
            ?: return null
        return QuitPlan(
            method = method,
            cigarettesPerDay = this[cigarettesPerDayKey] ?: return null,
            cigarettesPerPack = this[cigarettesPerPackKey] ?: return null,
            packPrice = this[packPriceKey],
            currencyCode = this[currencyKey],
            startedAtMillis = this[startedAtKey] ?: return null,
            smokeFreeDate = LocalDate.ofEpochDay(this[smokeFreeDayKey] ?: return null),
            // Plans saved before waking hours existed get the defaults.
            wakeMinutes = this[wakeKey] ?: QuitPlan.DEFAULT_WAKE_MINUTES,
            sleepMinutes = this[sleepKey] ?: QuitPlan.DEFAULT_SLEEP_MINUTES,
            paceChanges = QuitPlan.decodePaceChanges(this[paceChangesKey])
        )
    }
}
