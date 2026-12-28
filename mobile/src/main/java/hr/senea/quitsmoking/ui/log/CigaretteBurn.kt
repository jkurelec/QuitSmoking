package hr.senea.quitsmoking.ui.log

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val BURN_MILLIS = 3_600
private const val HOLD_MILLIS = 500L

// Shown once a cigarette has been recorded, from the app or the widget: just the cigarette, over
// whatever is on screen, burning down to the filter and being put out. The record is saved before this
// starts, so a tap (or back) just skips it. The message is for screen readers. With system
// animations off, only the burnt-out end is shown for a moment.
@Composable
fun CigaretteBurnDialog(message: String, onFinished: () -> Unit) {
    val finished by rememberUpdatedState(onFinished)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(BURN_MILLIS, easing = LinearEasing))
        delay(HOLD_MILLIS)
        finished()
    }
    Dialog(onDismissRequest = onFinished) {
        // No dimming behind it either.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        CigaretteBurn(
            progress = { progress.value },
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .testTag("cigarette_burn")
                .semantics {
                    contentDescription = message
                    liveRegion = LiveRegionMode.Polite
                }
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onFinished)
        )
    }
}

// A cigarette's own colors, the same in light and dark.
private val Paper = Color(0xFFFBF8F1)
private val PaperShade = Color(0xFFD9D4C8)
private val Filter = Color(0xFFE0A15E)
private val FilterShade = Color(0xFFB97A3C)
private val FilterBand = Color(0xFFC9A227)
private val Char = Color(0xFF3B2A22)
private val Ash = Color(0xFFA7A9A8)
private val AshShade = Color(0xFF6E7170)
private val EmberHot = Color(0xFFFFB347)
private val EmberCool = Color(0xFFD9481C)

// The moments of the animation: burnt down, tipping over, pressed down, and put out.
private const val BURN_END = 0.56f
private const val TILT_START = 0.60f
private const val PRESS_START = 0.70f
private const val PRESSED = 0.75f
private const val PUT_OUT = 0.90f
private const val TILT_DEGREES = 90f
private val MaxAsh = 26.dp
private const val SPARKS = 7
private const val SMOKE_COUNT = 90
private const val SMOKE_LIFE = 0.19f

