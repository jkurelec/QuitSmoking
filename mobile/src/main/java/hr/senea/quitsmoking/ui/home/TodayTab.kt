package hr.senea.quitsmoking.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SmokingRooms
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.common.InfoCard
import hr.senea.quitsmoking.ui.common.TabPage
import hr.senea.quitsmoking.ui.common.formatDuration
import hr.senea.quitsmoking.ui.common.mediumDateFormatter
import hr.senea.quitsmoking.ui.common.milestoneLabel
import hr.senea.quitsmoking.ui.common.rememberClockFormatter
import hr.senea.quitsmoking.ui.log.LogCigaretteDialog
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// Today: the main card (smoke-free clock, or today's count with the cigarette button and the
// timer), then money, then the week's stats (cut-down plans), then health progress.
@Composable
fun TodayTab(
    plan: QuitPlan,
    nowMillis: Long,
    log: SmokeLog,
    prices: List<PricePoint>,
    onSmoke: (LocalDate) -> Unit
) {
    val zone = ZoneId.systemDefault()
    // Past midnight but before a late bedtime still counts as the previous day.
    val today = PlanStats.activeDay(plan, nowMillis, zone)
    val smokeFreeSince = PlanStats.smokeFreeSinceMillis(plan, nowMillis, zone)
    val savings = PlanStats.savings(plan, nowMillis, log, prices, zone)

    TabPage(title = stringResource(R.string.nav_today)) {
        if (smokeFreeSince != null) {
            SmokeFreeCard(elapsedMillis = nowMillis - smokeFreeSince)
            MoneyCard(plan = plan, savings = savings)
        } else {
            CuttingDownCard(
                plan = plan,
                nowMillis = nowMillis,
                day = today,
                counts = log.counts,
                onSmoke = { onSmoke(today) }
            )
            MoneyCard(plan = plan, savings = savings)
            WeekCard(week = PlanStats.weekSummary(plan, nowMillis, log, prices, zone))
        }
        HealthCard(
            sinceMillis = smokeFreeSince ?: PlanStats.lastCigaretteMillis(plan, log),
            nowMillis = nowMillis,
            smokeFree = smokeFreeSince != null
        )
    }
}

// Smoke-free: how long, and how far to the next milestone.
@Composable
private fun SmokeFreeCard(elapsedMillis: Long) {
    val milestone = PlanStats.milestone(elapsedMillis)
    InfoCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            text = stringResource(R.string.today_smoke_free_for),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = formatDuration(elapsedMillis),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Spacer(modifier = Modifier.height(20.dp))
        val next = milestone.nextDays
        if (next != null) {
            LinearProgressIndicator(
                progress = { milestone.progress },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.today_next_milestone,
                    milestoneLabel(next),
                    formatDuration(milestone.remaining.toMillis())
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        } else {
            Text(
                text = stringResource(R.string.today_all_milestones),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

// Cutting down: today's count against the limit with the cigarette button beside it, the timer
// (the main thing on the card), and the days left. The button asks for confirmation first.
@Composable
private fun CuttingDownCard(
    plan: QuitPlan,
    nowMillis: Long,
    day: LocalDate,
    counts: Map<Long, Int>,
    onSmoke: () -> Unit
) {
    val limit = PlanStats.limitFor(plan, day, counts)
    val penalty = PlanStats.penaltyFor(plan, day, counts)
    val smoked = counts[day.toEpochDay()] ?: 0
    val over = smoked > limit
    val colors = MaterialTheme.colorScheme
    var confirming by rememberSaveable { mutableStateOf(false) }

    InfoCard(containerColor = colors.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(R.plurals.home_today_limit, limit, limit),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onPrimaryContainer
                )
                if (penalty > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.today_penalty, penalty, penalty),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onPrimaryContainer
                    )
                }
                Text(
                    text = stringResource(R.string.today_smoked_count, smoked, limit),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (over) colors.error else colors.onPrimaryContainer
                )
            }
            FilledIconButton(
                onClick = { confirming = true },
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = colors.tertiary,
                    contentColor = colors.onTertiary
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.SmokingRooms,
                    contentDescription = stringResource(R.string.log_action),
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        TimerPanel(pace = PlanStats.pace(plan, nowMillis, counts), over = over)

        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = {
                val total = ChronoUnit.DAYS.between(plan.startDate(), plan.smokeFreeDate).coerceAtLeast(1)
                (ChronoUnit.DAYS.between(plan.startDate(), day).toFloat() / total).coerceIn(0f, 1f)
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        val daysLeft = ChronoUnit.DAYS.between(day, plan.smokeFreeDate).toInt()
        Text(
            text = pluralStringResource(
                R.plurals.today_days_to_smoke_free,
                daysLeft,
                daysLeft,
                plan.smokeFreeDate.format(mediumDateFormatter)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onPrimaryContainer
        )
    }

    if (confirming) {
        LogCigaretteDialog(
            plan = plan,
            nowMillis = nowMillis,
            counts = counts,
            onConfirm = {
                confirming = false
                onSmoke()
            },
            onDismiss = { confirming = false }
        )
    }
}

// The timer: a live countdown to the next cigarette (ticking every second), or a clear "now" /
// "that's all for today".
@Composable
private fun TimerPanel(pace: Pace, over: Boolean) {
    val colors = MaterialTheme.colorScheme
    val clock = rememberClockFormatter()
    val target = (pace as? Pace.NextAt)?.millis
    val now by produceState(System.currentTimeMillis(), target) {
        while (target != null) {
            value = System.currentTimeMillis()
            delay(1_000L - value % 1_000L)
        }
    }
    val waiting = target != null && target > now

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            Icon(
                imageVector = Icons.Outlined.Schedule,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                if (waiting) {
                    Text(
                        text = stringResource(R.string.timer_next_in),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onPrimaryContainer
                    )
                    Text(
                        text = countdown(target!! - now),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.timer_at, clock.ofMillis(target)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onPrimaryContainer
                    )
                } else {
                    Text(
                        text = stringResource(
                            when {
                                pace == Pace.LimitReached && over -> R.string.today_over_limit
                                pace == Pace.LimitReached -> R.string.pace_done
                                else -> R.string.pace_allowed
                            }
                        ),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (over) colors.error else colors.onPrimaryContainer
                    )
                }
            }
        }
    }
}

// "1:05:09" or "34:59".
private fun countdown(millis: Long): String {
    val total = (millis + 999) / 1000
    val hours = total / 3600
    val minutes = total / 60 % 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
