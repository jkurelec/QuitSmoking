package hr.senea.quitsmoking.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import hr.senea.quitsmoking.MainActivity
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.CleanState
import hr.senea.quitsmoking.data.plan.HealthMilestone
import hr.senea.quitsmoking.data.plan.Insights
import hr.senea.quitsmoking.data.plan.Pace
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.SmokeFree
import hr.senea.quitsmoking.data.plan.SmokeFreeStatus
import hr.senea.quitsmoking.notify.Notifications
import hr.senea.quitsmoking.ui.common.formatMoney
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.data.settings.SettingsStore
import hr.senea.quitsmoking.ui.common.clockFormatter
import hr.senea.quitsmoking.ui.log.LogCigaretteActivity
import hr.senea.quitsmoking.ui.theme.DarkColorScheme
import hr.senea.quitsmoking.ui.theme.LightColorScheme
import hr.senea.quitsmoking.ui.theme.PaceTone
import hr.senea.quitsmoking.ui.theme.onBox
import kotlinx.coroutines.flow.first

// Widgets aren't created by Hilt, so they reach the stores through an entry point.
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun planStore(): QuitPlanStore
    fun smokeLogStore(): SmokeLogStore
    fun settingsStore(): SettingsStore
}

fun widgetStores(context: Context): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)

private val widgetColors = ColorProviders(light = LightColorScheme, dark = DarkColorScheme)

// While cutting down, the whole widget is the "today" box: green, orange or red (see PaceTone).
private val toneColors = PaceTone.entries.associateWith { tone ->
    ColorProviders(light = LightColorScheme.onBox(tone, dark = false), dark = DarkColorScheme.onBox(tone, dark = true))
}

// The three home-screen widgets. While cutting down:
//  - BUTTON (2×1): the cigarette button and whether one is allowed now.
//  - TODAY: today's count against the limit, the timer, and the button.
//  - LOG: the same, plus today's cigarettes with their times; ones before their slot or over the
//    limit are shown in red.
// The button opens LogCigaretteActivity, which asks for confirmation first.
// Once smoke-free (or for a "stop now" plan) they show staying smoke-free instead: days, money
// not spent, cravings resisted, the next health benefit, and the craving button.
enum class WidgetVariant { BUTTON, TODAY, LOG }

abstract class SmokingWidget(private val variant: WidgetVariant) : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val stores = widgetStores(context)
        val initialPlan = stores.planStore().plan.first()
        val initialLog = stores.smokeLogStore().log.first()
        val initialPrices = stores.planStore().prices.first()
        WidgetClock.tick()
        // A newly placed widget needs its first timer alarm; later ones follow data changes.
        WidgetAlarm.scheduleNext(context, initialPlan, initialLog.counts)

        provideContent {
            val plan by stores.planStore().plan.collectAsState(initialPlan)
            val log by stores.smokeLogStore().log.collectAsState(initialLog)
            val prices by stores.planStore().prices.collectAsState(initialPrices)
            val now by WidgetClock.now.collectAsState()
            GlanceTheme(colors = boxTone(plan, log, now)?.let(toneColors::getValue) ?: widgetColors) {
                WidgetContent(variant, plan, log, prices, now)
            }
        }
    }
}

class ButtonWidget : SmokingWidget(WidgetVariant.BUTTON)
class CigaretteWidget : SmokingWidget(WidgetVariant.TODAY)
class LogWidget : SmokingWidget(WidgetVariant.LOG)

class ButtonWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ButtonWidget()
}

class CigaretteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CigaretteWidget()
}

class LogWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LogWidget()
}

suspend fun updateAllWidgets(context: Context) {
    ButtonWidget().updateAll(context)
    CigaretteWidget().updateAll(context)
    LogWidget().updateAll(context)
}

suspend fun hasAnyWidget(context: Context): Boolean {
    val manager = GlanceAppWidgetManager(context)
    return listOf(ButtonWidget::class.java, CigaretteWidget::class.java, LogWidget::class.java)
        .any { manager.getGlanceIds(it).isNotEmpty() }
}

@Composable
private fun WidgetContent(variant: WidgetVariant, plan: QuitPlan?, log: SmokeLog, prices: List<PricePoint>, now: Long) {
    val context = LocalContext.current
    val compact = variant == WidgetVariant.BUTTON
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(if (compact) 100.dp else 24.dp)
            .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 6.dp else 14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top
    ) {
        when {
            plan == null -> Message(context.getString(R.string.app_name), context.getString(R.string.widget_no_plan), compact)
            else -> {
                val status = SmokeFree.status(plan, now, log)
                when {
                    status != null -> SmokeFreeContent(variant, plan, status, log, prices, now)
                    compact -> ButtonContent(plan, log, now)
                    else -> TodayContent(plan, log, now, withList = variant == WidgetVariant.LOG)
                }
            }
        }
    }
}

