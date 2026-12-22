package hr.senea.quitsmoking.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import dagger.hilt.android.AndroidEntryPoint
import hr.senea.quitsmoking.data.log.CravingEntry
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

// Records what the watch sends: a cigarette (confirmed on the watch) or a resisted craving. The
// message carries the time it happened on the watch; it's kept unless it's in the future.
@AndroidEntryPoint
class PhoneWearListenerService : WearableListenerService() {

    @Inject lateinit var planStore: QuitPlanStore
    @Inject lateinit var logStore: SmokeLogStore

    override fun onMessageReceived(event: MessageEvent) {
        val now = System.currentTimeMillis()
        val at = event.data.decodeToString().toLongOrNull()?.coerceAtMost(now) ?: now
        // Called on a background thread; the writes are quick.
        runBlocking {
            val plan = planStore.plan.first() ?: return@runBlocking
            val day = PlanStats.activeDay(plan, at)
            when (event.path) {
                WearContract.PATH_SMOKE -> {
                    if (plan.method == QuitMethod.GRADUAL && PlanStats.smokeFreeSinceMillis(plan, at) == null) {
                        logStore.add(day, PlanStats.newEntry(plan, at))
                    }
                }
                WearContract.PATH_CRAVING -> logStore.addCraving(day, CravingEntry(at))
            }
        }
    }
}
