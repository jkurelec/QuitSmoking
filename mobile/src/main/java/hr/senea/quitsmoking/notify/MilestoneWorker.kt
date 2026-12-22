package hr.senea.quitsmoking.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.plan.Insights
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.widget.widgetStores
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "milestones"
private const val CHECK_EVERY_MILLIS = 6 * 60 * 60 * 1000L
private val RECAP_TIME: LocalTime = LocalTime.of(9, 0)

// Announces milestones reached since the last run and, on Monday mornings, last week's recap; then
// schedules itself for the next thing due (the next health milestone, the next recap, or a
// regular check). Each milestone is announced once; on a new plan, those already behind the user
// are marked announced without a burst of notifications.
class MilestoneWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val stores = widgetStores(applicationContext)
        val plan = stores.planStore().plan.first() ?: return Result.success()
        val log = stores.smokeLogStore().log.first()
        val prices = stores.planStore().prices.first()
        val settings = stores.settingsStore().settings.first()
        val now = System.currentTimeMillis()

        val reached = Insights.reachedMilestones(plan, now, log, prices)
        if (settings.announcedForPlan != plan.startedAtMillis) {
            stores.settingsStore().markAnnounced(reached.map { it.id }, forPlan = plan.startedAtMillis)
        } else {
            val fresh = reached.filter { it.id !in settings.announced }
            if (fresh.isNotEmpty()) {
                // Several at once (e.g. after a while offline): only the last few, not a pile.
                if (settings.milestoneNotifications) {
                    fresh.takeLast(2).forEach { Notifications.postMilestone(applicationContext, plan, it) }
                }
                stores.settingsStore().markAnnounced(fresh.map { it.id })
            }
        }

        val weekStart = Insights.lastWeekStart(plan, now)
        if (settings.recapAnnouncedWeek < weekStart.toEpochDay() && now >= recapTime(weekStart.plusWeeks(1))) {
            val recap = Insights.lastWeekRecap(plan, now, log, prices)
            if (recap != null && settings.recapNotifications) Notifications.postRecap(applicationContext, plan, recap)
            stores.settingsStore().setRecapAnnounced(weekStart.toEpochDay())
        }

        schedule(applicationContext, plan, log, now)
        return Result.success()
    }

    companion object {
        // When the next run should happen, and queue it (replacing any queued run).
        fun schedule(context: Context, plan: QuitPlan, log: SmokeLog, nowMillis: Long = System.currentTimeMillis()) {
            val nextMonday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            val thisMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val recap = recapTime(thisMonday).takeIf { it > nowMillis } ?: recapTime(nextMonday)
            val next = listOfNotNull(
                Insights.nextHealthMilestoneMillis(plan, nowMillis, log),
                recap,
                nowMillis + CHECK_EVERY_MILLIS
            ).min()
            val request = OneTimeWorkRequestBuilder<MilestoneWorker>()
                .setInitialDelay((next - nowMillis).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        // Runs a check now (e.g. right after a craving is recorded, for the resisted milestones).
        fun checkNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<MilestoneWorker>().build()
            )
        }

        private fun recapTime(monday: LocalDate): Long =
            monday.atTime(RECAP_TIME).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
