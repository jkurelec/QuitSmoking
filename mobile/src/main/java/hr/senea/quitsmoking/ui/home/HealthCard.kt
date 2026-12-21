package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.formatDuration
import hr.senea.quitsmoking.ui.theme.StatusGood

private const val WHO_SOURCE_URL = "https://www.who.int/news-room/q-a-detail/health-benefits-of-smoking-cessation"

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR

// What happens to the body after the last cigarette (WHO, "Health benefits of smoking
// cessation"). Ranges ("2–12 weeks") count as reached at their end.
private data class HealthMilestone(val afterMillis: Long, val whenText: Int, val benefit: Int)

private val healthMilestones = listOf(
    HealthMilestone(20 * MINUTE, R.string.health_20_min_when, R.string.health_20_min),
    HealthMilestone(12 * HOUR, R.string.health_12_h_when, R.string.health_12_h),
    HealthMilestone(12 * 7 * DAY, R.string.health_12_w_when, R.string.health_12_w),
    HealthMilestone(270 * DAY, R.string.health_9_m_when, R.string.health_9_m),
    HealthMilestone(365 * DAY, R.string.health_1_y_when, R.string.health_1_y),
    HealthMilestone(5 * 365 * DAY, R.string.health_5_y_when, R.string.health_5_y),
    HealthMilestone(10 * 365 * DAY, R.string.health_10_y_when, R.string.health_10_y),
    HealthMilestone(15 * 365 * DAY, R.string.health_15_y_when, R.string.health_15_y)
)

// Progress towards the health benefits of not smoking, from the last cigarette (or the quit
// moment). While cutting down the clock restarts with each cigarette, so the early benefits show
// between cigarettes and the later ones build up after the smoke-free day.
@Composable
fun HealthCard(sinceMillis: Long, nowMillis: Long, smokeFree: Boolean) {
    val elapsed = (nowMillis - sinceMillis).coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.health_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(
                if (smokeFree) R.string.health_since_quit else R.string.health_since_last,
                formatDuration(elapsed)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        healthMilestones.forEach { milestone ->
            val progress = (elapsed.toFloat() / milestone.afterMillis).coerceIn(0f, 1f)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(32.dp)) {
                    if (progress >= 1f) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = StatusGood, modifier = Modifier.size(28.dp))
                    } else {
                        CircularProgressIndicator(
                            progress = { progress },
                            strokeWidth = 3.dp,
                            trackColor = colors.outlineVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(milestone.whenText),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(milestone.benefit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (progress >= 1f) colors.onSurface else colors.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        // Source, with a link to the WHO page the timeline comes from.
        val source = stringResource(R.string.health_source)
        val linkText = stringResource(R.string.health_source_link)
        Text(
            text = buildAnnotatedString {
                append(source)
                append(" ")
                withLink(
                    LinkAnnotation.Url(
                        url = WHO_SOURCE_URL,
                        styles = TextLinkStyles(SpanStyle(color = colors.primary, textDecoration = TextDecoration.Underline))
                    )
                ) { append(linkText) }
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}
