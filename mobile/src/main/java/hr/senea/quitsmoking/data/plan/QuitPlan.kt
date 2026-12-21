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
    val sleepMinutes: Int = DEFAULT_SLEEP_MINUTES
) {
    fun startDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(startedAtMillis).atZone(zone).toLocalDate()

    // Cigarettes allowed on the given day: GRADUAL steps down once a week; QUIT_NOW is always 0.
    fun dailyLimit(day: LocalDate): Int {
        if (method == QuitMethod.QUIT_NOW || !day.isBefore(smokeFreeDate)) return 0
        val weeks = paceWeeks()
        val week = ((day.toEpochDay() - startDate().toEpochDay()).coerceAtLeast(0) / 7).toInt()
        return weeklyLimits(cigarettesPerDay, weeks).getOrElse(week) { 0 }
    }

    private fun paceWeeks(): Int =
        ((smokeFreeDate.toEpochDay() - startDate().toEpochDay()) / 7).toInt().coerceAtLeast(1)

    companion object {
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
