package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.TargetStatus
import hr.senea.quitsmoking.data.plan.WeekSummary
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.rememberClockFormatter
import hr.senea.quitsmoking.ui.theme.StatusCritical
import hr.senea.quitsmoking.ui.theme.StatusGood
import hr.senea.quitsmoking.ui.theme.StatusWarning
import java.text.NumberFormat
import kotlin.math.max

// Cut-down plans: the last week at a glance. A thin line for the average per day against the
// goal (coloured by whether that's below, on or above it), and when in the day the cigarettes
// are smoked. (Money against the plan is on the Plan tab.)
@Composable
fun WeekCard(week: WeekSummary) {
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (week.includesToday) stringResource(R.string.week_title_today)
            else pluralStringResource(R.plurals.week_title, week.days, week.days),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(12.dp))
        AverageLine(week)
        HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        HourChart(week.hourlyAverage)
    }
}

private val oneDecimal: NumberFormat
    get() = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }

private data class StatusLook(val color: Color, val icon: ImageVector, val label: Int)

private fun TargetStatus.look() = when (this) {
    TargetStatus.BELOW -> StatusLook(StatusGood, Icons.Outlined.CheckCircle, R.string.week_status_below)
    TargetStatus.ON_TARGET -> StatusLook(StatusWarning, Icons.Outlined.RemoveCircleOutline, R.string.week_status_on)
    TargetStatus.ABOVE -> StatusLook(StatusCritical, Icons.Outlined.ErrorOutline, R.string.week_status_above)
}

// Status label, the figures, then the thin line: filled to the average in the status colour,
// with a tick where the goal is.
@Composable
private fun AverageLine(week: WeekSummary) {
    val look = week.status.look()
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(look.icon, contentDescription = null, tint = look.color, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(look.label),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(
                R.string.week_average,
                oneDecimal.format(week.averagePerDay),
                oneDecimal.format(week.averageGoal)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    val track = colors.outlineVariant
    val tick = colors.onSurface
    Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
        val scale = max(1.0, max(week.averagePerDay, week.averageGoal) * 1.25)
        val stroke = 4.dp.toPx()
        val y = size.height / 2
        drawLine(track, Offset(stroke / 2, y), Offset(size.width - stroke / 2, y), stroke, StrokeCap.Round)
        val fill = (week.averagePerDay / scale).toFloat() * size.width
        if (fill > 0f) {
            drawLine(look.color, Offset(stroke / 2, y), Offset(max(stroke / 2, fill - stroke / 2), y), stroke, StrokeCap.Round)
        }
        val goalX = (week.averageGoal / scale).toFloat() * size.width
        drawLine(tick, Offset(goalX, 0f), Offset(goalX, size.height), 2.dp.toPx(), StrokeCap.Round)
    }
}

// Average cigarettes per day in each hour: 24 thin bars, rounded at the top, on one baseline.
// Tapping a bar shows its hour and value above the chart.
@Composable
private fun HourChart(hourly: List<Double>) {
    val colors = MaterialTheme.colorScheme
    val clock = rememberClockFormatter()
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val peak = hourly.indices.maxByOrNull { hourly[it] }?.takeIf { hourly[it] > 0 }

    Text(text = stringResource(R.string.week_hours_title), style = MaterialTheme.typography.titleSmall)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = when {
            peak == null -> stringResource(R.string.week_hours_empty)
            selected != null -> selected!!.let { hour ->
                stringResource(
                    R.string.week_hours_selected,
                    clock(hour * 60),
                    clock((hour + 1) % 24 * 60),
                    oneDecimal.format(hourly[hour])
                )
            }
            else -> stringResource(R.string.week_hours_hint)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
    )
    if (peak == null) return

    Spacer(modifier = Modifier.height(12.dp))
    val description = stringResource(R.string.week_hours_description, clock(peak * 60))
    val barColor = colors.primary
    val selectedColor = colors.onSurface
    val baseline = colors.outlineVariant
    val maxValue = hourly.max()
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .semantics { contentDescription = description }
            .pointerInput(hourly) {
                detectTapGestures { offset ->
                    val hour = (offset.x / size.width * 24).toInt().coerceIn(0, 23)
                    selected = if (selected == hour) null else hour
                }
            }
    ) {
        val gap = 2.dp.toPx()
        val slot = size.width / 24
        val radius = CornerRadius(4.dp.toPx())
        hourly.forEachIndexed { hour, value ->
            if (value <= 0) return@forEachIndexed
            val height = (value / maxValue).toFloat() * (size.height - 2.dp.toPx())
            val left = hour * slot + gap / 2
            val rect = RoundRect(
                left = left,
                top = size.height - height,
                right = left + slot - gap,
                bottom = size.height,
                topLeftCornerRadius = radius,
                topRightCornerRadius = radius,
                bottomRightCornerRadius = CornerRadius.Zero,
                bottomLeftCornerRadius = CornerRadius.Zero
            )
            drawPath(Path().apply { addRoundRect(rect) }, if (hour == selected) selectedColor else barColor)
        }
        drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
    Spacer(modifier = Modifier.height(4.dp))
    // Hour labels every 6 hours, under their bars.
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf(0, 6, 12, 18).forEach { hour ->
                Text(
                    text = clock(hour * 60),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
