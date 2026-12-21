package hr.senea.quitsmoking.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val DOT_COUNT = 3
private const val CYCLE_MILLIS = 1200
private const val DOT_STAGGER_MILLIS = 160

// Three dots that swell and brighten one after another: a quieter in-button "working…" cue than
// a spinner, at a fixed small size so it sits inside a button without resizing it.
@Composable
fun LoadingDots(
    color: Color,
    modifier: Modifier = Modifier,
    dotSize: Dp = 7.dp,
    spacing: Dp = 6.dp
) {
    val transition = rememberInfiniteTransition(label = "loadingDots")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(DOT_COUNT) { index ->
            val pulse by transition.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = CYCLE_MILLIS
                        0f at 0 using FastOutSlowInEasing
                        1f at 320 using FastOutSlowInEasing
                        0f at 640
                    },
                    initialStartOffset = StartOffset(index * DOT_STAGGER_MILLIS)
                ),
                label = "loadingDot$index"
            )
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        val scale = 0.6f + 0.4f * pulse
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.35f + 0.65f * pulse
                    }
                    .background(color, CircleShape)
            )
        }
    }
}
