package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.ChainSmoking
import hr.senea.quitsmoking.data.plan.TimedCigarette
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.rememberClockFormatter
import hr.senea.quitsmoking.ui.theme.StatusCritical

// How a cigarette went against the timer. Each has its own color and icon, so it never rests on
// color alone. label counts them ("5 on time"); word names one ("on time").
enum class CigaretteKind(val icon: ImageVector?, val label: Int, val word: Int) {
    ON_TIME(Icons.Outlined.Check, R.string.cigarettes_on_time, R.string.widget_entry_on_time),
    EARLY(Icons.Outlined.Schedule, R.string.cigarettes_early, R.string.widget_entry_early),
    OVER(Icons.Outlined.PriorityHigh, R.string.cigarettes_over, R.string.widget_entry_over),
    // After quitting there's no timer: just when it was.
    SLIP(null, R.string.cigarettes_slip, R.string.cigarettes_slip);

    companion object {
        fun of(cigarette: TimedCigarette) = when {
            cigarette.overLimit -> OVER
            cigarette.early -> EARLY
            else -> ON_TIME
        }
    }
}

@Composable
private fun CigaretteKind.color(): Color = when (this) {
    CigaretteKind.ON_TIME -> MaterialTheme.colorScheme.primary
    CigaretteKind.EARLY -> MaterialTheme.colorScheme.tertiary
    CigaretteKind.OVER -> StatusCritical
    CigaretteKind.SLIP -> MaterialTheme.colorScheme.onSurfaceVariant
}

// Today's cigarettes while cutting down: how many on time, early and over, and each one's time.
@Composable
fun TodayCigarettesCard(cigarettes: List<TimedCigarette>) {
    if (cigarettes.isEmpty()) return
    InfoCard(modifier = Modifier.fillMaxWidth().testTag("today_cigarettes")) {
        Text(text = stringResource(R.string.cigarettes_today_title), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        CigaretteTimes(cigarettes)
    }
}

// A day's cigarettes in time order: the counts by kind (which doubles as the legend), then a
// chip per cigarette with its time. Cigarettes smoked back to back (each at most 15 minutes
// after the one before) are kept together in one outlined group, linked, so a run never splits
// across lines. After quitting (slips), there's no timer: just the times.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CigaretteTimes(cigarettes: List<TimedCigarette>, afterQuit: Boolean = false) {
    if (cigarettes.isEmpty()) return
    val clock = rememberClockFormatter()
    val kinds = cigarettes.map { if (afterQuit) CigaretteKind.SLIP else CigaretteKind.of(it) }
    val chained = ChainSmoking.chainedIndices(cigarettes.map { it.atMillis })
    // Runs of cigarettes: a new one starts with each cigarette that isn't back to back.
    val runs = mutableListOf<MutableList<Int>>()
    cigarettes.indices.forEach { index -> if (index in chained) runs.last() += index else runs += mutableListOf(index) }
    val chains = runs.count { it.size > 1 }
    if (!afterQuit || chains > 0) {
        CigaretteSummary(
            onTime = kinds.count { it == CigaretteKind.ON_TIME },
            early = kinds.count { it == CigaretteKind.EARLY },
            over = kinds.count { it == CigaretteKind.OVER },
            chains = chains
        )
        Spacer(modifier = Modifier.height(10.dp))
    }
    @Composable
    fun chip(index: Int) = TimeChip(clock.ofMillis(cigarettes[index].atMillis), kinds[index], chained = index in chained)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        runs.forEach { run ->
            if (run.size == 1) chip(run.single()) else ChainGroup { run.forEachIndexed { position, index ->
                if (position > 0) LinkMark()
                chip(index)
            } }
        }
    }
}

// "5 on time · 2 early · 1 over the limit · back to back twice", each with its icon; what's
// zero is left out.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CigaretteSummary(onTime: Int, early: Int, over: Int, chains: Int = 0) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(CigaretteKind.ON_TIME to onTime, CigaretteKind.EARLY to early, CigaretteKind.OVER to over)
            .filter { it.second > 0 }
            .forEach { (kind, count) -> SummaryItem(kind.icon, kind.color(), stringResource(kind.label, count)) }
        if (chains > 0) {
            SummaryItem(Icons.Outlined.Link, MaterialTheme.colorScheme.onSurfaceVariant, pluralStringResource(R.plurals.cigarettes_chains, chains, chains))
        }
    }
}

@Composable
private fun SummaryItem(icon: ImageVector?, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp)) }
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// A run of back-to-back cigarettes, outlined as one; it wraps inside itself only if it's wider
// than the whole line.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChainGroup(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .padding(3.dp)
    ) { content() }
}

@Composable
private fun LinkMark() {
    Icon(Icons.Outlined.Link, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
}

@Composable
private fun TimeChip(time: String, kind: CigaretteKind, chained: Boolean) {
    val color = kind.color()
    val word = stringResource(kind.word)
    val description = if (chained) stringResource(R.string.cigarettes_chip_description_chained, time, word, stringResource(R.string.cigarettes_chained_word))
    else stringResource(R.string.cigarettes_chip_description, time, word)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        kind.icon?.let {
            Icon(it, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(text = time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
