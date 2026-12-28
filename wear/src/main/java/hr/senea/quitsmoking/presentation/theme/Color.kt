package hr.senea.quitsmoking.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme

// Same leaf / sky / mist / ember palette as the phone app (mobile ui/theme/Color.kt's *Dark values). Wear OS is
// always dark, so there's no light variant.
private val LeafPrimaryDark = Color(0xFF8FD9A6)
private val LeafOnPrimaryDark = Color(0xFF00391B)
private val LeafPrimaryContainerDark = Color(0xFF10522C)
private val LeafOnPrimaryContainerDark = Color(0xFFB4F1C4)
private val SkySecondaryDark = Color(0xFF9CCCEB)
private val SkyOnSecondaryDark = Color(0xFF003549)
private val SkySecondaryContainerDark = Color(0xFF1B4A63)
private val SkyOnSecondaryContainerDark = Color(0xFFCBE6FA)
private val EmberTertiaryDark = Color(0xFFFFB598)
private val EmberOnTertiaryDark = Color(0xFF5A1B00)
private val EmberTertiaryContainerDark = Color(0xFF7F2D0A)
private val EmberOnTertiaryContainerDark = Color(0xFFFFDBCD)
private val MistBackgroundDark = Color(0xFF0F1511)
private val MistOnBackgroundDark = Color(0xFFDFE5DD)
private val MistSurfaceLowDark = Color(0xFF1B211D)
private val MistSurfaceDark = Color(0xFF262C27)
private val MistSurfaceHighDark = Color(0xFF303731)
private val MistOnSurfaceVariantDark = Color(0xFFBFCABF)
private val MistOutlineDark = Color(0xFF899389)
private val ErrorDark = Color(0xFFF2B8B5)
private val OnErrorDark = Color(0xFF601410)
private val ErrorContainerDark = Color(0xFF8C1D18)
private val OnErrorContainerDark = Color(0xFFF9DEDC)

internal val WearColorScheme = ColorScheme(
    primary = LeafPrimaryDark,
    onPrimary = LeafOnPrimaryDark,
    primaryContainer = LeafPrimaryContainerDark,
    onPrimaryContainer = LeafOnPrimaryContainerDark,
    secondary = SkySecondaryDark,
    onSecondary = SkyOnSecondaryDark,
    secondaryContainer = SkySecondaryContainerDark,
    onSecondaryContainer = SkyOnSecondaryContainerDark,
    tertiary = EmberTertiaryDark,
    onTertiary = EmberOnTertiaryDark,
    tertiaryContainer = EmberTertiaryContainerDark,
    onTertiaryContainer = EmberOnTertiaryContainerDark,
    surfaceContainerLow = MistSurfaceLowDark,
    surfaceContainer = MistSurfaceDark,
    surfaceContainerHigh = MistSurfaceHighDark,
    onSurface = MistOnBackgroundDark,
    onSurfaceVariant = MistOnSurfaceVariantDark,
    outline = MistOutlineDark,
    background = MistBackgroundDark,
    onBackground = MistOnBackgroundDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)
