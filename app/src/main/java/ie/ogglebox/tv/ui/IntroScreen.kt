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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.ui.Glasses.drawGlasses
import kotlinx.coroutines.delay

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun inOut(x: Float) = if (x < 0.5f) 4 * x * x * x else 1 - Math.pow((-2.0 * x + 2), 3.0).toFloat() / 2
private fun backOut(x: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1; val y = x - 1; return 1 + c3 * y * y * y + c1 * y * y }
private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun lerpO(a: Offset, b: Offset, t: Float) = Offset(lerpF(a.x, b.x, t), lerpF(a.y, b.y, t))

/** Keyframes: list of (time, value); eased between neighbours. */
private fun track(t: Float, vararg k: Pair<Float, Float>): Float {
    if (t <= k.first().first) return k.first().second
    for (i in 0 until k.size - 1) {
        val (t0, v0) = k[i]; val (t1, v1) = k[i + 1]
        if (t <= t1) return lerpF(v0, v1, inOut(seg(t, t0, t1)))
    }
    return k.last().second
}

/**
 * Start-up: big cartoon eyes behind red glasses, white brows. They blink, look round, give the side-eye,
 * then pop out to become the O's while the glasses swing round into the B of "OggleBox".
 */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    val p = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    val measurer = rememberTextMeasurer()
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        p.animateTo(1f, tween(5200, easing = LinearEasing))
        delay(700)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0C0919))
            .focusRequester(focus)
            .onKeyEvent { if (it.type == KeyEventType.KeyDown) { onDone(); true } else false }
            .focusable(),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = p.value
            val cx = size.width / 2; val cy = size.height / 2
            val F = size.height * 0.155f // word size

            // ---- final layout of "OggleBox"
            val ggle = measurer.measure("ggle", TextStyle(fontFamily = P.Logo, fontSize = (F / density / fontScale).sp, color = Color(0xFFFFF4E0), letterSpacing = (-0.03f * F / density / fontScale).sp))
            val xT = measurer.measure("x", TextStyle(fontFamily = P.Soft, fontSize = (F / density / fontScale).sp, color = P.Red))
            val r = F * 0.35f
            val hb = F * 0.8f; val wb = hb / 2
            val gap = F * 0.04f
            val total = 2 * r + gap + ggle.size.width + F * 0.1f + wb + F * 0.1f + 2 * r + gap + xT.size.width
            var x = cx - total / 2
            val eyeY = cy + F * 0.06f
            val e1End = Offset(x + r, eyeY); x += 2 * r + gap
            val ggleX = x; x += ggle.size.width + F * 0.1f
            val bEnd = Offset(x + wb / 2, cy + F * 0.04f); x += wb + F * 0.1f
            val e2End = Offset(x + r, eyeY); x += 2 * r + gap
            val xX = x

            // ---- opening pose
            val gW0 = size.width * 0.44f
            val g0 = Offset(cx, cy + F * 0.15f)
            val s0 = gW0 / Glasses.W
            val lens0 = Glasses.lensCentres.map { g0 + Offset((it.x - Glasses.W / 2) * s0, (it.y - Glasses.H / 2) * s0) }
            val r0 = Glasses.LENS_R * s0

            // ---- glasses: still until 0.58, then swing round into the B
            val gm = inOut(seg(t, 0.58f, 0.76f))
            val gAlpha = seg(t, 0f, 0.08f)
            val gC = lerpO(g0, bEnd, gm)
            val gW = lerpF(gW0, hb, gm)
            val deg = lerpF(0f, -90f, gm)
            val lensW = lerpF(7f, 20f, gm); val barW = lerpF(2f, 14f, gm)
            drawGlasses(gC, gW, deg, P.Red.copy(alpha = gAlpha), lens = lensW, barW = barW)

            // ---- eyes: pop out of the lenses into the O's
            val em = backOut(seg(t, 0.48f, 0.6f))
            val blink = if (t in 0.15f..0.18f) 1f - (1f - kotlin.math.abs((t - 0.165f) / 0.015f)).coerceIn(0f, 0.92f) else 1f
            val look = Offset(
                track(t, 0f to 0f, 0.22f to 0f, 0.28f to -0.75f, 0.34f to -0.75f, 0.40f to 0.75f, 0.48f to 0.75f, 0.62f to 0.45f),
                track(t, 0f to 0.15f, 0.40f to 0.1f, 0.48f to 0.1f, 0.62f to 0.45f),
            )
            val browCol = lerp(Color.White, P.Red, seg(t, 0.48f, 0.62f))
            val eAlpha = seg(t, 0f, 0.08f)
            listOf(Triple(lens0[0], e1End, 0), Triple(lens0[1], e2End, 1)).forEach { (from, to, i) ->
                val c = lerpO(from, to, em)
                val rr = lerpF(r0 * 0.98f, r, em)
                val liftK = if (i == 0) track(t, 0f to 0.95f, 0.2f to 0.95f, 0.25f to 1.2f, 0.36f to 1.2f, 0.41f to 0.85f, 0.48f to 0.85f, 0.62f to -0.12f)
                            else track(t, 0f to 0.95f, 0.2f to 0.95f, 0.25f to 1.2f, 0.36f to 1.2f, 0.41f to 1.5f, 0.48f to 1.5f, 0.62f to -0.12f)
                val tilt = if (i == 0) track(t, 0.36f to 0f, 0.41f to 8f, 0.48f to 8f, 0.62f to 4f) else track(t, 0.36f to 0f, 0.41f to -10f, 0.48f to -10f, 0.62f to -6f)
                if (eAlpha > 0.01f) drawEye(c, rr, look, browCol, browLift = liftK * rr, browTilt = tilt, blink = blink)
            }

            // ---- letters rise in
            val la = seg(t, 0.68f, 0.82f)
            val ly = (1f - inOut(la)) * F * 0.25f
            if (la > 0f) {
                drawText(ggle, topLeft = Offset(ggleX, cy - ggle.size.height * 0.5f + ly), alpha = la)
                drawText(xT, topLeft = Offset(xX, cy - xT.size.height * 0.5f + ly), alpha = seg(t, 0.72f, 0.86f))
            }
            val ta = seg(t, 0.86f, 1f)
            if (ta > 0f) {
                val tag = measurer.measure("Your telly, but better.", TextStyle(fontSize = (F * 0.18f / density / fontScale).sp, color = Color(0xFFC9C0E6)))
                drawText(tag, topLeft = Offset(cx - tag.size.width / 2, cy + F * 0.75f), alpha = ta)
            }
        }
    }
}
