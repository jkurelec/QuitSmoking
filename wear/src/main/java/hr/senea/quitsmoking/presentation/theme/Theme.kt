package hr.senea.quitsmoking.presentation.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material3.MaterialTheme

// The phone app's teal / ash / ember palette on the watch (see Color.kt). Shapes and typography stay
// on the Wear Material defaults, which are tuned for round and square screens.
@Composable
fun QuitSmokingTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = WearColorScheme,
        content = content
    )
}
