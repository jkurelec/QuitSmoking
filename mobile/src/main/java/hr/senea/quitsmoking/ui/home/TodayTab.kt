package hr.senea.quitsmoking.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import hr.senea.quitsmoking.data.log.NrtType
import hr.senea.quitsmoking.data.plan.CleanState
import hr.senea.quitsmoking.data.plan.CravingWait
import hr.senea.quitsmoking.data.plan.NrtStats
import hr.senea.quitsmoking.data.plan.SmokeFree
import hr.senea.quitsmoking.data.plan.SmokeFreeStatus
import hr.senea.quitsmoking.data.settings.Settings
import hr.senea.quitsmoking.ui.log.NrtDialog
import hr.senea.quitsmoking.ui.log.SlipDialog
import hr.senea.quitsmoking.ui.log.label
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
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SmokingRooms
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.goal.GoalState
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.Trigger
import hr.senea.quitsmoking.data.plan.Insights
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
import hr.senea.quitsmoking.ui.log.CravingDialog
import hr.senea.quitsmoking.ui.log.CigaretteBurnDialog
import hr.senea.quitsmoking.ui.log.LogCigaretteDialog
import kotlinx.coroutines.delay
import hr.senea.quitsmoking.ui.theme.PaceTone
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// What the Today tab can do.
data class TodayActions(
    val onSmoke: (LocalDate, Trigger?) -> Unit,
    val onResist: (Trigger?) -> Unit,
    val onStartWait: (Trigger?) -> Unit,
    val onEndWait: (passed: Boolean) -> Unit,
    val onNrt: (NrtType) -> Unit,
    val onChangePrice: (Double) -> Unit,
    val onNewQuitDay: () -> Unit,
    val onCutDownAgain: () -> Unit,
    val onOpenStats: () -> Unit,
    val goal: GoalActions
)

// Today. Cutting down: today's count with the cigarette button and the timer. Smoke-free: how
// long, slips (honestly, without wiping the time out), and a warning if they add up. Then
// "wait it out" when running, nicotine replacement (if tracked), money and health.
@Composable
fun TodayTab(
    plan: QuitPlan,
    nowMillis: Long,
    log: SmokeLog,
    prices: List<PricePoint>,
    goal: GoalState,
    settings: Settings,
    actions: TodayActions
) {
    val zone = ZoneId.systemDefault()
    // Past midnight but before a late bedtime still counts as the previous day.
    val today = PlanStats.activeDay(plan, nowMillis, zone)
    val status = SmokeFree.status(plan, nowMillis, log, zone)
    val savings = PlanStats.savings(plan, nowMillis, log, prices, zone)
    val streaks = Insights.streaks(plan, nowMillis, log, zone)
    val resistedToday = Insights.resisted(log, today, today)
    val wait = CravingWait.state(settings.cravingWaitStartedAt, nowMillis)
    val smokeTriggers = remember(log) { Insights.triggersForSmoking(log) }
    val cravingTriggers = remember(log) { Insights.triggersForCraving(log) }

    TabPage(title = stringResource(R.string.nav_today)) {
        if (wait != CravingWait.State.None) {
            WaitCard(startedAtMillis = settings.cravingWaitStartedAt, onEnd = actions.onEndWait)
        }
        if (status != null) {
            when (status.state) {
                CleanState.AT_RISK -> AtRiskCard(status, actions.onOpenStats)
                CleanState.SMOKING_AGAIN -> SmokingAgainCard(actions.onNewQuitDay, actions.onCutDownAgain)
                else -> {}
            }
            SmokeFreeCard(
                status = status,
                nowMillis = nowMillis,
                resistedToday = resistedToday,
                waiting = wait != CravingWait.State.None,
                smokeTriggers = smokeTriggers,
                cravingTriggers = cravingTriggers,
                onResist = actions.onResist,
                onStartWait = actions.onStartWait,
                onSlip = { trigger -> actions.onSmoke(today, trigger) }
            )
        } else {
            CuttingDownCard(
                plan = plan,
                nowMillis = nowMillis,
                day = today,
                counts = log.counts,
                streak = streaks.current,
                resistedToday = resistedToday,
                waiting = wait != CravingWait.State.None,
                smokeTriggers = smokeTriggers,
                cravingTriggers = cravingTriggers,
                onSmoke = { trigger -> actions.onSmoke(today, trigger) },
                onResist = actions.onResist,
                onStartWait = actions.onStartWait
            )
            TodayCigarettesCard(PlanStats.timedCigarettes(plan, today, log, zone))
        }
        if (settings.nrtEnabled) NrtCard(used = NrtStats.onDay(log, today), onUse = actions.onNrt)
        MoneyCard(
            plan = plan,
            savings = savings,
            goal = goal,
            goalActions = actions.goal,
            showSpent = status == null,
            onChangePrice = actions.onChangePrice
        )
        if (status != null) {
            HealthCard(
                nowMillis = nowMillis,
                startOf = { SmokeFree.healthStartMillis(status, it) },
                subtitle = stringResource(R.string.health_since_quit, formatDuration(nowMillis - status.quitMillis)),
                note = stringResource(R.string.health_slip_note).takeIf { status.slips > 0 }
            )
        } else {
            val last = PlanStats.lastCigaretteMillis(plan, log)
            HealthCard(
                nowMillis = nowMillis,
                startOf = { last },
                subtitle = stringResource(R.string.health_since_last, formatDuration(nowMillis - last))
            )
        }
    }
}

