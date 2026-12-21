package hr.senea.quitsmoking.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MAX_ROWS = 8
private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

// A gradual plan week by week: "Week 1 — up to 16 a day" … then the smoke-free day. Used as the
// preview in setup and as the schedule on the Plan tab (there with the current week highlighted).
@Composable
fun WeeklySchedule(
    limits: List<Int>,
    smokeFreeDate: LocalDate,
    modifier: Modifier = Modifier,
    // Zero-based week to highlight, or null.
    currentWeek: Int? = null
) {
    Surface(
        shape = CardDefaults.outlinedShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.setup_pace_preview_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            shownWeeks(limits.size, currentWeek).forEach { week ->
                if (week == null) {
                    ScheduleRow(label = "…", value = "")
                    return@forEach
                }
                val limit = limits[week]
                ScheduleRow(
                    label = stringResource(R.string.setup_pace_preview_week, week + 1),
                    value = pluralStringResource(R.plurals.setup_pace_preview_limit, limit, limit),
                    highlight = week == currentWeek
                )
            }
            ScheduleRow(
                label = smokeFreeDate.format(dateFormatter),
                value = stringResource(R.string.setup_pace_preview_smoke_free),
                highlight = currentWeek == null,
                accent = true
            )
        }
    }
}

// Which week rows to show (null = an "…" gap). Long plans would make a very tall list, so they
// show the first three weeks, the current week, and the last two.
private fun shownWeeks(count: Int, currentWeek: Int?): List<Int?> {
    if (count <= MAX_ROWS) return (0 until count).toList()
    val keep = (setOf(0, 1, 2, count - 2, count - 1) + listOfNotNull(currentWeek?.takeIf { it in 0 until count }))
        .sorted()
    return buildList {
        keep.forEachIndexed { i, week ->
            if (i > 0 && week != keep[i - 1] + 1) add(null)
            add(week)
        }
    }
}

@Composable
private fun ScheduleRow(label: String, value: String, highlight: Boolean = false, accent: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val weight = if (highlight || accent) FontWeight.SemiBold else FontWeight.Normal
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlight) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = weight,
            color = when {
                accent -> colors.primary
                highlight -> colors.onSurface
                else -> Color.Unspecified
            }
        )
    }
}
