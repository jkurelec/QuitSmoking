package hr.senea.quitsmoking.ui.common

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hr.senea.quitsmoking.R

// Google's sign-in branding guidelines fix the logo lockup, colors and type (the "Neutral"
// light/dark variant below), not this app's theme — but they do allow the pill shape, so
// the button takes the app's standard button shape to sit consistently next to the other buttons.
// https://developers.google.com/identity/branding-guidelines
@Composable
fun GoogleSignInButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val darkTheme = isSystemInDarkTheme()
    val backgroundColor = if (darkTheme) Color(0xFF131314) else Color(0xFFFFFFFF)
    val contentColor = if (darkTheme) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
    val borderColor = if (darkTheme) Color(0xFF8E918F) else Color(0xFF747775)

    OutlinedButton(
        // While loading the button keeps its normal (enabled) look so the dots read clearly;
        // repeat taps are just ignored.
        onClick = { if (!loading) onClick() },
        enabled = enabled || loading,
        border = BorderStroke(1.dp, borderColor),
        shape = ButtonDefaults.shape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = backgroundColor,
            contentColor = contentColor,
            disabledContainerColor = backgroundColor,
            disabledContentColor = contentColor.copy(alpha = 0.38f)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        // The logo + label stay laid out (just invisible) under the dots, so the button doesn't
        // change size when loading starts or stops.
        Box(contentAlignment = Alignment.Center) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(if (loading) 0f else 1f)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_google_logo),
                    contentDescription = null,
                    modifier = Modifier.height(20.dp)
                )
                Text(
                    text = text,
                    color = contentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
            if (loading) {
                LoadingDots(color = contentColor)
            }
        }
    }
}

// "OR" divider followed by the Google button, as used under the auth forms.
// Google sign-in itself isn't wired up yet (it needs a Google Cloud OAuth client and a backend
// endpoint); until then the button just says so.
@Composable
fun GoogleSection(enabled: Boolean = true) {
    val context = LocalContext.current
    val comingSoon = stringResource(R.string.google_coming_soon)

    Spacer(modifier = Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.divider_or),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(16.dp))
    GoogleSignInButton(
        text = stringResource(R.string.action_continue_with_google),
        onClick = { Toast.makeText(context, comingSoon, Toast.LENGTH_SHORT).show() },
        enabled = enabled
    )
}
