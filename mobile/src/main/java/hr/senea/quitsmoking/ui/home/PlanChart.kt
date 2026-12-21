package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.PlanDay
import hr.senea.quitsmoking.ui.theme.StatusCritical
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.max
import kotlin.math.roundToInt

private val shortDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

// How the plan is going, day by day: cigarettes smoked (solid line, red where it's above the
// limit) against the daily limit (dashed). Days with nothing recorded leave a gap. Tap a day for
// its numbers.
@Composable
fun PlanChart(days: List<PlanDay>) {
    if (days.isEmpty()) return
    val chartDescription = stringResource(R.string.plan_chart_description)
    val colors = MaterialTheme.colorScheme
    var selected by rememberSaveable(days.size) { mutableStateOf<Int?>(null) }

    Text(
        text = pluralStringResource(R.plurals.plan_chart_title, days.size, days.size),
        style = MaterialTheme.typography.titleSmall
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = selected?.let { index ->
            val day = days[index]
            stringResource(
                R.string.plan_chart_selected,
                day.day.format(shortDate),
                day.smoked?.let { stringResource(R.string.plan_chart_smoked_value, it) }
                    ?: stringResource(R.string.plan_chart_not_recorded),
                day.limit
            )
        } ?: stringResource(R.string.plan_chart_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    Legend()
    Spacer(modifier = Modifier.height(8.dp))

    val maxValue = max(1, days.maxOf { max(it.limit, it.smoked ?: 0) })
    val lineColor = colors.primary
    val limitColor = colors.onSurfaceVariant
    val gridColor = colors.outlineVariant
    val description = chartDescription
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = maxValue.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.width(24.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(160.dp)
                .semantics { contentDescription = description }
                .pointerInput(days) {
                    detectTapGestures { offset ->
                        val index = if (days.size == 1) 0
                        else (offset.x / size.width * (days.size - 1)).roundToInt().coerceIn(0, days.size - 1)
                        selected = if (selected == index) null else index
                    }
                }
        ) {
            val pad = 6.dp.toPx()
            fun x(index: Int) = if (days.size == 1) size.width / 2 else pad + index * (size.width - 2 * pad) / (days.size - 1)
            fun y(value: Int) = size.height - pad - value.toFloat() / maxValue * (size.height - 2 * pad)

            // Recessive grid: baseline and top.
            drawLine(gridColor, Offset(0f, y(0)), Offset(size.width, y(0)), 1.dp.toPx())
            drawLine(gridColor, Offset(0f, y(maxValue)), Offset(size.width, y(maxValue)), 1.dp.toPx())

            selected?.let { index ->
                drawLine(gridColor, Offset(x(index), 0f), Offset(x(index), size.height), 1.dp.toPx())
            }

            // Daily limit: dashed line (across the whole width when there's only one day).
            val limitPath = Path()
            if (days.size == 1) {
                limitPath.moveTo(0f, y(days[0].limit))
                limitPath.lineTo(size.width, y(days[0].limit))
            } else {
                days.forEachIndexed { index, day ->
                    val px = x(index)
                    val py = y(day.limit)
                    if (index == 0) limitPath.moveTo(px, py) else limitPath.lineTo(px, py)
                }
            }
            drawPath(
                limitPath,
                limitColor,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                )
            )

            // Smoked: a solid line, broken where nothing was recorded, and red for the stretches
            // above the limit. Where a segment crosses the limit line it changes color right there.
            val stroke = 2.5.dp.toPx()
            fun piece(from: Offset, to: Offset, over: Boolean) =
                drawLine(if (over) StatusCritical else lineColor, from, to, stroke, cap = StrokeCap.Round)
            for (i in 0 until days.size - 1) {
                val s0 = days[i].smoked ?: continue
                val s1 = days[i + 1].smoked ?: continue
                val d0 = (s0 - days[i].limit).toFloat()
                val d1 = (s1 - days[i + 1].limit).toFloat()
                val a = Offset(x(i), y(s0))
                val b = Offset(x(i + 1), y(s1))
                if ((d0 > 0) == (d1 > 0)) {
                    piece(a, b, d0 > 0)
                } else {
                    val t = d0 / (d0 - d1)
                    val cross = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                    piece(a, cross, d0 > 0)
                    piece(cross, b, d1 > 0)
                }
            }
            // A recorded day with no recorded neighbour: a short dash so it still shows.
            days.forEachIndexed { index, day ->
                val smoked = day.smoked ?: return@forEachIndexed
                val alone = days.getOrNull(index - 1)?.smoked == null && days.getOrNull(index + 1)?.smoked == null
                if (alone) {
                    val half = 5.dp.toPx()
                    val py = y(smoked)
                    piece(Offset(x(index) - half, py), Offset(x(index) + half, py), smoked > day.limit)
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.width(24.dp))
        Text(
            text = days.first().day.format(shortDate),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (days.size > 1) {
            Text(
                text = days.last().day.format(shortDate),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Legend() {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        LegendLine(colors.primary, dashed = false)
        LegendLabel(stringResource(R.string.plan_chart_smoked))
        Spacer(modifier = Modifier.width(16.dp))
        LegendLine(colors.onSurfaceVariant, dashed = true)
        LegendLabel(stringResource(R.string.plan_chart_limit))
        Spacer(modifier = Modifier.width(16.dp))
        LegendLine(StatusCritical, dashed = false)
        LegendLabel(stringResource(R.string.money_plan_over_short))
    }
}

@Composable
private fun LegendLine(color: Color, dashed: Boolean) {
    Canvas(modifier = Modifier.width(18.dp).height(10.dp)) {
        drawLine(
            color,
            Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2),
            2.dp.toPx(),
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null
        )
    }
}

@Composable
private fun LegendLabel(text: String) {
    Spacer(modifier = Modifier.width(6.dp))
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
