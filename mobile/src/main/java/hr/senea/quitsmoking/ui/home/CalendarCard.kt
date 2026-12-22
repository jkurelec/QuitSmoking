package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.ui.common.currentLocale
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.CalendarDay
import hr.senea.quitsmoking.data.plan.DayMark
import hr.senea.quitsmoking.data.plan.TimedCigarette
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.theme.StatusCritical
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

private const val MONTHS_SHOWN = 3

// Every day of the plan as a colored square, a month at a time (newest first): smoke-free,
// within the limit (lighter the closer to it), over the limit, or a slip. Tapping a square says
// what that day was, with that day's cigarettes and their times.
@Composable
fun CalendarCard(days: List<CalendarDay>, cigarettesOn: (LocalDate) -> List<TimedCigarette> = { emptyList() }) {
    if (days.isEmpty()) return
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val byDay = days.associateBy { it.day }
    val months = days.map { YearMonth.from(it.day) }.distinct().sortedDescending()
    val shown = if (showAll) months else months.take(MONTHS_SHOWN)

    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.calendar_title), style = MaterialTheme.typography.titleMedium)
        val selected = selectedDay?.let { byDay[LocalDate.ofEpochDay(it)] }
        Text(
            text = selected?.let { dayDescription(it) } ?: stringResource(R.string.calendar_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (selected != null && selected.smoked > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            CigaretteTimes(cigarettesOn(selected.day), afterQuit = selected.mark == DayMark.SLIP)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Legend(days.map { it.mark }.toSet())
        shown.forEach { month ->
            Spacer(modifier = Modifier.height(16.dp))
            MonthGrid(month, byDay, selectedDay) { selectedDay = if (selectedDay == it) null else it }
        }
        if (months.size > MONTHS_SHOWN) {
            TextButton(onClick = { showAll = !showAll }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(if (showAll) R.string.calendar_show_less else R.string.calendar_show_all))
            }
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, byDay: Map<LocalDate, CalendarDay>, selectedDay: Long?, onSelect: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val locale = currentLocale()
    Text(
        text = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) },
        style = MaterialTheme.typography.labelLarge,
        color = colors.onSurface
    )
    Spacer(modifier = Modifier.height(6.dp))
    // Weeks start on Monday, like the weekly recap.
    Row(modifier = Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach { weekday ->
            Text(
                text = weekday.getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
    val first = month.atDay(1)
    val cells: List<LocalDate?> = List(first.dayOfWeek.value - 1) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    cells.chunked(7).forEach { week ->
        Row(modifier = Modifier.fillMaxWidth()) {
            (0 until 7).forEach { index ->
                val date = week.getOrNull(index)
                Box(modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                    if (date != null) DayCell(date, byDay[date], selectedDay == date.toEpochDay(), onSelect)
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, day: CalendarDay?, selected: Boolean, onSelect: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    // Days outside the plan (before it, or still to come) are faint outlines.
    val fill = day?.let { markColor(it) } ?: colors.surfaceVariant.copy(alpha = 0.35f)
    val label = if (day == null) Color.Transparent
    else if (fill.luminance() > 0.4f) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.75f)
    val description = day?.let { dayDescription(it) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(fill)
            .then(
                when {
                    selected -> Modifier.border(2.dp, colors.onSurface, shape)
                    day?.isToday == true -> Modifier.border(2.dp, colors.outline, shape)
                    else -> Modifier
                }
            )
            .then(
                if (day != null) Modifier.clickable { onSelect(date.toEpochDay()) }.semantics { contentDescription = description.orEmpty() }
                else Modifier
            )
            .testTag("calendar_${date}")
    ) {
        Text(text = date.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall, color = label)
    }
}

@Composable
private fun markColor(day: CalendarDay): Color {
    val colors = MaterialTheme.colorScheme
    return when (day.mark) {
        DayMark.SMOKE_FREE -> colors.primary
        DayMark.SLIP -> colors.tertiary
        DayMark.OVER_LIMIT -> StatusCritical
        // Lighter the closer to the limit: a day well under it looks nearly smoke-free.
        DayMark.WITHIN_LIMIT -> {
            val limit = day.limit ?: 0
            val ratio = if (limit > 0) day.smoked.toFloat() / limit else 0f
            lerp(colors.primary, colors.surfaceVariant, 0.15f + 0.45f * ratio)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(marks: Set<DayMark>) {
    val colors = MaterialTheme.colorScheme
    val items = listOfNotNull(
        (colors.primary to R.string.calendar_legend_smoke_free).takeIf { DayMark.SMOKE_FREE in marks },
        (lerp(colors.primary, colors.surfaceVariant, 0.4f) to R.string.calendar_legend_within).takeIf { DayMark.WITHIN_LIMIT in marks },
        (StatusCritical to R.string.calendar_legend_over).takeIf { DayMark.OVER_LIMIT in marks },
        (colors.tertiary to R.string.calendar_legend_slip).takeIf { DayMark.SLIP in marks }
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun dayDescription(day: CalendarDay): String {
    val date = day.day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    val text = when (day.mark) {
        DayMark.SMOKE_FREE -> stringResource(R.string.calendar_day_smoke_free, date)
        DayMark.SLIP -> pluralStringResource(R.plurals.calendar_day_slip, day.smoked, date, day.smoked)
        DayMark.WITHIN_LIMIT -> stringResource(R.string.calendar_day_within, date, day.smoked, day.limit ?: 0)
        DayMark.OVER_LIMIT -> stringResource(R.string.calendar_day_over, date, day.smoked, day.limit ?: 0)
    }
    return if (day.isToday) stringResource(R.string.calendar_so_far, text) else text
}
