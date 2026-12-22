package hr.senea.quitsmoking.data.plan

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil

enum class QuitMethod {
    // Stop completely from a single day.
    QUIT_NOW,

    // Lower the daily limit week by week until it reaches zero.
    GRADUAL
}

// The user's plan, as chosen in setup. Kept on the device; an account is only needed later, to
// back it up online.
data class QuitPlan(
    val method: QuitMethod,
    val cigarettesPerDay: Int,
    val cigarettesPerPack: Int,
    // Null when the user skipped it; money-saved figures are hidden then.
    val packPrice: Double?,
    // ISO 4217 code (e.g. "EUR") the price is in; chosen by the user, never guessed from locale.
    val currencyCode: String?,
    // QUIT_NOW: the moment the user stopped. GRADUAL: when the plan began.
    val startedAtMillis: Long,
    // QUIT_NOW: the day the user stopped. GRADUAL: the target day, from which the limit is zero.
    val smokeFreeDate: LocalDate,
    // GRADUAL: usual waking hours, in minutes after midnight. The day's cigarettes are spread
    // evenly across them (see PlanStats.pace). Bedtime may be after midnight (e.g. 01:00).
    val wakeMinutes: Int = DEFAULT_WAKE_MINUTES,
    val sleepMinutes: Int = DEFAULT_SLEEP_MINUTES,
    // GRADUAL: times the pace was changed after setup, oldest first (see PaceChange).
    val paceChanges: List<PaceChange> = emptyList()
) {
    fun startDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(startedAtMillis).atZone(zone).toLocalDate()

    // Cigarettes allowed on the given day: GRADUAL steps down once a week; QUIT_NOW is always 0.
    // Before the first pace change, the original schedule (towards the target day it had then);
    // from a change on, a fresh step-down from that day's limit to the target day it set. Past
    // days therefore keep the limits they had.
    fun dailyLimit(day: LocalDate): Int {
        if (method == QuitMethod.QUIT_NOW || !day.isBefore(smokeFreeDate)) return 0
        val changeIndex = paceChanges.indexOfLast { !day.isBefore(it.fromDay) }
        if (changeIndex < 0) {
            val end = paceChanges.firstOrNull()?.previousSmokeFreeDate ?: smokeFreeDate
            val weeks = ((end.toEpochDay() - startDate().toEpochDay()) / 7).toInt().coerceAtLeast(1)
            val week = ((day.toEpochDay() - startDate().toEpochDay()).coerceAtLeast(0) / 7).toInt()
            return weeklyLimits(cigarettesPerDay, weeks).getOrElse(week) { 0 }
        }
        val change = paceChanges[changeIndex]
        val end = paceChanges.getOrNull(changeIndex + 1)?.previousSmokeFreeDate ?: smokeFreeDate
        val weeks = ceil((end.toEpochDay() - change.fromDay.toEpochDay()) / 7.0).toInt().coerceAtLeast(1)
        val week = ((day.toEpochDay() - change.fromDay.toEpochDay()) / 7).toInt()
        return ceil(change.startLimit * (weeks - week).coerceAtLeast(0) / weeks.toDouble()).toInt()
    }

    // The plan with its target day moved by the given number of weeks (later when positive),
    // starting a fresh step-down from today's limit. Earlier days keep their limits.
    fun withPaceChange(today: LocalDate, weeks: Int): QuitPlan = copy(
        smokeFreeDate = smokeFreeDate.plusWeeks(weeks.toLong()),
        paceChanges = paceChanges + PaceChange(
            fromDay = today,
            startLimit = dailyLimit(today),
            previousSmokeFreeDate = smokeFreeDate
        )
    )

    // The limit at the start of each week until the target day (for the schedule list).
    fun weekLimits(zone: ZoneId = ZoneId.systemDefault()): List<Int> {
        val start = startDate(zone)
        return generateSequence(0) { it + 1 }
            .map { start.plusWeeks(it.toLong()) }
            .takeWhile { it.isBefore(smokeFreeDate) }
            .map { dailyLimit(it) }
            .toList()
    }

    companion object {
        fun encodePaceChanges(changes: List<PaceChange>): String = changes.joinToString(",") {
            "${it.fromDay.toEpochDay()};${it.startLimit};${it.previousSmokeFreeDate.toEpochDay()}"
        }

        fun decodePaceChanges(value: String?): List<PaceChange> = value.orEmpty().split(',').mapNotNull { item ->
            val parts = item.split(';')
            PaceChange(
                fromDay = LocalDate.ofEpochDay(parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null),
                startLimit = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null,
                previousSmokeFreeDate = LocalDate.ofEpochDay(parts.getOrNull(2)?.toLongOrNull() ?: return@mapNotNull null)
            )
        }

        const val DEFAULT_WAKE_MINUTES = 7 * 60
        const val DEFAULT_SLEEP_MINUTES = 23 * 60

        // Evenly spaced steps from today's amount down to zero, one per week. With 20 a day over
        // 4 weeks: 16, 12, 8, 4, and then zero from the target day on.
        fun weeklyLimits(cigarettesPerDay: Int, weeks: Int): List<Int> =
            (0 until weeks).map { week ->
                ceil(cigarettesPerDay * (weeks - week) / (weeks + 1.0)).toInt()
            }
    }
}

// A change of pace after setup: from fromDay, the limit steps down from startLimit (that day's
// limit at the time) to zero by the plan's new target day. previousSmokeFreeDate is the target
// day before the change, which the schedule before it still runs towards.
data class PaceChange(val fromDay: LocalDate, val startLimit: Int, val previousSmokeFreeDate: LocalDate)
