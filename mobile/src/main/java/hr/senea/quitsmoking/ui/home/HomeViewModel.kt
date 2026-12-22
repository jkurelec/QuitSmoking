package hr.senea.quitsmoking.ui.home

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.backup.BackupManager
import hr.senea.quitsmoking.data.backup.InvalidBackupException
import hr.senea.quitsmoking.data.goal.GoalState
import hr.senea.quitsmoking.data.goal.GoalStore
import hr.senea.quitsmoking.data.goal.SavingsGoal
import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.NrtEntry
import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.notify.CravingWaitWorker
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.settings.Settings
import hr.senea.quitsmoking.data.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.senea.quitsmoking.data.auth.AuthRepository
import hr.senea.quitsmoking.data.local.TokenDataStore
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.util.JwtUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

private const val TICK_MILLIS = 30_000L

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val logStore: SmokeLogStore,
    private val planStore: QuitPlanStore,
    private val goalStore: GoalStore,
    private val settingsStore: SettingsStore,
    private val backupManager: BackupManager,
    private val authRepository: AuthRepository,
    tokenDataStore: TokenDataStore
) : ViewModel() {

    // The current time, refreshed twice a minute so the smoke-free clock and "today" keep moving.
    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MILLIS)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    val log: StateFlow<SmokeLog> =
        logStore.log.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmokeLog())

    val prices: StateFlow<List<PricePoint>> =
        planStore.prices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val goal: StateFlow<GoalState> =
        goalStore.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalState(null, 0.0, 0))

    val settings: StateFlow<Settings> =
        settingsStore.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    // Result of the last import/export, shown once as a message.
    var backupMessage by mutableStateOf<Int?>(null)
        private set

    // Signed-in user's name, or null when using the app without an account.
    val accountName: StateFlow<String?> = tokenDataStore.accessToken
        .map { token -> token?.let { JwtUtils.getUsername(it) ?: "" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Records the cigarette with its time, its cost at the plan's current price, and its trigger.
    fun smokeOne(plan: QuitPlan, day: LocalDate, trigger: Trigger?) {
        viewModelScope.launch { logStore.add(day, PlanStats.newEntry(plan, System.currentTimeMillis(), trigger)) }
    }

    fun resistCraving(plan: QuitPlan, trigger: Trigger?) {
        val now = System.currentTimeMillis()
        viewModelScope.launch { logStore.addCraving(PlanStats.activeDay(plan, now), CravingEntry(now, trigger)) }
    }

    // "Wait it out": starts the 10-minute wait (with the craving's trigger, if given).
    fun startCravingWait(context: Context, trigger: Trigger?) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        settingsStore.startCravingWait(now, trigger?.key)
        CravingWaitWorker.schedule(context, now)
    }

    // Ends the wait; if the craving passed, it counts as resisted.
    fun endCravingWait(context: Context, plan: QuitPlan, passed: Boolean) = viewModelScope.launch {
        val trigger = Trigger.fromKey(settings.value.cravingWaitTrigger)
        settingsStore.endCravingWait()
        CravingWaitWorker.cancel(context)
        if (passed) {
            val now = System.currentTimeMillis()
            logStore.addCraving(PlanStats.activeDay(plan, now), CravingEntry(now, trigger))
        }
    }

    fun useNrt(plan: QuitPlan, type: NrtType) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        logStore.addNrt(PlanStats.activeDay(plan, now), NrtEntry(now, type))
    }

    fun setNrtEnabled(on: Boolean) = viewModelScope.launch { settingsStore.setNrtEnabled(on) }

    // A new pack price from today on (the price history keeps the old one for earlier days).
    fun changePrice(plan: QuitPlan, packPrice: Double) = viewModelScope.launch {
        planStore.save(plan.copy(packPrice = packPrice))
    }

    // Smoking again: a fresh start, smoke-free from now, with the same habit and price.
    fun newQuitDay(plan: QuitPlan) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        planStore.save(
            plan.copy(
                method = QuitMethod.QUIT_NOW,
                startedAtMillis = now,
                smokeFreeDate = LocalDate.now(),
                paceChanges = emptyList()
            )
        )
    }

    fun setGoal(goal: SavingsGoal) = viewModelScope.launch { goalStore.setGoal(goal) }

    fun removeGoal() = viewModelScope.launch { goalStore.removeGoal() }

    fun completeGoal() = viewModelScope.launch { goalStore.complete() }

    // Moves the target day by the given weeks from today on; earlier days keep their limits.
    fun changePace(plan: QuitPlan, weeks: Int) = viewModelScope.launch {
        planStore.save(plan.withPaceChange(PlanStats.activeDay(plan, System.currentTimeMillis()), weeks))
    }

    fun hidePaceSuggestion(plan: QuitPlan) = viewModelScope.launch {
        settingsStore.hidePaceSuggestionUntil(PlanStats.activeDay(plan, System.currentTimeMillis()).toEpochDay() + 7)
    }

    fun setMilestoneNotifications(on: Boolean) = viewModelScope.launch { settingsStore.setMilestoneNotifications(on) }

    fun setRecapNotifications(on: Boolean) = viewModelScope.launch { settingsStore.setRecapNotifications(on) }

    fun markNotificationPermissionAsked() = viewModelScope.launch { settingsStore.setAskedNotificationPermission() }

    fun exportTo(context: Context, uri: Uri) = viewModelScope.launch {
        backupMessage = try {
            val text = backupManager.export()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
                    ?: throw IOException()
            }
            R.string.backup_exported
        } catch (e: IOException) {
            R.string.backup_export_failed
        }
    }

    fun importFrom(context: Context, uri: Uri) = viewModelScope.launch {
        backupMessage = try {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: throw IOException()
            }
            backupManager.import(text)
            R.string.backup_imported
        } catch (e: InvalidBackupException) {
            R.string.backup_invalid
        } catch (e: IOException) {
            R.string.backup_import_failed
        }
    }

    fun backupMessageShown() {
        backupMessage = null
    }

    fun signOut() {
        viewModelScope.launch { authRepository.logout() }
    }
}
