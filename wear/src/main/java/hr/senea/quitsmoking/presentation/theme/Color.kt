package hr.senea.quitsmoking.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme

// Same teal / ash / ember palette as the phone app (mobile ui/theme/Color.kt's *Dark values). Wear OS is
// always dark, so there's no light variant.
private val TealPrimaryDark = Color(0xFF80D5D4)
private val TealOnPrimaryDark = Color(0xFF003737)
private val TealPrimaryContainerDark = Color(0xFF004F4F)
private val TealOnPrimaryContainerDark = Color(0xFFA6EEEC)
private val AshSecondaryDark = Color(0xFFB0CCCB)
private val AshOnSecondaryDark = Color(0xFF1B3534)
private val AshSecondaryContainerDark = Color(0xFF324B4B)
private val AshOnSecondaryContainerDark = Color(0xFFCCE8E7)
private val EmberTertiaryDark = Color(0xFFFFB59D)
private val EmberOnTertiaryDark = Color(0xFF5E1600)
private val EmberTertiaryContainerDark = Color(0xFF7E2B0E)
private val EmberOnTertiaryContainerDark = Color(0xFFFFDBCF)
private val AshBackgroundDark = Color(0xFF101414)
private val AshOnBackgroundDark = Color(0xFFE0E3E3)
private val AshSurfaceLowDark = Color(0xFF1D2020)
private val AshSurfaceDark = Color(0xFF272B2A)
private val AshSurfaceHighDark = Color(0xFF323535)
private val AshOnSurfaceVariantDark = Color(0xFFBEC9C8)
private val AshOutlineDark = Color(0xFF889392)
private val ErrorDark = Color(0xFFF2B8B5)
private val OnErrorDark = Color(0xFF601410)
private val ErrorContainerDark = Color(0xFF8C1D18)
private val OnErrorContainerDark = Color(0xFFF9DEDC)

internal val WearColorScheme = ColorScheme(
    primary = TealPrimaryDark,
    onPrimary = TealOnPrimaryDark,
    primaryContainer = TealPrimaryContainerDark,
    onPrimaryContainer = TealOnPrimaryContainerDark,
    secondary = AshSecondaryDark,
    onSecondary = AshOnSecondaryDark,
    secondaryContainer = AshSecondaryContainerDark,
    onSecondaryContainer = AshOnSecondaryContainerDark,
    tertiary = EmberTertiaryDark,
    onTertiary = EmberOnTertiaryDark,
    tertiaryContainer = EmberTertiaryContainerDark,
    onTertiaryContainer = EmberOnTertiaryContainerDark,
    surfaceContainerLow = AshSurfaceLowDark,
    surfaceContainer = AshSurfaceDark,
    surfaceContainerHigh = AshSurfaceHighDark,
    onSurface = AshOnBackgroundDark,
    onSurfaceVariant = AshOnSurfaceVariantDark,
    outline = AshOutlineDark,
    background = AshBackgroundDark,
    onBackground = AshOnBackgroundDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)
