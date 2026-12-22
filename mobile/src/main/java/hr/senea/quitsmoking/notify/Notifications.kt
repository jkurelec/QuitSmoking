package hr.senea.quitsmoking.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import hr.senea.quitsmoking.MainActivity
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.CravingWait
import hr.senea.quitsmoking.data.plan.HealthMilestone
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.ReachedMilestone
import hr.senea.quitsmoking.data.plan.WeekRecap
import hr.senea.quitsmoking.ui.common.formatMoney
import java.text.NumberFormat

// Milestone and weekly-recap notifications. Nothing here ever nudges towards smoking: no "you can
// have one now", only progress.
object Notifications {
    private const val CHANNEL_MILESTONES = "milestones"
    private const val CHANNEL_RECAP = "recap"
    private const val CHANNEL_CRAVING = "craving"
    private const val RECAP_ID = 1
    private const val WAIT_ID = 2

    // Which tab a notification opens (read by MainActivity).
    const val EXTRA_TAB = "open_tab"
    const val TAB_TODAY = "today"
    const val TAB_STATS = "stats"

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MILESTONES, context.getString(R.string.notify_channel_milestones), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.notify_channel_milestones_description) }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RECAP, context.getString(R.string.notify_channel_recap), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.notify_channel_recap_description) }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_CRAVING, context.getString(R.string.notify_channel_craving), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = context.getString(R.string.notify_channel_craving_description) }
        )
    }

    // The end of a "wait it out": asks whether the craving passed (never suggests smoking).
    fun postWaitDone(context: Context) {
        post(
            context, CHANNEL_CRAVING, WAIT_ID,
            context.resources.getQuantityString(R.plurals.notify_wait_title, CravingWait.MINUTES, CravingWait.MINUTES),
            context.getString(R.string.notify_wait_body), TAB_TODAY
        )
    }

    fun cancelWaitDone(context: Context) = NotificationManagerCompat.from(context).cancel(WAIT_ID)

    fun postMilestone(context: Context, plan: QuitPlan, milestone: ReachedMilestone) {
        val (title, body) = when (milestone) {
            is ReachedMilestone.Health -> context.getString(R.string.notify_health_title, context.getString(healthWhen(milestone.milestone))) to
                context.getString(healthBenefit(milestone.milestone))
            is ReachedMilestone.Money -> context.getString(
                R.string.notify_money_title,
                formatMoney(milestone.amount.toDouble(), plan.currencyCode, wholeUnits = true)
            ) to context.resources.getQuantityString(R.plurals.notify_money_body, plan.cigarettesPerDay, plan.cigarettesPerDay)
            is ReachedMilestone.Streak -> context.resources.getQuantityString(
                if (plan.method == hr.senea.quitsmoking.data.plan.QuitMethod.GRADUAL && plan.smokeFreeDate.isAfter(java.time.LocalDate.now()))
                    R.plurals.notify_streak_title else R.plurals.notify_smoke_free_days_title,
                milestone.days, milestone.days
            ) to context.getString(R.string.notify_streak_body)
            is ReachedMilestone.Resisted -> context.resources.getQuantityString(R.plurals.notify_resisted_title, milestone.count, milestone.count) to
                context.getString(R.string.notify_resisted_body)
        }
        post(context, CHANNEL_MILESTONES, milestone.id.hashCode(), title, body, TAB_TODAY)
    }

    fun postRecap(context: Context, plan: QuitPlan, recap: WeekRecap) {
        val average = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(recap.averagePerDay)
        val parts = mutableListOf<String>()
        if (recap.limitTotal != null && recap.daysWithinLimit != null) {
            parts += context.resources.getQuantityString(R.plurals.notify_recap_cutting_down, recap.days, average, recap.daysWithinLimit, recap.days)
        }
        if (recap.smokeFreeDays != null) {
            parts += context.resources.getQuantityString(R.plurals.notify_recap_smoke_free, recap.days, recap.smokeFreeDays, recap.days)
        }
        recap.notSpent?.takeIf { it > 0.005 }?.let {
            parts += context.getString(R.string.notify_recap_money, formatMoney(it, plan.currencyCode))
        }
        if (recap.resisted > 0) {
            parts += context.resources.getQuantityString(R.plurals.notify_recap_resisted, recap.resisted, recap.resisted)
        }
        post(context, CHANNEL_RECAP, RECAP_ID, context.getString(R.string.notify_recap_title), parts.joinToString(" "), TAB_STATS)
    }

    private fun post(context: Context, channel: String, id: Int, title: String, body: String, tab: String) {
        if (!canPost(context)) return
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_quit)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission withdrawn in the meantime.
        }
    }

    fun healthWhen(milestone: HealthMilestone): Int = when (milestone) {
        HealthMilestone.MINUTES_20 -> R.string.health_20_min_when
        HealthMilestone.HOURS_12 -> R.string.health_12_h_when
        HealthMilestone.WEEKS_12 -> R.string.health_12_w_when
        HealthMilestone.MONTHS_9 -> R.string.health_9_m_when
        HealthMilestone.YEAR_1 -> R.string.health_1_y_when
        HealthMilestone.YEARS_5 -> R.string.health_5_y_when
        HealthMilestone.YEARS_10 -> R.string.health_10_y_when
        HealthMilestone.YEARS_15 -> R.string.health_15_y_when
    }

    fun healthBenefit(milestone: HealthMilestone): Int = when (milestone) {
        HealthMilestone.MINUTES_20 -> R.string.health_20_min
        HealthMilestone.HOURS_12 -> R.string.health_12_h
        HealthMilestone.WEEKS_12 -> R.string.health_12_w
        HealthMilestone.MONTHS_9 -> R.string.health_9_m
        HealthMilestone.YEAR_1 -> R.string.health_1_y
        HealthMilestone.YEARS_5 -> R.string.health_5_y
        HealthMilestone.YEARS_10 -> R.string.health_10_y
        HealthMilestone.YEARS_15 -> R.string.health_15_y
    }
}