// Smoke-free: days since quitting (slips don't reset it), the clean stretch since the last one,
// the next milestone, the craving button, and a quiet "I had one".
@Composable
private fun SmokeFreeCard(
    status: SmokeFreeStatus,
    nowMillis: Long,
    resistedToday: Int,
    waiting: Boolean,
    smokeTriggers: List<Trigger>,
    cravingTriggers: List<Trigger>,
    onResist: (Trigger?) -> Unit,
    onStartWait: (Trigger?) -> Unit,
    onSlip: (Trigger?) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val elapsed = nowMillis - status.quitMillis
    val days = (elapsed / DAY_MILLIS).toInt()
    var slipping by rememberSaveable { mutableStateOf(false) }
    var burning by rememberSaveable { mutableStateOf(false) }
    InfoCard(containerColor = colors.primaryContainer) {
        Text(
            text = stringResource(R.string.today_smoke_free_for),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onPrimaryContainer
        )
        Text(
            text = if (days >= 1) pluralStringResource(R.plurals.clean_days, days, days) else formatDuration(elapsed),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onPrimaryContainer
        )
        Text(
            text = stringResource(R.string.clean_since, status.quitDay.format(mediumDateFormatter)),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onPrimaryContainer
        )
        if (status.slips > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = listOf(
                    pluralStringResource(R.plurals.clean_slips, status.slips, status.slips),
                    stringResource(R.string.clean_since_last, formatDuration(nowMillis - status.cleanSinceMillis))
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onPrimaryContainer
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        val milestone = PlanStats.milestone(elapsed)
        val next = milestone.nextDays
        if (next != null) {
            LinearProgressIndicator(progress = { milestone.progress }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.today_next_milestone, milestoneLabel(next), formatDuration(milestone.remaining.toMillis())),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onPrimaryContainer
            )
        } else {
            Text(
                text = stringResource(R.string.today_all_milestones),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onPrimaryContainer
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        CravingButton(triggers = cravingTriggers, resistedToday = resistedToday, waiting = waiting, onResist = onResist, onStartWait = onStartWait)
        TextButton(
            onClick = { slipping = true },
            modifier = Modifier.align(Alignment.CenterHorizontally),
            colors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer)
        ) {
            Text(stringResource(R.string.slip_action))
        }
    }
    if (slipping) {
        SlipDialog(
            triggers = smokeTriggers,
            onConfirm = { trigger ->
                slipping = false
                burning = true
                onSlip(trigger)
            },
            onDismiss = { slipping = false }
        )
    }
    if (burning) CigaretteBurnDialog(message = stringResource(R.string.slip_done), onFinished = { burning = false })
}

// Slips on several days of the last week: the habit creeping back. Said plainly, with a way to
// look at what sets them off.
@Composable
private fun AtRiskCard(status: SmokeFreeStatus, onOpenStats: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    InfoCard(containerColor = colors.tertiaryContainer) {
        Text(
            text = stringResource(R.string.at_risk_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onTertiaryContainer
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.at_risk_body, status.smokingDaysLastWeek),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onTertiaryContainer
        )
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onOpenStats, colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer)) {
            Text(stringResource(R.string.at_risk_action))
        }
    }
}