// Staying smoke-free: days since quitting, money not spent, and (larger sizes) cravings resisted
// and the next health benefit; slips adding up are mentioned plainly.
@Composable
private fun ColumnScope.SmokeFreeContent(
    variant: WidgetVariant,
    plan: QuitPlan,
    status: SmokeFreeStatus,
    log: SmokeLog,
    prices: List<PricePoint>,
    now: Long
) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val elapsed = now - status.quitMillis
    val days = (elapsed / DAY_MILLIS).toInt()
    val duration = if (days >= 1) context.resources.getQuantityString(R.plurals.clean_days, days, days)
    else (elapsed / HOUR_MILLIS).toInt().let { context.resources.getQuantityString(R.plurals.clean_hours, it, it) }
    val saved = PlanStats.savings(plan, now, log, prices).moneyNotSpent
    val savedText = saved?.let { context.getString(R.string.widget_not_spent, formatMoney(it, plan.currencyCode)) }

    if (variant == WidgetVariant.BUTTON) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            CravingButton(size = 44)
            Spacer(modifier = GlanceModifier.width(10.dp))
            Column {
                Text(
                    text = duration,
                    style = TextStyle(color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = savedText ?: context.getString(R.string.widget_smoke_free_title),
                    style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp),
                    maxLines = 1
                )
            }
        }
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = context.getString(R.string.widget_smoke_free_title),
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
            Text(
                text = duration,
                style = TextStyle(color = colors.primary, fontSize = 30.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        CravingButton(size = 48)
    }
    if (savedText != null) {
        Text(text = savedText, style = TextStyle(color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
    val resisted = Insights.resistedTotal(log)
    if (resisted > 0) {
        Text(
            text = context.resources.getQuantityString(R.plurals.widget_resisted_total, resisted, resisted),
            style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp)
        )
    }
    if (status.state == CleanState.AT_RISK || status.state == CleanState.SMOKING_AGAIN) {
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = context.getString(R.string.widget_slips_week, status.smokingDaysLastWeek),
            style = TextStyle(color = colors.tertiary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 2
        )
    }
    if (variant == WidgetVariant.LOG) {
        val next = HealthMilestone.entries
            .map { it to SmokeFree.healthStartMillis(status, it) + it.afterMillis }
            .filter { (_, at) -> at > now }
            .minByOrNull { (_, at) -> at }
        if (next != null) {
            Spacer(modifier = GlanceModifier.height(10.dp))
            Text(
                text = context.getString(R.string.widget_next_benefit, context.getString(Notifications.healthWhen(next.first))),
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
            Text(
                text = context.getString(Notifications.healthBenefit(next.first)),
                style = TextStyle(color = colors.onSurface, fontSize = 14.sp),
                maxLines = 3
            )
        }
    }
}

private const val HOUR_MILLIS = 60 * 60 * 1000L
private const val DAY_MILLIS = 24 * HOUR_MILLIS

private data class TodayState(val smoked: Int, val limit: Int, val pace: Pace) {
    val over: Boolean get() = smoked > limit
}

// Null when there's no cut-down plan running: those widgets keep the plain background.
internal fun boxTone(plan: QuitPlan?, log: SmokeLog, now: Long): PaceTone? {
    if (plan == null || SmokeFree.status(plan, now, log) != null) return null
    return todayState(plan, log, now).let { PaceTone.of(it.pace, it.over) }
}

private fun todayState(plan: QuitPlan, log: SmokeLog, now: Long): TodayState {
    val day = PlanStats.activeDay(plan, now)
    return TodayState(
        smoked = log.counts[day.toEpochDay()] ?: 0,
        limit = PlanStats.limitFor(plan, day, log.counts),
        pace = PlanStats.pace(plan, now, log.counts)
    )
}

// 2×1: [button]  Allowed now / Next at 14:20, with the count under it.
@Composable
private fun ButtonContent(plan: QuitPlan, log: SmokeLog, now: Long) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val state = todayState(plan, log, now)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        SmokeButton(size = 44)
        Spacer(modifier = GlanceModifier.width(10.dp))
        Column {
            Text(
                text = statusText(context, state, short = true),
                style = TextStyle(
                    color = if (state.over) colors.error else colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = context.getString(R.string.today_smoked_count, state.smoked, state.limit),
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 1
            )
        }
    }
}

// Count against the limit with the button beside it, then the timer (and, for LOG, the list).
@Composable
private fun ColumnScope.TodayContent(plan: QuitPlan, log: SmokeLog, now: Long, withList: Boolean) {
    val context = LocalContext.current
    val colors = GlanceTheme.colors
    val state = todayState(plan, log, now)

    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = context.getString(R.string.nav_today),
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = state.smoked.toString(),
                    style = TextStyle(
                        color = if (state.over) colors.error else colors.primary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = context.getString(R.string.widget_of_limit, state.limit),
                    style = TextStyle(color = colors.onSurfaceVariant, fontSize = 18.sp),
                    modifier = GlanceModifier.padding(start = 4.dp, bottom = 5.dp)
                )
            }
        }
        CravingButton(size = 40)
        Spacer(modifier = GlanceModifier.width(8.dp))
        SmokeButton(size = 52)
    }
    Spacer(modifier = GlanceModifier.height(8.dp))

    // The timer.
    val next = (state.pace as? Pace.NextAt)?.millis
    if (next != null) {
        Text(
            text = context.getString(R.string.widget_next_label),
            style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp)
        )
        Text(
            text = clockFormatter(context).ofMillis(next),
            style = TextStyle(color = colors.onSurface, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        )
    } else {
        Text(
            text = statusText(context, state, short = false),
            style = TextStyle(
                color = if (state.over) colors.error else colors.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 2
        )
    }

    if (withList) {
        Spacer(modifier = GlanceModifier.height(10.dp))
        Text(
            text = context.getString(R.string.widget_log_title),
            style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        val day = PlanStats.activeDay(plan, now)
        val cigarettes = PlanStats.timedCigarettes(plan, day, log).reversed()
        if (cigarettes.isEmpty()) {
            Text(
                text = context.getString(R.string.widget_log_empty),
                style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp)
            )
        } else {
            val clock = clockFormatter(context)
            LazyColumn(modifier = GlanceModifier.defaultWeight().fillMaxWidth()) {
                items(cigarettes, itemId = { it.atMillis }) { cigarette ->
                    val color = if (cigarette.onTime) colors.onSurface else colors.error
                    Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(
                            text = clock.ofMillis(cigarette.atMillis),
                            style = TextStyle(color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Text(
                            text = context.getString(
                                when {
                                    cigarette.overLimit -> R.string.widget_entry_over
                                    cigarette.early -> R.string.widget_entry_early
                                    else -> R.string.widget_entry_on_time
                                }
                            ),
                            style = TextStyle(color = color, fontSize = 13.sp)
                        )
                    }
                }
            }
        }
    }
}

private fun statusText(context: Context, state: TodayState, short: Boolean): String = when (val pace = state.pace) {
    Pace.Allowed -> context.getString(if (short) R.string.widget_allowed_short else R.string.pace_allowed)
    is Pace.NextAt -> context.getString(R.string.widget_next_at, clockFormatter(context).ofMillis(pace.millis))
    Pace.LimitReached -> context.getString(
        when {
            state.over -> R.string.widget_over_limit
            short -> R.string.widget_done_short
            else -> R.string.pace_done
        }
    )
}

// The round ember cigarette button; opens the confirmation.
@Composable
private fun SmokeButton(size: Int) {
    val colors = GlanceTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier
            .size(size.dp)
            .background(colors.tertiary)
            .cornerRadius((size / 2).dp)
            .clickable(actionStartActivity<LogCigaretteActivity>())
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_smoking),
            contentDescription = LocalContext.current.getString(R.string.log_action),
            colorFilter = ColorFilter.tint(colors.onTertiary),
            modifier = GlanceModifier.size((size / 2).dp)
        )
    }
}

