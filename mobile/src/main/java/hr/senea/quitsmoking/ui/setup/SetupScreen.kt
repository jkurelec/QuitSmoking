package hr.senea.quitsmoking.ui.setup

import androidx.activity.compose.BackHandler
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import hr.senea.quitsmoking.ui.common.formatDuration
import hr.senea.quitsmoking.ui.common.rememberClockFormatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SmokeFree
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.QuitMethod
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.common.CenteredForm
import hr.senea.quitsmoking.ui.common.ChoiceCard
import hr.senea.quitsmoking.ui.common.PrimaryButton
import hr.senea.quitsmoking.ui.common.ScreenTitle
import hr.senea.quitsmoking.ui.common.WeeklySchedule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

// First-run setup. Finishing it saves the plan, and the app moves on to Home by itself.
// When editing ("Change plan"), existingPlan pre-fills the form and onCancel returns to Home with
// the plan untouched; on first setup both are null and Back on page 1 leaves the app.
@Composable
fun SetupScreen(
    viewModel: SetupViewModel = hiltViewModel(),
    existingPlan: QuitPlan? = null,
    onCancel: (() -> Unit)? = null,
    onSaved: () -> Unit = {}
) {
    LaunchedEffect(existingPlan) { existingPlan?.let(viewModel::prefillFrom) }
    LaunchedEffect(viewModel.saved) { if (viewModel.saved) onSaved() }

    // Back steps through the pages; on the first page it cancels editing, or leaves the app.
    BackHandler(enabled = viewModel.step != SetupStep.METHOD || onCancel != null) {
        if (!viewModel.back()) onCancel?.invoke()
    }

    CenteredForm {
        AnimatedContent(
            targetState = viewModel.step,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (slideInHorizontally { w -> if (forward) w / 3 else -w / 3 } + fadeIn()) togetherWith
                    (slideOutHorizontally { w -> if (forward) -w / 3 else w / 3 } + fadeOut())
            },
            label = "setupStep"
        ) { step ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                when (step) {
                    SetupStep.METHOD -> MethodPage(viewModel, onCancel)
                    SetupStep.HABITS -> HabitsPage(viewModel)
                    SetupStep.DETAILS -> when (viewModel.method) {
                        QuitMethod.GRADUAL -> PacePage(viewModel)
                        else -> QuitDayPage(viewModel)
                    }
                    SetupStep.AWAKE -> AwakePage(viewModel)
                }
            }
        }
    }
}

@Composable
private fun MethodPage(viewModel: SetupViewModel, onCancel: (() -> Unit)?) {
    ScreenTitle(
        title = stringResource(R.string.setup_method_title),
        subtitle = stringResource(R.string.setup_step_method, 1, viewModel.totalSteps)
    )

    Column(modifier = Modifier.selectableGroup()) {
        ChoiceCard(
            title = stringResource(R.string.setup_method_now_title),
            description = stringResource(R.string.setup_method_now_description),
            selected = viewModel.method == QuitMethod.QUIT_NOW,
            onClick = { viewModel.selectMethod(QuitMethod.QUIT_NOW) },
            icon = Icons.Outlined.SmokeFree
        )
        Spacer(modifier = Modifier.height(12.dp))
        ChoiceCard(
            title = stringResource(R.string.setup_method_gradual_title),
            description = stringResource(R.string.setup_method_gradual_description),
            selected = viewModel.method == QuitMethod.GRADUAL,
            onClick = { viewModel.selectMethod(QuitMethod.GRADUAL) },
            icon = Icons.AutoMirrored.Outlined.TrendingDown
        )
    }

    Spacer(modifier = Modifier.height(24.dp))

    PrimaryButton(
        text = stringResource(R.string.setup_action_continue),
        onClick = viewModel::next,
        enabled = viewModel.method != null
    )

    if (onCancel != null) {
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.setup_action_keep_plan))
        }
    }
}

