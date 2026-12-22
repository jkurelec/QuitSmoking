package hr.senea.quitsmoking.data.goal

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.goalDataStore by preferencesDataStore(name = "goals")

// Something the user is saving up for with the money not spent on cigarettes.
data class SavingsGoal(val name: String, val amount: Double)

// The current goal, plus how much of the savings earlier goals already used up ("I got it"), so the
// next goal starts from what's left rather than counting the same money twice.
data class GoalState(val goal: SavingsGoal?, val redeemed: Double, val completed: Int) {
    // Progress towards the current goal from the money saved so far (the long-term figure).
    fun available(saved: Double): Double = (saved - redeemed).coerceAtLeast(0.0)
}

@Singleton
class GoalStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val nameKey = stringPreferencesKey("name")
    private val amountKey = doublePreferencesKey("amount")
    private val redeemedKey = doublePreferencesKey("redeemed")
    private val completedKey = intPreferencesKey("completed")

    val dataStore: DataStore<Preferences> get() = context.goalDataStore

    val state: Flow<GoalState> = context.goalDataStore.data.map { prefs ->
        val name = prefs[nameKey]
        val amount = prefs[amountKey]
        GoalState(
            goal = if (name != null && amount != null) SavingsGoal(name, amount) else null,
            redeemed = prefs[redeemedKey] ?: 0.0,
            completed = prefs[completedKey] ?: 0
        )
    }

    suspend fun setGoal(goal: SavingsGoal) {
        context.goalDataStore.edit {
            it[nameKey] = goal.name
            it[amountKey] = goal.amount
        }
    }

    suspend fun removeGoal() {
        context.goalDataStore.edit {
            it.remove(nameKey)
            it.remove(amountKey)
        }
    }

    // The user got the thing: its price comes off the savings available for the next goal.
    suspend fun complete() {
        context.goalDataStore.edit { prefs ->
            val amount = prefs[amountKey] ?: return@edit
            prefs[redeemedKey] = (prefs[redeemedKey] ?: 0.0) + amount
            prefs[completedKey] = (prefs[completedKey] ?: 0) + 1
            prefs.remove(nameKey)
            prefs.remove(amountKey)
        }
    }
}
