package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.log.SmokeLog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

// "Wait it out": when a craving hits, wait 10 minutes before deciding. Cravings usually fade in
// that time; if it passed, it counts as resisted.
object CravingWait {
    const val MINUTES = 10
    const val MILLIS = MINUTES * 60_000L

    // A finished wait nobody answered stops showing after this long.
    const val FORGET_AFTER_MILLIS = 2 * 60 * 60_000L

    sealed interface State {
        data object None : State
        data class Waiting(val remainingMillis: Long) : State
        data object Done : State
    }

    // startedAtMillis: 0 (or less) when not waiting.
    fun state(startedAtMillis: Long, nowMillis: Long): State {
        if (startedAtMillis <= 0 || nowMillis < startedAtMillis) return State.None
        val elapsed = nowMillis - startedAtMillis
        return when {
            elapsed < MILLIS -> State.Waiting(MILLIS - elapsed)
            elapsed < FORGET_AFTER_MILLIS -> State.Done
            else -> State.None
        }
    }
}

// Nicotine replacement use for one week (Monday first).
data class NrtWeek(val weekStart: LocalDate, val counts: Map<NrtType, Int>) {
    val total: Int get() = counts.values.sum()
}

object NrtStats {
    fun onDay(log: SmokeLog, day: LocalDate): Map<NrtType, Int> =
        log.nrt[day.toEpochDay()].orEmpty().groupingBy { it.type }.eachCount()

    // The last `weeks` weeks (this one included, so far), oldest first.
    fun weeks(log: SmokeLog, today: LocalDate, weeks: Int = 4): List<NrtWeek> {
        val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (weeks - 1 downTo 0).map { back ->
            val start = thisWeek.minusWeeks(back.toLong())
            val range = start.toEpochDay()..start.plusDays(6).toEpochDay()
            NrtWeek(start, log.nrt.filterKeys { it in range }.values.flatten().groupingBy { it.type }.eachCount())
        }
    }

    // Types used in these weeks, most used first.
    fun typesUsed(weeks: List<NrtWeek>): List<NrtType> =
        NrtType.entries.filter { type -> weeks.any { (it.counts[type] ?: 0) > 0 } }
            .sortedByDescending { type -> weeks.sumOf { it.counts[type] ?: 0 } }
}

// A typed amount ("5,50", "5.50" or "€5.50" in the device's style); null if it isn't one.
fun parseAmount(text: String, format: java.text.NumberFormat? = null): Double? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    trimmed.replace(',', '.').toDoubleOrNull()?.let { return it }
    return format?.let { runCatching { it.parse(trimmed)?.toDouble() }.getOrNull() }
}
