package hr.senea.quitsmoking.data.plan

import hr.senea.quitsmoking.data.log.SmokeEntry
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// A run of cigarettes smoked in quick succession: each one at most GAP_MINUTES (15) after the
// one before.
data class Chain(val startMillis: Long, val endMillis: Long, val size: Int, val triggers: List<Trigger>)

// Chain smoking over a period: how often, how many cigarettes it took, and when and with what
// it tends to happen, plus the same period before it for the trend.
data class ChainStats(
    // Cigarettes with a recorded time in the period.
    val cigarettes: Int,
    val chains: Int,
    // Cigarettes that were part of a chain (the first one of each included).
    val inChains: Int,
    val longest: Int,
    // The hour chains most often start in, and the trigger that most often came with them.
    val peakHour: Int?,
    val topTrigger: Trigger?,
    // The period before, if it had any cigarettes.
    val previousChains: Int?
) {
    val share: Double get() = if (cigarettes > 0) inChains.toDouble() / cigarettes else 0.0
}

object ChainSmoking {
    const val GAP_MINUTES = 15
    const val GAP_MILLIS = GAP_MINUTES * 60_000L

    // Which of these times (in order) came at most GAP after the one before.
    fun chainedIndices(times: List<Long>): Set<Int> =
        times.indices.drop(1).filter { times[it] - times[it - 1] <= GAP_MILLIS }.toSet()

    // The chains among these cigarettes, oldest first.
    fun chains(entries: List<SmokeEntry>): List<Chain> {
        val sorted = entries.sortedBy { it.atMillis }
        val chains = mutableListOf<Chain>()
        var run = mutableListOf<SmokeEntry>()
        fun close() {
            if (run.size >= 2) chains += Chain(run.first().atMillis, run.last().atMillis, run.size, run.mapNotNull { it.trigger })
            run = mutableListOf()
        }
        sorted.forEach { entry ->
            val last = run.lastOrNull()
            if (last != null && entry.atMillis - last.atMillis > GAP_MILLIS) close()
            run += entry
        }
        close()
        return chains
    }

    private fun entriesBetween(log: SmokeLog, from: LocalDate, to: LocalDate): List<SmokeEntry> =
        log.entries.filterKeys { it in from.toEpochDay()..to.toEpochDay() }.values.flatten()

    fun stats(log: SmokeLog, from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): ChainStats {
        val entries = entriesBetween(log, from, to)
        val chains = chains(entries)
        val length = to.toEpochDay() - from.toEpochDay() + 1
        val previous = entriesBetween(log, from.minusDays(length), from.minusDays(1))
        return ChainStats(
            cigarettes = entries.size,
            chains = chains.size,
            inChains = chains.sumOf { it.size },
            longest = chains.maxOfOrNull { it.size } ?: 0,
            peakHour = chains.groupingBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).hour }.eachCount()
                .maxByOrNull { it.value }?.key,
            topTrigger = chains.flatMap { it.triggers }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
            previousChains = previous.takeIf { it.isNotEmpty() }?.let { chains(it).size }
        )
    }
}
