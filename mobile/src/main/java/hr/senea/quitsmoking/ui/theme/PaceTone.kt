package hr.senea.quitsmoking.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import hr.senea.quitsmoking.data.plan.Pace

// The color of the "today" box while cutting down, in the app and on the widgets: green when one
// is allowed now, orange when not (yet), red once over the day's limit. The box always says the
// same in words too.
enum class PaceTone {
    ALLOWED, NOT_YET, OVER;

    fun box(dark: Boolean): Color = when (this) {
        ALLOWED -> if (dark) LeafPrimaryContainerDark else LeafPrimaryContainerLight
        NOT_YET -> if (dark) WaitContainerDark else WaitContainerLight
        OVER -> if (dark) OverContainerDark else OverContainerLight
    }

    // Text and icons on the box.
    fun content(dark: Boolean): Color = when (this) {
        ALLOWED -> if (dark) LeafOnPrimaryContainerDark else LeafOnPrimaryContainerLight
        NOT_YET -> if (dark) OnWaitContainerDark else OnWaitContainerLight
        OVER -> if (dark) OnOverContainerDark else OnOverContainerLight
    }

    companion object {
        fun of(pace: Pace, over: Boolean): PaceTone = when {
            over -> OVER
            pace == Pace.Allowed -> ALLOWED
            else -> NOT_YET
        }
    }
}

// The app's colors with the box as the background, for the widgets.
internal fun ColorScheme.onBox(tone: PaceTone, dark: Boolean): ColorScheme {
    val content = tone.content(dark)
    return copy(
        surface = tone.box(dark),
        onSurface = content,
        onSurfaceVariant = content,
        primary = content,
        // Red text wouldn't show on the red box; its words still say it.
        error = if (tone == PaceTone.OVER) content else error,
        // The craving button, so it stands out from a green box.
        primaryContainer = surface,
        onPrimaryContainer = onSurface
    )
}