@Composable
private fun HabitsPage(viewModel: SetupViewModel) {
    val focusManager = LocalFocusManager.current
    val currencies = remember { currencyOptions() }

    ScreenTitle(
        title = stringResource(R.string.setup_habits_title),
        subtitle = stringResource(R.string.setup_step_habits, 2, viewModel.totalSteps)
    )

    OutlinedTextField(
        value = viewModel.cigarettesPerDay,
        onValueChange = viewModel::onCigarettesPerDayChanged,
        label = { Text(stringResource(R.string.setup_label_per_day)) },
        isError = viewModel.cigarettesPerDayError,
        supportingText = if (viewModel.cigarettesPerDayError) {
            { Text(stringResource(R.string.setup_error_per_day)) }
        } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        value = viewModel.cigarettesPerPack,
        onValueChange = viewModel::onCigarettesPerPackChanged,
        label = { Text(stringResource(R.string.setup_label_per_pack)) },
        isError = viewModel.cigarettesPerPackError,
        supportingText = if (viewModel.cigarettesPerPackError) {
            { Text(stringResource(R.string.setup_error_per_pack)) }
        } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    // Price and its currency side by side (euro preselected, changeable).
    val selectedCurrency = currencies.firstOrNull { it.code == viewModel.currencyCode }
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = viewModel.packPrice,
            onValueChange = viewModel::onPackPriceChanged,
            label = { Text(stringResource(R.string.setup_label_pack_price), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            suffix = selectedCurrency?.let { currency -> { Text(currency.symbol) } },
            isError = viewModel.packPriceError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        CurrencyPicker(
            options = currencies,
            selected = selectedCurrency,
            isError = viewModel.currencyError,
            onSelect = viewModel::selectCurrency,
            modifier = Modifier.width(120.dp)
        )
    }
    Text(
        text = stringResource(
            when {
                viewModel.packPriceError -> R.string.setup_error_pack_price
                viewModel.currencyError -> R.string.setup_error_currency
                else -> R.string.setup_pack_price_hint
            }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = if (viewModel.packPriceError || viewModel.currencyError) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 4.dp)
    )

    Spacer(modifier = Modifier.height(16.dp))

    PrimaryButton(
        text = stringResource(R.string.setup_action_continue),
        onClick = {
            focusManager.clearFocus()
            viewModel.next()
        }
    )
    BackButton(viewModel)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuitDayPage(viewModel: SetupViewModel) {
    var pickingDate by remember { mutableStateOf(false) }
    val earlierDate = viewModel.earlierQuitDate

    ScreenTitle(
        title = stringResource(R.string.setup_quit_day_title),
        subtitle = stringResource(R.string.setup_step_quit_day, 3, viewModel.totalSteps)
    )

    Column(modifier = Modifier.selectableGroup()) {
        ChoiceCard(
            title = stringResource(R.string.setup_quit_now_title),
            description = stringResource(R.string.setup_quit_now_description),
            selected = viewModel.quitStart == QuitStart.NOW,
            onClick = { viewModel.selectQuitStart(QuitStart.NOW) },
            icon = Icons.Outlined.EventAvailable
        )
        Spacer(modifier = Modifier.height(12.dp))
        ChoiceCard(
            title = stringResource(R.string.setup_quit_earlier_title),
            description = if (earlierDate != null) {
                stringResource(R.string.setup_quit_earlier_picked, earlierDate.format(dateFormatter))
            } else {
                stringResource(R.string.setup_quit_earlier_description)
            },
            selected = viewModel.quitStart == QuitStart.EARLIER,
            // Choosing this always opens the calendar: the option means nothing without a day.
            onClick = { pickingDate = true },
            icon = Icons.Outlined.History
        )
    }

    Spacer(modifier = Modifier.height(24.dp))

    PrimaryButton(
        text = stringResource(R.string.setup_action_start_quit),
        onClick = viewModel::next,
        loading = viewModel.saving,
        enabled = viewModel.canFinish
    )
    BackButton(viewModel)

    if (pickingDate) {
        val todayUtcMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = earlierDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            // Only today or the past: this records a day the user already stopped.
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtcMillis
                override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
            }
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            // The picker works in UTC midnights; read the calendar day back in UTC.
                            viewModel.onEarlierQuitDatePicked(
                                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            )
                        }
                        pickingDate = false
                    },
                    enabled = state.selectedDateMillis != null
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun PacePage(viewModel: SetupViewModel) {
    val today = remember { LocalDate.now() }

    ScreenTitle(
        title = stringResource(R.string.setup_pace_title),
        subtitle = stringResource(R.string.setup_step_pace, 3, viewModel.totalSteps)
    )

    Column(modifier = Modifier.selectableGroup()) {
        SetupViewModel.PACE_OPTIONS.forEachIndexed { index, weeks ->
            if (index > 0) Spacer(modifier = Modifier.height(12.dp))
            ChoiceCard(
                title = pluralStringResource(R.plurals.setup_pace_weeks, weeks, weeks),
                description = stringResource(
                    R.string.setup_pace_smoke_free_by,
                    today.plusWeeks(weeks.toLong()).format(dateFormatter)
                ),
                selected = !viewModel.customPaceSelected && viewModel.presetWeeks == weeks,
                onClick = { viewModel.selectPace(weeks) }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        ChoiceCard(
            title = stringResource(R.string.setup_pace_custom_title),
            description = if (viewModel.customPaceSelected) {
                stringResource(
                    R.string.setup_pace_smoke_free_by,
                    today.plusWeeks(viewModel.customWeeks.toLong()).format(dateFormatter)
                )
            } else {
                stringResource(R.string.setup_pace_custom_description)
            },
            selected = viewModel.customPaceSelected,
            onClick = viewModel::selectCustomPace
        )
    }

    AnimatedVisibility(visible = viewModel.customPaceSelected) {
        CustomWeeksPicker(weeks = viewModel.customWeeks, onWeeksChange = viewModel::onCustomWeeksChanged)
    }

    Spacer(modifier = Modifier.height(16.dp))
    WeeklySchedule(
        limits = viewModel.weeklyLimitsPreview,
        smokeFreeDate = today.plusWeeks(viewModel.paceWeeks.toLong())
    )
    Spacer(modifier = Modifier.height(24.dp))

    PrimaryButton(
        text = stringResource(R.string.setup_action_continue),
        onClick = viewModel::next
    )
    BackButton(viewModel)
}

@Composable
private fun AwakePage(viewModel: SetupViewModel) {
    val clock = rememberClockFormatter()
    var picking by remember { mutableStateOf<AwakeField?>(null) }

    ScreenTitle(
        title = stringResource(R.string.setup_awake_title),
        subtitle = stringResource(R.string.setup_step_awake, 4, viewModel.totalSteps)
    )

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeCard(
            label = stringResource(R.string.setup_awake_wake),
            time = clock(viewModel.wakeMinutes),
            icon = Icons.Outlined.WbSunny,
            onClick = { picking = AwakeField.WAKE },
            modifier = Modifier.weight(1f)
        )
        TimeCard(
            label = stringResource(R.string.setup_awake_sleep),
            time = clock(viewModel.sleepMinutes),
            icon = Icons.Outlined.Bedtime,
            onClick = { picking = AwakeField.SLEEP },
            modifier = Modifier.weight(1f)
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    if (viewModel.awakeHoursError) {
        Text(
            text = stringResource(R.string.setup_awake_error),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
    } else {
        Text(
            text = stringResource(R.string.setup_awake_explain),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        val firstWeek = viewModel.weeklyLimitsPreview.firstOrNull() ?: 0
        if (firstWeek > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.setup_awake_example,
                    pluralStringResource(R.plurals.setup_pace_preview_limit, firstWeek, firstWeek),
                    formatDuration(viewModel.awakeMinutes * 60_000L / firstWeek)
                ),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))
    PrimaryButton(
        text = stringResource(R.string.setup_action_start_plan),
        onClick = viewModel::next,
        enabled = viewModel.canFinish,
        loading = viewModel.saving
    )
    BackButton(viewModel)

    picking?.let { field ->
        TimePickerDialog(
            initialMinutes = if (field == AwakeField.WAKE) viewModel.wakeMinutes else viewModel.sleepMinutes,
            onDismiss = { picking = null },
            onConfirm = { minutes ->
                if (field == AwakeField.WAKE) viewModel.onWakeTimePicked(minutes) else viewModel.onSleepTimePicked(minutes)
                picking = null
            }
        )
    }
}

private enum class AwakeField { WAKE, SLEEP }

@Composable
private fun TimeCard(
    label: String,
    time: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(onClick = onClick, modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = time, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

// Material time picker in a dialog; follows the phone's 12/24-hour setting.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(initialMinutes: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialMinutes / 60,
        initialMinutes % 60,
        DateFormat.is24HourFormat(context)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        text = { TimePicker(state = state) }
    )
}

@Composable
private fun BackButton(viewModel: SetupViewModel) {
    Spacer(modifier = Modifier.height(8.dp))
    TextButton(onClick = { viewModel.back() }, enabled = !viewModel.saving) {
        Text(stringResource(R.string.setup_action_back))
    }
}

// Read-only dropdown of currencies; shows just the code once chosen, to fit beside the price.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyPicker(
    options: List<CurrencyOption>,
    selected: CurrencyOption?,
    isError: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected?.code.orEmpty(),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.setup_label_currency), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = isError,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            // The field is narrow; the list needs room for the full currency names.
            matchAnchorWidth = false
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text("${option.code} · ${option.name}") },
                    trailingIcon = { Text(option.symbol, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = {
                        onSelect(option.code)
                        expanded = false
                    }
                )
            }
        }
    }
}

// Custom pace: a slider over 1–52 weeks, with −/+ for exact steps.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomWeeksPicker(weeks: Int, onWeeksChange: (Int) -> Unit) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = { onWeeksChange(weeks - 1) },
                enabled = weeks > SetupViewModel.MIN_CUSTOM_WEEKS
            ) {
                Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.setup_pace_fewer_weeks))
            }
            Text(
                text = pluralStringResource(R.plurals.setup_pace_weeks, weeks, weeks),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { onWeeksChange(weeks + 1) },
                enabled = weeks < SetupViewModel.MAX_CUSTOM_WEEKS
            ) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.setup_pace_more_weeks))
            }
        }
        val sliderState = rememberSliderState(
            weeks.toFloat(),
            SetupViewModel.MAX_CUSTOM_WEEKS - SetupViewModel.MIN_CUSTOM_WEEKS - 1,
            SetupViewModel.MIN_CUSTOM_WEEKS.toFloat()..SetupViewModel.MAX_CUSTOM_WEEKS.toFloat()
        )
        // Keep the thumb in step when −/+ change the value.
        LaunchedEffect(weeks) {
            if (sliderState.value.roundToInt() != weeks) sliderState.value = weeks.toFloat()
        }
        Slider(
            state = sliderState,
            onValueChange = { value ->
                sliderState.value = value
                onWeeksChange(value.roundToInt())
            }
        )
    }
}
