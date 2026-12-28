package hr.senea.quitsmoking.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

// Fixed leaf / sky / mist / ember palette in both modes. No dynamic (wallpaper) color, so the app always looks
// like itself. Roles not listed fall back to Material's light/dark defaults.
internal val LightColorScheme = lightColorScheme(
    primary = LeafPrimaryLight,
    onPrimary = LeafOnPrimaryLight,
    primaryContainer = LeafPrimaryContainerLight,
    onPrimaryContainer = LeafOnPrimaryContainerLight,
    secondary = SkySecondaryLight,
    onSecondary = SkyOnSecondaryLight,
    secondaryContainer = SkySecondaryContainerLight,
    onSecondaryContainer = SkyOnSecondaryContainerLight,
    tertiary = EmberTertiaryLight,
    onTertiary = EmberOnTertiaryLight,
    tertiaryContainer = EmberTertiaryContainerLight,
    onTertiaryContainer = EmberOnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = MistBackgroundLight,
    onBackground = MistOnBackgroundLight,
    surface = MistBackgroundLight,
    onSurface = MistOnBackgroundLight,
    surfaceVariant = MistSurfaceVariantLight,
    onSurfaceVariant = MistOnSurfaceVariantLight,
    surfaceTint = LeafPrimaryLight,
    outline = MistOutlineLight,
    outlineVariant = MistOutlineVariantLight,
    surfaceDim = MistSurfaceDimLight,
    surfaceBright = MistSurfaceBrightLight,
    surfaceContainerLowest = MistSurfaceContainerLowestLight,
    surfaceContainerLow = MistSurfaceContainerLowLight,
    surfaceContainer = MistSurfaceContainerLight,
    surfaceContainerHigh = MistSurfaceContainerHighLight,
    surfaceContainerHighest = MistSurfaceContainerHighestLight
)

internal val DarkColorScheme = darkColorScheme(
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
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = MistBackgroundDark,
    onBackground = MistOnBackgroundDark,
    surface = MistBackgroundDark,
    onSurface = MistOnBackgroundDark,
    surfaceVariant = MistSurfaceVariantDark,
    onSurfaceVariant = MistOnSurfaceVariantDark,
    surfaceTint = LeafPrimaryDark,
    outline = MistOutlineDark,
    outlineVariant = MistOutlineVariantDark,
    surfaceDim = MistSurfaceDimDark,
    surfaceBright = MistSurfaceBrightDark,
    surfaceContainerLowest = MistSurfaceContainerLowestDark,
    surfaceContainerLow = MistSurfaceContainerLowDark,
    surfaceContainer = MistSurfaceContainerDark,
    surfaceContainerHigh = MistSurfaceContainerHighDark,
    surfaceContainerHighest = MistSurfaceContainerHighestDark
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
