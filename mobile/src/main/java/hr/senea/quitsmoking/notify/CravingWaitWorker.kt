package hr.senea.quitsmoking.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import hr.senea.quitsmoking.data.plan.CravingWait
import hr.senea.quitsmoking.widget.widgetStores
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "craving_wait"
private const val KEY_STARTED = "started"

// Ten minutes after "wait it out" started: asks whether the craving passed, unless the user has
// already answered in the app.
class CravingWaitWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val started = inputData.getLong(KEY_STARTED, 0L)
        val settings = widgetStores(applicationContext).settingsStore().settings.first()
        if (started > 0 && settings.cravingWaitStartedAt == started) Notifications.postWaitDone(applicationContext)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context, startedAtMillis: Long) {
            val delay = (startedAtMillis + CravingWait.MILLIS - System.currentTimeMillis()).coerceAtLeast(0)
            val request = OneTimeWorkRequestBuilder<CravingWaitWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_STARTED to startedAtMillis))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            Notifications.cancelWaitDone(context)
        }
    }
}
