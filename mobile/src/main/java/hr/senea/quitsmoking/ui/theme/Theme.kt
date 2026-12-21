package hr.senea.quitsmoking.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Fixed teal / ash / ember palette in both modes. No dynamic (wallpaper) color, so the app always looks
// like itself. Roles not listed fall back to Material's light/dark defaults.
internal val LightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = TealOnPrimaryLight,
    primaryContainer = TealPrimaryContainerLight,
    onPrimaryContainer = TealOnPrimaryContainerLight,
    secondary = AshSecondaryLight,
    onSecondary = AshOnSecondaryLight,
    secondaryContainer = AshSecondaryContainerLight,
    onSecondaryContainer = AshOnSecondaryContainerLight,
    tertiary = EmberTertiaryLight,
    onTertiary = EmberOnTertiaryLight,
    tertiaryContainer = EmberTertiaryContainerLight,
    onTertiaryContainer = EmberOnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = AshBackgroundLight,
    onBackground = AshOnBackgroundLight,
    surface = AshBackgroundLight,
    onSurface = AshOnBackgroundLight,
    surfaceVariant = AshSurfaceVariantLight,
    onSurfaceVariant = AshOnSurfaceVariantLight,
    surfaceTint = TealPrimaryLight,
    outline = AshOutlineLight,
    outlineVariant = AshOutlineVariantLight,
    surfaceDim = AshSurfaceDimLight,
    surfaceBright = AshSurfaceBrightLight,
    surfaceContainerLowest = AshSurfaceContainerLowestLight,
    surfaceContainerLow = AshSurfaceContainerLowLight,
    surfaceContainer = AshSurfaceContainerLight,
    surfaceContainerHigh = AshSurfaceContainerHighLight,
    surfaceContainerHighest = AshSurfaceContainerHighestLight
)

internal val DarkColorScheme = darkColorScheme(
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
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = AshBackgroundDark,
    onBackground = AshOnBackgroundDark,
    surface = AshBackgroundDark,
    onSurface = AshOnBackgroundDark,
    surfaceVariant = AshSurfaceVariantDark,
    onSurfaceVariant = AshOnSurfaceVariantDark,
    surfaceTint = TealPrimaryDark,
    outline = AshOutlineDark,
    outlineVariant = AshOutlineVariantDark,
    surfaceDim = AshSurfaceDimDark,
    surfaceBright = AshSurfaceBrightDark,
    surfaceContainerLowest = AshSurfaceContainerLowestDark,
    surfaceContainerLow = AshSurfaceContainerLowDark,
    surfaceContainer = AshSurfaceContainerDark,
    surfaceContainerHigh = AshSurfaceContainerHighDark,
    surfaceContainerHighest = AshSurfaceContainerHighestDark
)

@Composable
fun QuitSmokingTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
