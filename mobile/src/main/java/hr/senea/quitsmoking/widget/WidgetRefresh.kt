package hr.senea.quitsmoking.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import hr.senea.quitsmoking.notify.MilestoneWorker
import hr.senea.quitsmoking.notify.Notifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

// The time the widget is drawn for. A running widget session only recomposes when its state
// changes, so moving the clock forward is how a time-based refresh reaches it.
object WidgetClock {
    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now

    fun tick() {
        _now.value = System.currentTimeMillis()
    }
}

// Wakes the widget when its text would change on its own: when the next cigarette is allowed,
// and when a new day starts. Inexact (Android may delay it a few minutes), so no exact-alarm
// permission is needed; the widget shows the clock time, so a late refresh is still correct.
object WidgetAlarm {
    private const val WINDOW_MILLIS = 60_000L

    suspend fun scheduleNext(context: Context, plan: QuitPlan?, logs: Map<Long, Int>) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WidgetTickReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val now = System.currentTimeMillis()
        val hasWidgets = hasAnyWidget(context)
        if (!hasWidgets || plan == null || plan.method != QuitMethod.GRADUAL ||
            PlanStats.smokeFreeSinceMillis(plan, now) != null
        ) {
            alarmManager.cancel(intent)
            return
        }
        val nextDay = PlanStats.nextDayStartMillis(plan, now)
        val at = when (val pace = PlanStats.pace(plan, now, logs)) {
            is Pace.NextAt -> minOf(pace.millis, nextDay)
            else -> nextDay
        }
        alarmManager.setWindow(AlarmManager.RTC, at, WINDOW_MILLIS, intent)
    }
}

// Alarm (and clock / time-zone change) handler: redraw the widget and set the next alarm.
class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Our own alarm carries no action; otherwise only clock and time-zone changes.
        when (intent.action) {
            null, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Unit
            else -> return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetClock.tick()
                updateAllWidgets(context)
                val stores = widgetStores(context)
                WidgetAlarm.scheduleNext(context, stores.planStore().plan.first(), stores.smokeLogStore().counts.first())
            } finally {
                pending.finish()
            }
        }
    }
}

// Keeps the widget in step with the app: whenever the plan or the log changes (a cigarette
// logged in the app or from the widget, a plan edited), redraw it and reset its alarm.
@Singleton
class WidgetSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val planStore: QuitPlanStore,
    private val logStore: SmokeLogStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        Notifications.createChannels(context)
        scope.launch {
            combine(planStore.plan, logStore.counts, ::Pair).collectLatest { (plan, logs) ->
                WidgetClock.tick()
                updateAllWidgets(context)
                WidgetAlarm.scheduleNext(context, plan, logs)
            }
        }
        // Milestones: check whenever the record changes (a resisted craving can reach one), which
        // also schedules the next check.
        scope.launch {
            combine(planStore.plan, logStore.log, ::Pair).collectLatest { (plan, _) ->
                if (plan != null) MilestoneWorker.checkNow(context)
            }
        }
    }
}
