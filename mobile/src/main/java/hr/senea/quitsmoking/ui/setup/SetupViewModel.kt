package hr.senea.quitsmoking.ui.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

// Setup pages, in order: how to quit, smoking habits, the details for the chosen approach, and
// (cutting down only) waking hours, over which each day's cigarettes are spread.
enum class SetupStep { METHOD, HABITS, DETAILS, AWAKE }

// For "Quit today": stopping right now, or recording a day the user already stopped on.
enum class QuitStart { NOW, EARLIER }

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val store: QuitPlanStore
) : ViewModel() {

    var step by mutableStateOf(SetupStep.METHOD)
        private set

    var method by mutableStateOf<QuitMethod?>(null)
        private set

    var cigarettesPerDay by mutableStateOf("")
        private set

    var cigarettesPerPack by mutableStateOf(DEFAULT_PACK_SIZE.toString())
        private set

    var packPrice by mutableStateOf("")
        private set

    // Euro preselected; the user can switch to the currency their price is in.
    var currencyCode by mutableStateOf<String?>(DEFAULT_CURRENCY)
        private set

    var quitStart by mutableStateOf(QuitStart.NOW)
        private set

    var earlierQuitDate by mutableStateOf<LocalDate?>(null)
        private set

    // Gradual pace: one of PACE_OPTIONS, or a custom number of weeks.
    var presetWeeks by mutableIntStateOf(DEFAULT_PACE_WEEKS)
        private set

    var customPaceSelected by mutableStateOf(false)
        private set

    var customWeeks by mutableIntStateOf(DEFAULT_CUSTOM_WEEKS)
        private set

    // Waking hours, minutes after midnight. Bedtime may be after midnight.
    var wakeMinutes by mutableIntStateOf(QuitPlan.DEFAULT_WAKE_MINUTES)
        private set

    var sleepMinutes by mutableIntStateOf(QuitPlan.DEFAULT_SLEEP_MINUTES)
        private set

    // Length of the waking day in minutes (bedtime after midnight wraps around).
    val awakeMinutes: Int
        get() = (sleepMinutes - wakeMinutes + MINUTES_PER_DAY) % MINUTES_PER_DAY

    val awakeHoursError: Boolean
        get() = awakeMinutes < MIN_AWAKE_MINUTES

    // Cutting down has the extra waking-hours page.
    val totalSteps: Int
        get() = if (method == QuitMethod.GRADUAL) 4 else 3

    val paceWeeks: Int
        get() = if (customPaceSelected) customWeeks else presetWeeks

    var saving by mutableStateOf(false)
        private set

    // Set once the plan has been written, so the screen can hand back to the app (when editing).
    var saved by mutableStateOf(false)
        private set

    // The plan being edited ("Change plan"), or null on first setup.
    private var originalPlan: QuitPlan? = null

    // Field errors appear once the user has typed something wrong, or tried to continue with a
    // field still empty/invalid, never on an untouched page.
    private var showAllErrors by mutableStateOf(false)

    val cigarettesPerDayError: Boolean
        get() = shouldFlag(cigarettesPerDay) && parsedCigarettesPerDay() == null

    val cigarettesPerPackError: Boolean
        get() = shouldFlag(cigarettesPerPack) && parsedCigarettesPerPack() == null

    // Price may be left empty (money saved just won't be shown), so only a filled-in bad value errs.
    val packPriceError: Boolean
        get() = packPrice.isNotBlank() && parsedPackPrice() == null

    // A price means nothing without its currency; flagged once the user tries to continue.
    val currencyError: Boolean
        get() = showAllErrors && parsedPackPrice() != null && currencyCode == null

    val weeklyLimitsPreview: List<Int>
        get() = QuitPlan.weeklyLimits(parsedCigarettesPerDay() ?: 0, paceWeeks)

    private fun shouldFlag(value: String) = value.isNotBlank() || showAllErrors

    // Editing: start from the current plan rather than a blank form. Runs once per setup session,
    // so returning to the screen (or rotating) doesn't overwrite what the user has changed since.
    fun prefillFrom(plan: QuitPlan) {
        if (originalPlan != null) return
        originalPlan = plan
        method = plan.method
        cigarettesPerDay = plan.cigarettesPerDay.toString()
        cigarettesPerPack = plan.cigarettesPerPack.toString()
        packPrice = plan.packPrice?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty()
        currencyCode = plan.currencyCode ?: DEFAULT_CURRENCY
        when (plan.method) {
            // Keep the recorded quit day; picking "Starting now" would restart the count.
            QuitMethod.QUIT_NOW -> {
                quitStart = QuitStart.EARLIER
                earlierQuitDate = plan.smokeFreeDate
            }
            QuitMethod.GRADUAL -> {
                wakeMinutes = plan.wakeMinutes
                sleepMinutes = plan.sleepMinutes
                val weeks = ((plan.smokeFreeDate.toEpochDay() - plan.startDate().toEpochDay()) / 7)
                    .toInt().coerceIn(MIN_CUSTOM_WEEKS, MAX_CUSTOM_WEEKS)
                if (weeks in PACE_OPTIONS) {
                    presetWeeks = weeks
                } else {
                    customWeeks = weeks
                    customPaceSelected = true
                }
            }
        }
    }

    fun selectMethod(value: QuitMethod) { method = value }
    fun onCigarettesPerDayChanged(value: String) { cigarettesPerDay = value.filter(Char::isDigit).take(3) }
    fun onCigarettesPerPackChanged(value: String) { cigarettesPerPack = value.filter(Char::isDigit).take(3) }
    fun onPackPriceChanged(value: String) {
        packPrice = value.filter { it.isDigit() || it == '.' || it == ',' }.take(8)
    }
    fun selectCurrency(code: String) { currencyCode = code }
    fun selectQuitStart(value: QuitStart) { quitStart = value }
    fun onEarlierQuitDatePicked(date: LocalDate) {
        earlierQuitDate = date
        quitStart = QuitStart.EARLIER
    }
    fun selectPace(weeks: Int) {
        presetWeeks = weeks
        customPaceSelected = false
    }
    fun onWakeTimePicked(minutes: Int) { wakeMinutes = minutes }
    fun onSleepTimePicked(minutes: Int) { sleepMinutes = minutes }
    fun selectCustomPace() { customPaceSelected = true }
    fun onCustomWeeksChanged(weeks: Int) { customWeeks = weeks.coerceIn(MIN_CUSTOM_WEEKS, MAX_CUSTOM_WEEKS) }

    fun next() {
        when (step) {
            SetupStep.METHOD -> if (method != null) step = SetupStep.HABITS
            SetupStep.HABITS -> {
                if (habitsValid()) {
                    showAllErrors = false
                    step = SetupStep.DETAILS
                } else {
                    showAllErrors = true
                }
            }
            SetupStep.DETAILS -> if (method == QuitMethod.GRADUAL) step = SetupStep.AWAKE else finish()
            SetupStep.AWAKE -> finish()
        }
    }

    // Returns false when already on the first page (so the system Back can leave the app).
    fun back(): Boolean {
        step = when (step) {
            SetupStep.METHOD -> return false
            SetupStep.HABITS -> SetupStep.METHOD
            SetupStep.DETAILS -> SetupStep.HABITS
            SetupStep.AWAKE -> SetupStep.DETAILS
        }
        return true
    }

    val canFinish: Boolean
        get() = when (method) {
            QuitMethod.QUIT_NOW -> quitStart == QuitStart.NOW || earlierQuitDate != null
            QuitMethod.GRADUAL -> !awakeHoursError
            null -> false
        }

    private fun habitsValid() =
        parsedCigarettesPerDay() != null && parsedCigarettesPerPack() != null && !packPriceError &&
            (parsedPackPrice() == null || currencyCode != null)

    // Saving the plan is all it takes: the app is watching the store and moves on to Home.
    private fun finish() {
        val chosenMethod = method ?: return
        val perDay = parsedCigarettesPerDay() ?: return
        val perPack = parsedCigarettesPerPack() ?: return
        if (saving || !canFinish) return

        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        val original = originalPlan
        val plan = when (chosenMethod) {
            QuitMethod.QUIT_NOW -> {
                val earlier = earlierQuitDate.takeIf { quitStart == QuitStart.EARLIER }
                QuitPlan(
                    method = chosenMethod,
                    cigarettesPerDay = perDay,
                    cigarettesPerPack = perPack,
                    packPrice = parsedPackPrice(),
                    currencyCode = currencyCode,
                    // Same quit day as before: keep its exact time instead of midnight.
                    startedAtMillis = original
                        ?.takeIf { it.method == QuitMethod.QUIT_NOW && earlier != null && it.smokeFreeDate == earlier }
                        ?.startedAtMillis
                        ?: earlier?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
                        ?: now,
                    smokeFreeDate = earlier ?: today
                )
            }
            QuitMethod.GRADUAL -> {
                // Editing a gradual plan without changing its pace or starting amount (e.g. only the
                // price) keeps it running from its original start instead of restarting today.
                val kept = original?.takeIf {
                    it.method == QuitMethod.GRADUAL && it.cigarettesPerDay == perDay &&
                        it.smokeFreeDate == it.startDate().plusWeeks(paceWeeks.toLong())
                }
                QuitPlan(
                    method = chosenMethod,
                    cigarettesPerDay = perDay,
                    cigarettesPerPack = perPack,
                    packPrice = parsedPackPrice(),
                    currencyCode = currencyCode,
                    startedAtMillis = kept?.startedAtMillis ?: now,
                    smokeFreeDate = kept?.smokeFreeDate ?: today.plusWeeks(paceWeeks.toLong()),
                    wakeMinutes = wakeMinutes,
                    sleepMinutes = sleepMinutes,
                    // Same schedule as before: keep any pace changes made since.
                    paceChanges = kept?.paceChanges.orEmpty()
                )
            }
        }

        saving = true
        viewModelScope.launch {
            store.save(plan)
            saving = false
            saved = true
        }
    }

    private fun parsedCigarettesPerDay(): Int? = cigarettesPerDay.toIntOrNull()?.takeIf { it in 1..MAX_PER_DAY }
    private fun parsedCigarettesPerPack(): Int? = cigarettesPerPack.toIntOrNull()?.takeIf { it in 1..MAX_PER_PACK }
    private fun parsedPackPrice(): Double? =
        packPrice.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= MAX_PACK_PRICE }

    companion object {
        const val DEFAULT_PACK_SIZE = 20
        const val DEFAULT_PACE_WEEKS = 4
        const val DEFAULT_CURRENCY = "EUR"
        val PACE_OPTIONS = listOf(2, 4, 8)
        const val DEFAULT_CUSTOM_WEEKS = 12
        const val MIN_CUSTOM_WEEKS = 1
        const val MAX_CUSTOM_WEEKS = 52
        private const val MINUTES_PER_DAY = 24 * 60
        // Shorter "days" would squeeze the cigarettes too close together to be a useful timer.
        const val MIN_AWAKE_MINUTES = 4 * 60
        private const val MAX_PER_DAY = 200
        private const val MAX_PER_PACK = 100
        private const val MAX_PACK_PRICE = 1000.0
    }
}
