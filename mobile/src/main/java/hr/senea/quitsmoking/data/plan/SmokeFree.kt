package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeLog
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

// Where someone who has quit stands. A slip is any smoking after the quit day: it's recorded
// honestly, but it doesn't wipe out the time smoke-free. Smoking on 7 days in a row is the usual
// research definition of relapse (Hughes et al., "Measures of abstinence in clinical trials",
// Nicotine & Tobacco Research, 2003); slips on several days of one week are the warning sign
// before that.
enum class CleanState {
    // No slip in the last two weeks.
    CLEAN,

    // A recent slip, but no pattern.
    SLIPPED,

    // Smoking on AT_RISK_DAYS or more of the last 7 days.
    AT_RISK,

    // Smoking every day for SMOKING_AGAIN_DAYS days in a row.
    SMOKING_AGAIN
}

data class SmokeFreeStatus(
    // When smoke-free began: the quit moment, or the start of the smoke-free day.
    val quitMillis: Long,
    val quitDay: LocalDate,
    // Cigarettes since quitting, and on how many days.
    val slips: Int,
    val slipDays: Int,
    // The latest slip with a time; null without any.
    val lastSlipMillis: Long?,
    // Days with smoking among the last 7 (today included), and how many of them in a row up to
    // today (or yesterday, while today is still clean).
    val smokingDaysLastWeek: Int,
    val smokingDaysInARow: Int,
    val state: CleanState
) {
    // The clean clock: since the last cigarette, or since quitting.
    val cleanSinceMillis: Long get() = max(quitMillis, lastSlipMillis ?: quitMillis)
}

object SmokeFree {
    const val SMOKING_AGAIN_DAYS = 7
    const val AT_RISK_DAYS = 3
    const val RECENT_SLIP_DAYS = 14

    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    // Null while still cutting down.
    fun status(plan: QuitPlan, nowMillis: Long, log: SmokeLog, zone: ZoneId = ZoneId.systemDefault()): SmokeFreeStatus? {
        val quit = PlanStats.smokeFreeSinceMillis(plan, nowMillis, zone) ?: return null
        val slips = slipsByDay(plan, quit, log)
        val today = PlanStats.activeDay(plan, nowMillis, zone).toEpochDay()
        val lastWeek = (today - 6)..today
        var inARow = 0
        var day = if (today in slips) today else today - 1
        while (day in slips) {
            inARow++
            day--
        }
        val daysLastWeek = slips.keys.count { it in lastWeek }
        val lastSlipDay = slips.keys.maxOrNull()
        val lastSlip = slips.keys.flatMap { log.entries[it].orEmpty() }.map { it.atMillis }.filter { it >= quit }.maxOrNull()
        return SmokeFreeStatus(
            quitMillis = quit,
            quitDay = plan.smokeFreeDate,
            slips = slips.values.sum(),
            slipDays = slips.size,
            lastSlipMillis = lastSlip,
            smokingDaysLastWeek = daysLastWeek,
            smokingDaysInARow = inARow,
            state = when {
                inARow >= SMOKING_AGAIN_DAYS -> CleanState.SMOKING_AGAIN
                daysLastWeek >= AT_RISK_DAYS -> CleanState.AT_RISK
                lastSlipDay != null && lastSlipDay > today - RECENT_SLIP_DAYS -> CleanState.SLIPPED
                else -> CleanState.CLEAN
            }
        )
    }

    // Cigarettes after quitting, per day (only days with any).
    internal fun slipsByDay(plan: QuitPlan, quitMillis: Long, log: SmokeLog): Map<Long, Int> {
        val quitDay = plan.smokeFreeDate.toEpochDay()
        return log.counts.keys.filter { it >= quitDay }.associateWith { day ->
            val entries = log.entries[day].orEmpty()
            // Old untimed counts on a smoke-free day are slips too.
            entries.count { it.atMillis >= quitMillis } + max(0, (log.counts[day] ?: 0) - entries.size)
        }.filterValues { it > 0 }
    }

    // When the clock for a health benefit started. The first hours (heart rate, carbon monoxide)
    // start again with every cigarette; the longer-term ones count from the quit day, as long as
    // slips stay slips. Once smoking again, everything counts from the last cigarette.
    fun healthStartMillis(status: SmokeFreeStatus, milestone: HealthMilestone): Long =
        if (milestone.afterMillis <= DAY_MILLIS || status.state == CleanState.SMOKING_AGAIN) status.cleanSinceMillis
        else status.quitMillis

    // The longest stretch without a cigarette since quitting, in whole days (the current one included).
    fun longestCleanDays(status: SmokeFreeStatus, nowMillis: Long, slipTimes: List<Long>): Int {
        var previous = status.quitMillis
        var longest = 0L
        (slipTimes.filter { it >= status.quitMillis }.sorted() + nowMillis).forEach { time ->
            longest = max(longest, time - previous)
            previous = time
        }
        return (longest / DAY_MILLIS).toInt()
    }
}
