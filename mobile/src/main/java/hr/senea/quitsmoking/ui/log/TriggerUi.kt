package hr.senea.quitsmoking.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.log.Trigger

val Trigger.label: Int
    get() = when (this) {
        Trigger.COFFEE -> R.string.trigger_coffee
        Trigger.MEAL -> R.string.trigger_meal
        Trigger.STRESS -> R.string.trigger_stress
        Trigger.BREAK -> R.string.trigger_break
        Trigger.SOCIAL -> R.string.trigger_social
        Trigger.ALCOHOL -> R.string.trigger_alcohol
        Trigger.BOREDOM -> R.string.trigger_boredom
        Trigger.DRIVING -> R.string.trigger_driving
        Trigger.OTHER -> R.string.trigger_other
    }

val Trigger.icon: ImageVector
    get() = when (this) {
        Trigger.COFFEE -> Icons.Outlined.Coffee
        Trigger.MEAL -> Icons.Outlined.Restaurant
        Trigger.STRESS -> Icons.Outlined.Psychology
        Trigger.BREAK -> Icons.Outlined.WorkOutline
        Trigger.SOCIAL -> Icons.Outlined.Groups
        Trigger.ALCOHOL -> Icons.Outlined.LocalBar
        Trigger.BOREDOM -> Icons.Outlined.HourglassEmpty
        Trigger.DRIVING -> Icons.Outlined.DirectionsCar
        Trigger.OTHER -> Icons.Outlined.MoreHoriz
    }

// Optional, single choice, in the order given: tapping the chosen one again clears it.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriggerChips(triggers: List<Trigger>, selected: Trigger?, onSelect: (Trigger?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        triggers.forEach { trigger ->
            FilterChip(
                selected = trigger == selected,
                onClick = { onSelect(if (trigger == selected) null else trigger) },
                label = { Text(stringResource(trigger.label)) },
                leadingIcon = { Icon(trigger.icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }
    }
}
