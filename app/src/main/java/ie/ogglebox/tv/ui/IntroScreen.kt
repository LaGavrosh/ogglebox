package ie.ogglebox.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun inOut(x: Float) = if (x < 0.5f) 4 * x * x * x else 1 - Math.pow((-2.0 * x + 2), 3.0).toFloat() / 2
private fun backOut(x: Float): Float { val c1 = 1.9f; val c3 = c1 + 1; val y = x - 1; return 1 + c3 * y * y * y + c1 * y * y }
private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Start-up: the orange telly pops up in the middle of the screen, its antennae wobble, the screen switches
 * on and the B appears. Then the telly slides into place and O and T bounce in beside it: OTB.
 */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val p = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        p.animateTo(1f, tween(3600, easing = LinearEasing))
        delay(600)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(P.Bg)
            .focusRequester(focus)
            .onKeyEvent { if (it.type == KeyEventType.KeyDown) { onDone(); true } else false }
            .focusable(),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = p.value
            val cx = size.width / 2; val cy = size.height / 2

            // Final wordmark: 42% of the screen wide, centred.
            val s = size.width * 0.42f / Brand.WIDTH
            val ox = cx - (Brand.LEFT + Brand.RIGHT) / 2f * s
            val oy = cy - Brand.TOP * s / 2f

            // Telly: big in the middle first, then into its place in the word.
            val startScale = size.height * 0.62f / 512f
            val endScale = Brand.K * s
            val move = inOut(seg(t, 0.46f, 0.70f))
            val pop = when {
                t < 0.10f -> backOut(seg(t, 0f, 0.10f)) * 1.0f
                else -> 1f
            }.let { if (t < 0.01f) 0f else it }
            val tellyScale = lerpF(startScale, endScale, move) * pop
            val centreX = lerpF(cx, ox + (Brand.TX + 256f * Brand.K) * s, move)
            val centreY = lerpF(cy, oy + (Brand.TY + 256f * Brand.K) * s, move)

            // Antennae: a wobble as it lands, another as it settles into the word.
            val w1 = seg(t, 0.08f, 0.36f); val w2 = seg(t, 0.68f, 0.86f)
            val antenna = 16f * sin(w1 * PI.toFloat() * 5f) * (1f - w1) + 10f * sin(w2 * PI.toFloat() * 4f) * (1f - w2)
            val on = seg(t, 0.16f, 0.42f)

            // O and T bounce down into place, one after the other.
            fun letter(start: Float): Pair<Float, Float> {
                val x = seg(t, start, start + 0.14f)
                return (1f - backOut(x)) * -110f to x.coerceAtMost(1f)
            }
            val (oDrop, oA) = letter(0.64f)
            val (tDrop, tA) = letter(0.71f)
            translate(ox, oy) {
                scale(s, Offset.Zero) {
                    if (oA > 0f) translate(0f, oDrop) { drawPath(Brand.O, P.Text.copy(alpha = oA)) }
                    if (tA > 0f) translate(0f, tDrop) { drawPath(Brand.T, P.Text.copy(alpha = tA)) }
                }
            }
            if (tellyScale > 0f) {
                translate(centreX - 256f * tellyScale, centreY - 256f * tellyScale) {
                    scale(tellyScale, Offset.Zero) { drawTelly(Brand.Tango, antenna = antenna, on = on) }
                }
            }
        }
    }
}
