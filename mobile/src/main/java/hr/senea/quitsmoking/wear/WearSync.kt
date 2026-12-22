package hr.senea.quitsmoking.wear

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import dagger.hilt.android.qualifiers.ApplicationContext
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.Insights
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.widget.WidgetClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

// The phone ↔ watch contract (the watch app has the same constants). The phone is the ground
// truth: it publishes today's state as a data item; the watch sends messages to record a cigarette
// or a resisted craving, and the phone records them like any other.
object WearContract {
    const val PATH_TODAY = "/qs/today"
    const val PATH_SMOKE = "/qs/smoke"
    const val PATH_CRAVING = "/qs/craving"

    const val KEY_HAS_PLAN = "has_plan"
    const val KEY_GRADUAL = "gradual"
    const val KEY_SMOKE_FREE_SINCE = "smoke_free_since"
    const val KEY_SMOKED = "smoked"
    const val KEY_LIMIT = "limit"
    const val KEY_STATUS = "status"
    const val KEY_NEXT_AT = "next_at"
    const val KEY_RESISTED = "resisted"
    const val KEY_UPDATED = "updated"

    const val STATUS_ALLOWED = "allowed"
    const val STATUS_NEXT = "next"
    const val STATUS_DONE = "done"
    const val STATUS_OVER = "over"
    const val STATUS_SMOKE_FREE = "smoke_free"
}

// Publishes today's state to the watch whenever the plan or the record changes, and when a timer
// slot opens (WidgetClock ticks then too).
@Singleton
class WearSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val planStore: QuitPlanStore,
    private val logStore: SmokeLogStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        scope.launch {
            combine(planStore.plan, logStore.log, WidgetClock.now, ::Triple).collectLatest { (plan, log, now) ->
                publish(plan, log, now)
            }
        }
    }

    private suspend fun publish(plan: QuitPlan?, log: SmokeLog, now: Long) {
        val request = PutDataMapRequest.create(WearContract.PATH_TODAY).apply {
            dataMap.putBoolean(WearContract.KEY_HAS_PLAN, plan != null)
            dataMap.putLong(WearContract.KEY_UPDATED, now)
            if (plan != null) {
                val day = PlanStats.activeDay(plan, now)
                val smokeFreeSince = PlanStats.smokeFreeSinceMillis(plan, now)
                val smoked = log.counts[day.toEpochDay()] ?: 0
                val limit = PlanStats.limitFor(plan, day, log.counts)
                dataMap.putBoolean(WearContract.KEY_GRADUAL, plan.method == QuitMethod.GRADUAL)
                dataMap.putLong(WearContract.KEY_SMOKE_FREE_SINCE, smokeFreeSince ?: 0L)
                dataMap.putInt(WearContract.KEY_SMOKED, smoked)
                dataMap.putInt(WearContract.KEY_LIMIT, limit)
                dataMap.putInt(WearContract.KEY_RESISTED, Insights.resisted(log, day, day))
                val pace = if (smokeFreeSince == null) PlanStats.pace(plan, now, log.counts) else null
                dataMap.putString(
                    WearContract.KEY_STATUS,
                    when {
                        smokeFreeSince != null -> WearContract.STATUS_SMOKE_FREE
                        pace is Pace.NextAt -> WearContract.STATUS_NEXT
                        pace == Pace.Allowed -> WearContract.STATUS_ALLOWED
                        smoked > limit -> WearContract.STATUS_OVER
                        else -> WearContract.STATUS_DONE
                    }
                )
                dataMap.putLong(WearContract.KEY_NEXT_AT, (pace as? Pace.NextAt)?.millis ?: 0L)
            }
        }.asPutDataRequest().setUrgent()
        try {
            Wearable.getDataClient(context).putDataItem(request).await()
        } catch (e: Exception) {
            // No watch, or Wearable services unavailable on this phone: nothing to update.
        }
    }
}