// How much of the paper is gone at a moment: one long drag, quick in the middle.
internal fun burntFraction(progress: Float): Float {
    val t = (progress / BURN_END).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// 0 before `from`, 1 after `to`, easing in between.
private fun ease(progress: Float, from: Float, to: Float): Float {
    val t = ((progress - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// How brightly the tip glows: up with the drag, then low until it's put out.
private fun glow(progress: Float): Float =
    if (progress < BURN_END) 0.35f + 0.65f * sin(progress / BURN_END * PI.toFloat())
    else 0.35f * (1f - ease(progress, PRESSED, PUT_OUT))

// The whole animation as a function of progress (0..1), so any moment can be drawn on its own.
@Composable
internal fun CigaretteBurn(progress: () -> Float, modifier: Modifier = Modifier) {
    val smoke = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier) { drawCigarette(progress(), smoke) }
}

private fun DrawScope.drawCigarette(p: Float, smoke: Color) {
    val thickness = 18.dp.toPx()
    val length = minOf(size.width, 250.dp.toPx())
    val left = (size.width - length) / 2f
    val top = size.height - thickness - 22.dp.toPx()
    val middle = top + thickness / 2f
    val paperStart = left + length * 0.27f
    val paperLength = length * 0.73f - 6.dp.toPx()
    // A little paper is left at the filter.
    val burnLength = paperLength * 0.93f
    val emberWidth = 4.dp.toPx()
    val stub = 3.dp.toPx()
    // Pressing it out crumples what's left of the paper.
    fun tipAt(progress: Float) =
        paperStart + paperLength - burnLength * burntFraction(progress) - 6.dp.toPx() * ease(progress, PRESS_START, PRESSED)
    // Where the burning end is: lifted a little as it tips over, then pressed down.
    fun endAt(progress: Float) = Offset(
        tipAt(progress) + emberWidth + stub,
        middle - 16.dp.toPx() * ease(progress, TILT_START, PRESS_START) + 26.dp.toPx() * ease(progress, PRESS_START, PRESSED)
    )
    val end = endAt(p)

    // Smoke, behind the cigarette: one wisp, made of overlapping soft circles that leave the tip,
    // drift up, spread and fade.
    for (i in 0 until SMOKE_COUNT) {
        val born = i / SMOKE_COUNT.toFloat() * PRESSED
        val age = (p - born) / SMOKE_LIFE
        if (age <= 0f || age >= 1f) continue
        val from = endAt(born)
        val sway = sin(age * 5f + born * 12f) * 12.dp.toPx() * age
        val center = Offset(from.x - stub - emberWidth + sway, from.y - age * (from.y - 10.dp.toPx()))
        softCircle(smoke, 0.20f * (1f - age) * (age * 8f).coerceAtMost(1f), center, (5.dp + 15.dp * age).toPx())
    }

    // Put out: a smudge of ash under it and one last breath of smoke.
    val smudge = ease(p, PRESS_START, PUT_OUT)
    if (smudge > 0f) {
        val spread = Size(34.dp.toPx() * smudge, 6.dp.toPx() * smudge)
        val ground = Offset(end.x, middle + 10.dp.toPx())
        drawOval(AshShade.copy(alpha = 0.55f * smudge), Offset(ground.x - spread.width / 2f, ground.y - spread.height / 2f), spread)
    }
    val breath = (p - PRESSED) / (1f - PRESSED)
    if (breath > 0f && breath < 1f) {
        for (side in -1..1) {
            val center = Offset(end.x + side * (6.dp + 14.dp * breath).toPx(), end.y - 60.dp.toPx() * breath * (1f - 0.2f * side * side))
            softCircle(smoke, 0.30f * (1f - breath), center, (10.dp + 18.dp * breath).toPx())
        }
    }

    // Stood upright on its burning end, with a small twist while it's being put out.
    val twist = if (p in PRESSED..PUT_OUT) 9f * sin((p - PRESSED) / (PUT_OUT - PRESSED) * 4f * PI.toFloat()) else 0f
    val tilt = TILT_DEGREES * ease(p, TILT_START, PRESS_START) + twist
    withTransform({
        translate(0f, end.y - middle)
        rotate(tilt, Offset(end.x, middle))
    }) {
        drawBody(p, left, top, thickness, paperStart, tipAt(p), emberWidth, stub)
    }

    // The ash drops off once it has burnt down.
    val since = (p - BURN_END) / 0.13f
    if (since > 0f && since < 1f) {
        val inset = 1.5.dp.toPx()
        val x = tipAt(BURN_END) + emberWidth + stub
        val y = top + inset + since * since * 34.dp.toPx()
        val piece = Size(MaxAsh.toPx() - stub, thickness - 2 * inset)
        rotate(since * 35f, Offset(x + piece.width / 2f, y + piece.height / 2f)) {
            drawRoundRect(Ash.copy(alpha = 1f - since), Offset(x, y), piece, CornerRadius(3.dp.toPx()))
        }
    }

    // A few sparks as it's pressed down.
    val spark = (p - PRESSED + 0.015f) / 0.13f
    if (spark > 0f && spark < 1f) {
        for (i in 0 until SPARKS) {
            val angle = PI.toFloat() * (0.08f + 0.84f * i / (SPARKS - 1))
            val reach = (18 + i * 7 % 13).dp.toPx() * spark
            val center = Offset(end.x + cos(angle) * reach * 1.4f, end.y - sin(angle) * reach + 20.dp.toPx() * spark * spark)
            drawCircle(lerp(EmberHot, EmberCool, spark).copy(alpha = 1f - spark), 1.6.dp.toPx() * (1f - 0.5f * spark), center)
        }
    }
}

private fun DrawScope.softCircle(color: Color, alpha: Float, center: Offset, radius: Float) =
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius), radius, center)

// The cigarette itself, lying flat with the burning end on the right.
private fun DrawScope.drawBody(
    p: Float,
    left: Float,
    top: Float,
    thickness: Float,
    paperStart: Float,
    tip: Float,
    emberWidth: Float,
    stub: Float
) {
    // Filter, then the paper that's left.
    drawRoundRect(
        Brush.verticalGradient(listOf(Filter, FilterShade), top, top + thickness),
        Offset(left, top),
        Size(paperStart - left, thickness),
        CornerRadius(4.dp.toPx())
    )
    drawRect(Brush.verticalGradient(listOf(Paper, PaperShade), top, top + thickness), Offset(paperStart - 4.dp.toPx(), top), Size(tip - paperStart + 4.dp.toPx(), thickness))
    drawRect(FilterBand, Offset(paperStart - 4.dp.toPx(), top), Size(2.dp.toPx(), thickness))

    // Ash builds up as it burns, until it drops off.
    val ash = if (p >= BURN_END) stub else stub + burntFraction(p) * (MaxAsh.toPx() - stub)
    val inset = 1.5.dp.toPx()
    val ashBrush = Brush.verticalGradient(listOf(Ash, AshShade), top, top + thickness)
    drawRoundRect(ashBrush, Offset(tip + emberWidth - 1f, top + inset), Size(ash, thickness - 2 * inset), CornerRadius(3.dp.toPx()))

    // Creases where it's been crumpled.
    val crease = ease(p, PRESS_START, PRESSED)
    if (crease > 0f) {
        for (i in 0..1) {
            val x = paperStart + (tip - paperStart) * (0.35f + 0.4f * i)
            drawLine(
                Char.copy(alpha = 0.45f * crease),
                Offset(x, top + thickness * 0.1f),
                Offset(x + 2.dp.toPx() * (1 - 2 * i), top + thickness * 0.8f),
                1.dp.toPx()
            )
        }
    }

    // A thin edge, so the paper still shows on a light screen.
    drawRoundRect(
        Color.Black.copy(alpha = 0.28f),
        Offset(left, top),
        Size(tip - left, thickness),
        CornerRadius(4.dp.toPx()),
        style = Stroke(1.dp.toPx())
    )

    // The burning edge, with its light around it.
    val heat = glow(p)
    drawRect(lerp(Char, lerp(EmberCool, EmberHot, heat), (heat * 3f).coerceAtMost(1f)), Offset(tip, top), Size(emberWidth, thickness))
    drawRect(Char, Offset(tip - 1.5.dp.toPx(), top), Size(1.5.dp.toPx(), thickness))
    if (heat > 0f) {
        softCircle(EmberHot, 0.55f * heat, Offset(tip + emberWidth / 2f, top + thickness / 2f), (14.dp + 14.dp * heat).toPx())
    }
}
