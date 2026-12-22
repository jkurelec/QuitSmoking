package hr.senea.quitsmoking.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hr.senea.quitsmoking.R
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale

val mediumDateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

// Formats a time of day (minutes after midnight) or a moment (epoch millis) as a clock time in
// the phone's own 12/24-hour style, e.g. "07:30" or "7:30 AM".
class ClockFormatter(private val format: java.text.DateFormat) {
    operator fun invoke(minutesOfDay: Int): String {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minutesOfDay / 60 % 24)
            set(Calendar.MINUTE, minutesOfDay % 60)
        }
        return format.format(calendar.time)
    }

    fun ofMillis(millis: Long): String = format.format(Date(millis))
}

@Composable
fun rememberClockFormatter(): ClockFormatter {
    val context = LocalContext.current
    return remember(context) { ClockFormatter(DateFormat.getTimeFormat(context)) }
}

fun clockFormatter(context: Context) = ClockFormatter(DateFormat.getTimeFormat(context))

// "3 d 4 h 12 min", "4 h 12 min" or "12 min".
@Composable
fun formatDuration(millis: Long): String {
    val totalMinutes = (millis / 60_000).coerceAtLeast(0)
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> stringResource(R.string.duration_days_hours_minutes, days, hours, minutes)
        hours > 0 -> stringResource(R.string.duration_hours_minutes, hours, minutes)
        else -> stringResource(R.string.duration_minutes, minutes)
    }
}

// Milestone names: 1 day, 3 days, 1 week, 2 weeks, 1 month, 3 months, 6 months, 1 year.
@Composable
fun milestoneLabel(days: Int): String = when {
    days >= 365 -> pluralStringResource(R.plurals.milestone_years, days / 365, days / 365)
    days >= 30 -> pluralStringResource(R.plurals.milestone_months, days / 30, days / 30)
    days >= 7 && days % 7 == 0 -> pluralStringResource(R.plurals.milestone_weeks, days / 7, days / 7)
    else -> pluralStringResource(R.plurals.milestone_days, days, days)
}

// An amount in the plan's currency, in the device's number style (e.g. "6,50 €" or "€6.50").
fun formatMoney(amount: Double, currencyCode: String?, locale: Locale = Locale.getDefault(), wholeUnits: Boolean = false): String {
    val currency = currencyCode?.let { runCatching { Currency.getInstance(it) }.getOrNull() }
        ?: return NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = if (wholeUnits) 0 else 2 }.format(amount)
    return NumberFormat.getCurrencyInstance(locale).apply {
        this.currency = currency
        if (wholeUnits) {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
    }.format(amount)
}

// The app's language as the UI sees it. Reading it through the configuration means text
// redraws when the language changes, which Locale.getDefault() alone doesn't do.
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]
