package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeLog
import java.time.LocalDate
import java.time.ZoneId

// How a day went, for the calendar grid.
enum class DayMark {
    // Cutting down: within the day's limit (nothing recorded counts as nothing smoked).
    WITHIN_LIMIT,

    // Cutting down: over the limit.
    OVER_LIMIT,

    // After quitting: no cigarette.
    SMOKE_FREE,

    // After quitting: smoked (a slip).
    SLIP
}

data class CalendarDay(
    val day: LocalDate,
    val mark: DayMark,
    // Cigarettes that day (slips, after quitting).
    val smoked: Int,
    // The day's limit while cutting down; null after quitting.
    val limit: Int?,
    // Today is still going.
    val isToday: Boolean
)

object PlanCalendar {
    // Every day from the plan's start to today, oldest first.
    fun days(plan: QuitPlan, nowMillis: Long, log: SmokeLog, zone: ZoneId = ZoneId.systemDefault()): List<CalendarDay> {
        val today = PlanStats.activeDay(plan, nowMillis, zone)
        val counts = log.counts
        val quitMillis = PlanStats.smokeFreeSinceMillis(plan, nowMillis, zone)
        val slips = quitMillis?.let { SmokeFree.slipsByDay(plan, it, log) }.orEmpty()
        val quitDay = plan.smokeFreeDate.takeIf { plan.method == QuitMethod.GRADUAL } ?: plan.startDate(zone)
        return generateSequence(plan.startDate(zone)) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { day ->
            if (quitMillis != null && !day.isBefore(quitDay)) {
                val smoked = slips[day.toEpochDay()] ?: 0
                CalendarDay(day, if (smoked > 0) DayMark.SLIP else DayMark.SMOKE_FREE, smoked, null, day == today)
            } else {
                val smoked = counts[day.toEpochDay()] ?: 0
                val limit = PlanStats.limitFor(plan, day, counts, zone)
                CalendarDay(day, if (smoked > limit) DayMark.OVER_LIMIT else DayMark.WITHIN_LIMIT, smoked, limit, day == today)
            }
        }.toList()
    }
}