// Smoking every day for a week: offer a fresh start (a new quit day, or cutting down first).
@Composable
private fun SmokingAgainCard(onNewQuitDay: () -> Unit, onCutDownAgain: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var confirming by rememberSaveable { mutableStateOf(false) }
    InfoCard(containerColor = colors.tertiaryContainer) {
        Text(
            text = stringResource(R.string.again_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onTertiaryContainer
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = pluralStringResource(R.plurals.again_body, SmokeFree.SMOKING_AGAIN_DAYS, SmokeFree.SMOKING_AGAIN_DAYS),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onTertiaryContainer
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { confirming = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.again_new_quit_day))
            }
            OutlinedButton(onClick = onCutDownAgain, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.again_cut_down))
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.again_confirm_title)) },
            text = { Text(stringResource(R.string.again_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onNewQuitDay()
                }) { Text(stringResource(R.string.again_confirm_yes)) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

// "Wait it out": the countdown, then "did it pass?".
@Composable
private fun WaitCard(startedAtMillis: Long, onEnd: (passed: Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val now by produceState(System.currentTimeMillis(), startedAtMillis) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000L - value % 1_000L)
        }
    }
    val state = CravingWait.state(startedAtMillis, now)
    InfoCard(containerColor = colors.secondaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.HourglassTop, contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (state is CravingWait.State.Waiting) {
                    Text(
                        text = stringResource(R.string.wait_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSecondaryContainer
                    )
                    Text(
                        text = countdown(state.remainingMillis),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSecondaryContainer
                    )
                } else {
                    Text(
                        text = pluralStringResource(R.plurals.wait_done_title, CravingWait.MINUTES, CravingWait.MINUTES),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSecondaryContainer
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(if (state is CravingWait.State.Waiting) R.string.wait_body else R.string.wait_done_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSecondaryContainer
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onEnd(true) }) { Text(stringResource(R.string.wait_passed)) }
            TextButton(
                onClick = { onEnd(false) },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSecondaryContainer)
            ) {
                Text(stringResource(if (state is CravingWait.State.Waiting) R.string.wait_stop else R.string.wait_not_passed))
            }
        }
    }
}

// Nicotine replacement today, and a button to note one.
@Composable
private fun NrtCard(used: Map<NrtType, Int>, onUse: (NrtType) -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    InfoCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.nrt_title), style = MaterialTheme.typography.titleMedium)
                val parts = NrtType.entries.filter { it in used }
                    .map { stringResource(R.string.nrt_count, stringResource(it.label), used.getValue(it)) }
                Text(
                    text = if (parts.isEmpty()) stringResource(R.string.nrt_none_today) else parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(onClick = { asking = true }) {
                Icon(Icons.Outlined.Medication, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.nrt_action))
            }
        }
    }
    if (asking) {
        NrtDialog(
            onConfirm = { type ->
                asking = false
                onUse(type)
            },
            onDismiss = { asking = false }
        )
    }
}

// "I wanted one, but didn't": records a resisted craving (with an optional trigger), or starts
// waiting it out.
@Composable
private fun CravingButton(
    triggers: List<Trigger>,
    resistedToday: Int,
    waiting: Boolean,
    onResist: (Trigger?) -> Unit,
    onStartWait: (Trigger?) -> Unit,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    FilledTonalButton(
        onClick = { asking = true },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Icon(Icons.Outlined.SelfImprovement, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.craving_action))
    }
    if (resistedToday > 0) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = pluralStringResource(R.plurals.craving_today, resistedToday, resistedToday),
            style = MaterialTheme.typography.bodySmall,
            color = contentColor,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
    if (asking) {
        CravingDialog(
            triggers = triggers,
            onConfirm = { trigger ->
                asking = false
                onResist(trigger)
            },
            onDismiss = { asking = false },
            onWait = if (waiting) null else { trigger ->
                asking = false
                onStartWait(trigger)
            }
        )
    }
}

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

