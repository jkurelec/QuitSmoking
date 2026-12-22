package hr.senea.quitsmoking.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

data class Settings(
    // Notifications for health, money and streak milestones.
    val milestoneNotifications: Boolean = true,
    // Monday-morning notification with last week's recap.
    val recapNotifications: Boolean = true,
    // Milestones already announced (see Milestones.id), so each is announced once.
    val announced: Set<String> = emptySet(),
    // The plan (its startedAtMillis) that announced milestones were set up for: on a new plan,
    // milestones already behind the user are marked announced without a burst of notifications.
    val announcedForPlan: Long = 0L,
    // Monday (epoch day) of the last week whose recap was announced.
    val recapAnnouncedWeek: Long = 0L,
    // Epoch day until which the "change your pace?" suggestion stays hidden after "Not now".
    val paceSuggestionHiddenUntil: Long = 0L,
    // Whether the notification permission has been asked for already (Android 13+).
    val askedNotificationPermission: Boolean = false,
    // "Wait it out": when the current 10-minute wait started (0 = none), and the craving's trigger.
    val cravingWaitStartedAt: Long = 0L,
    val cravingWaitTrigger: String? = null,
    // Whether the user tracks nicotine replacement (patches, gum, ...).
    val nrtEnabled: Boolean = false
)

@Singleton
class SettingsStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val milestonesKey = booleanPreferencesKey("notify_milestones")
    private val recapKey = booleanPreferencesKey("notify_recap")
    private val announcedKey = stringSetPreferencesKey("announced")
    private val announcedForPlanKey = longPreferencesKey("announced_for_plan")
    private val recapWeekKey = longPreferencesKey("recap_announced_week")
    private val paceHiddenKey = longPreferencesKey("pace_suggestion_hidden_until")
    private val askedPermissionKey = booleanPreferencesKey("asked_notification_permission")
    private val waitStartedKey = longPreferencesKey("craving_wait_started")
    private val waitTriggerKey = stringPreferencesKey("craving_wait_trigger")
    private val nrtKey = booleanPreferencesKey("nrt_enabled")

    val dataStore: DataStore<Preferences> get() = context.settingsDataStore

    val settings: Flow<Settings> = context.settingsDataStore.data.map { prefs ->
        Settings(
            milestoneNotifications = prefs[milestonesKey] ?: true,
            recapNotifications = prefs[recapKey] ?: true,
            announced = prefs[announcedKey].orEmpty(),
            announcedForPlan = prefs[announcedForPlanKey] ?: 0L,
            recapAnnouncedWeek = prefs[recapWeekKey] ?: 0L,
            paceSuggestionHiddenUntil = prefs[paceHiddenKey] ?: 0L,
            askedNotificationPermission = prefs[askedPermissionKey] ?: false,
            cravingWaitStartedAt = prefs[waitStartedKey] ?: 0L,
            cravingWaitTrigger = prefs[waitTriggerKey],
            nrtEnabled = prefs[nrtKey] ?: false
        )
    }

    suspend fun setMilestoneNotifications(on: Boolean) = context.settingsDataStore.edit { it[milestonesKey] = on }

    suspend fun setRecapNotifications(on: Boolean) = context.settingsDataStore.edit { it[recapKey] = on }

    suspend fun markAnnounced(ids: Collection<String>, forPlan: Long? = null) = context.settingsDataStore.edit { prefs ->
        val base = if (forPlan != null && prefs[announcedForPlanKey] != forPlan) emptySet() else prefs[announcedKey].orEmpty()
        prefs[announcedKey] = base + ids
        if (forPlan != null) prefs[announcedForPlanKey] = forPlan
    }

    suspend fun setRecapAnnounced(weekStartDay: Long) = context.settingsDataStore.edit { it[recapWeekKey] = weekStartDay }

    suspend fun hidePaceSuggestionUntil(epochDay: Long) = context.settingsDataStore.edit { it[paceHiddenKey] = epochDay }

    suspend fun setAskedNotificationPermission() = context.settingsDataStore.edit { it[askedPermissionKey] = true }

    suspend fun startCravingWait(atMillis: Long, triggerKey: String?) = context.settingsDataStore.edit { prefs ->
        prefs[waitStartedKey] = atMillis
        if (triggerKey != null) prefs[waitTriggerKey] = triggerKey else prefs.remove(waitTriggerKey)
    }

    suspend fun endCravingWait() = context.settingsDataStore.edit { prefs ->
        prefs.remove(waitStartedKey)
        prefs.remove(waitTriggerKey)
    }

    suspend fun setNrtEnabled(on: Boolean) = context.settingsDataStore.edit { it[nrtKey] = on }
}