// The round green "I wanted one, but didn't" button; records a resisted craving.
@Composable
private fun CravingButton(size: Int) {
    val colors = GlanceTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier
            .size(size.dp)
            .background(colors.primaryContainer)
            .cornerRadius((size / 2).dp)
            .clickable(
                actionStartActivity<LogCigaretteActivity>(
                    actionParametersOf(cravingKey to true)
                )
            )
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_craving),
            contentDescription = LocalContext.current.getString(R.string.craving_action),
            colorFilter = ColorFilter.tint(colors.onPrimaryContainer),
            modifier = GlanceModifier.size((size / 2).dp)
        )
    }
}

private val cravingKey = ActionParameters.Key<Boolean>(LogCigaretteActivity.EXTRA_CRAVING)

@Composable
private fun Message(title: String, body: String, compact: Boolean) {
    val colors = GlanceTheme.colors
    Text(
        text = title,
        style = TextStyle(color = colors.primary, fontSize = if (compact) 13.sp else 16.sp, fontWeight = FontWeight.Bold),
        maxLines = 1
    )
    if (!compact) Spacer(modifier = GlanceModifier.height(6.dp))
    Text(
        text = body,
        style = TextStyle(color = colors.onSurface, fontSize = if (compact) 11.sp else 13.sp),
        maxLines = if (compact) 1 else 4
    )
}