// Cutting down: today's count against the limit with the cigarette button beside it, the timer
// (the main thing on the card), and the days left. The button asks for confirmation first.
@Composable
private fun CuttingDownCard(
    plan: QuitPlan,
    nowMillis: Long,
    day: LocalDate,
    counts: Map<Long, Int>,
    streak: Int,
    resistedToday: Int,
    waiting: Boolean,
    smokeTriggers: List<Trigger>,
    cravingTriggers: List<Trigger>,
    onSmoke: (Trigger?) -> Unit,
    onResist: (Trigger?) -> Unit,
    onStartWait: (Trigger?) -> Unit
) {
    val limit = PlanStats.limitFor(plan, day, counts)
    val penalty = PlanStats.penaltyFor(plan, day, counts)
    val smoked = counts[day.toEpochDay()] ?: 0
    val over = smoked > limit
    val colors = MaterialTheme.colorScheme
    var confirming by rememberSaveable { mutableStateOf(false) }
    // While the cigarette burns: what a screen reader says for it.
    var noted by rememberSaveable { mutableStateOf<String?>(null) }
    val notedNext = stringResource(R.string.log_done, smoked + 1, limit)

    // The box turns green the moment the timer runs out.
    val pace = PlanStats.pace(plan, nowMillis, counts)
    val opensAt = (pace as? Pace.NextAt)?.millis
    val opened by produceState(false, opensAt) {
        value = false
        if (opensAt != null) {
            delay(opensAt - System.currentTimeMillis())
            value = true
        }
    }
    val tone = PaceTone.of(if (opened) Pace.Allowed else pace, over)
    val dark = colors.surface.luminance() < 0.5f
    val box by animateColorAsState(tone.box(dark), label = "todayBox")
    val content by animateColorAsState(tone.content(dark), label = "todayBoxContent")

    InfoCard(containerColor = box) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(R.plurals.home_today_limit, limit, limit),
                    style = MaterialTheme.typography.titleMedium,
                    color = content
                )
                if (penalty > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.today_penalty, penalty, penalty),
                        style = MaterialTheme.typography.bodySmall,
                        color = content
                    )
                }
                Text(
                    text = stringResource(R.string.today_smoked_count, smoked, limit),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = content
                )
                if (streak > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.EventAvailable,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = pluralStringResource(R.plurals.streak_within_limit_short, streak, streak),
                            style = MaterialTheme.typography.bodySmall,
                            color = content
                        )
                    }
                }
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
        TimerPanel(pace = pace, over = over, content = content)

        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = {
                val total = ChronoUnit.DAYS.between(plan.startDate(), plan.smokeFreeDate).coerceAtLeast(1)
                (ChronoUnit.DAYS.between(plan.startDate(), day).toFloat() / total).coerceIn(0f, 1f)
            },
            modifier = Modifier.fillMaxWidth(),
            color = content,
            trackColor = content.copy(alpha = 0.25f)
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
            color = content
        )
        Spacer(modifier = Modifier.height(16.dp))
        CravingButton(triggers = cravingTriggers, contentColor = content, resistedToday = resistedToday, waiting = waiting, onResist = onResist, onStartWait = onStartWait)
    }

    if (confirming) {
        LogCigaretteDialog(
            plan = plan,
            nowMillis = nowMillis,
            counts = counts,
            triggers = smokeTriggers,
            onConfirm = { trigger ->
                confirming = false
                noted = notedNext
                onSmoke(trigger)
            },
            onDismiss = { confirming = false }
        )
    }
    noted?.let { message -> CigaretteBurnDialog(message = message, onFinished = { noted = null }) }
}

// The timer: a live countdown to the next cigarette (ticking every second), or a clear "now" /
// "that's all for today".
@Composable
private fun TimerPanel(pace: Pace, over: Boolean, content: Color) {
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
                tint = content,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                if (waiting) {
                    Text(
                        text = stringResource(R.string.timer_next_in),
                        style = MaterialTheme.typography.labelLarge,
                        color = content
                    )
                    Text(
                        text = countdown(target - now),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = content
                    )
                    Text(
                        text = stringResource(R.string.timer_at, clock.ofMillis(target)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = content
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
                        color = content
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
