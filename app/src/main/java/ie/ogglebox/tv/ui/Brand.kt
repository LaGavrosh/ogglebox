package ie.ogglebox.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

/**
 * OTB brand: "OT" stands outside the box, the B sits inside the telly.
 * The telly and its B are drawn in a 512 x 512 square (the app icon); the wordmark in its own units
 * (font size 200, baseline at y = 0), lettered in Fredoka Bold.
 */
object Brand {
    val Tango = Color(0xFFFF5A1F)
    val Cream = Color(0xFFFFF6E8)

    private const val B_D = "M209.7 342Q198.6 342 194 338.7Q189.3 335.4 188.3 330.1Q187.3 324.8 187.3 319.1V192.4Q187.3 187 188.3 181.8Q189.3 176.6 194 173.3Q198.6 170 209.9 170H267.4Q282.4 170 294.2 177.2Q306 184.5 312.9 196.5Q319.8 208.6 319.8 222.6Q319.8 227.3 318.9 232Q318 236.8 316.2 241.4Q314.4 245.9 311.7 250.1Q315.8 255.3 318.8 261.3Q321.7 267.3 323.2 273.6Q324.7 279.8 324.7 286.2Q324.4 298 320.1 308.2Q315.8 318.4 308.2 325.9Q300.6 333.4 290.8 337.7Q280.9 342 269.9 342ZM232.3 297H267.4Q269.1 297 272.1 296.4Q275 295.8 277.4 293Q279.7 290.2 279.7 283.5Q279.7 280.1 279.1 277.7Q278.5 275.4 277.3 274.1Q276 272.7 274.4 272.1Q272.8 271.5 270.7 271.2Q268.7 271 266.2 271H263Q253.2 271 249 266.8Q244.8 262.6 244.8 252.1Q244.8 242 249.4 237.9Q253.9 233.9 264.2 233.9H267.2Q269.1 233.9 270.6 233.6Q272.1 233.4 273 232.4Q273.8 231.4 274.3 229.6Q274.8 227.7 274.8 224.5Q274.8 218.9 272.2 216.9Q269.6 215 262 215H232.3Z"
    private const val O_D = "M73 4Q58.4 4 45.7 -1.5Q33 -7 23.4 -16.8Q13.8 -26.6 8.3 -39.5Q2.8 -52.4 2.8 -67Q2.8 -82.2 8.1 -95.4Q13.4 -108.6 22.8 -118.6Q32.2 -128.6 44.7 -134.2Q57.2 -139.8 71.4 -139.8Q86 -139.8 98.7 -134.3Q111.4 -128.8 121 -119Q130.6 -109.2 136 -96.1Q141.4 -83 141.4 -67.8Q141.4 -53 136.1 -40Q130.8 -27 121.3 -17.1Q111.8 -7.2 99.5 -1.6Q87.2 4 73 4ZM72 -32.6Q78.8 -32.6 84.8 -35.3Q90.8 -38 95.3 -42.7Q99.8 -47.4 102.3 -53.9Q104.8 -60.4 104.8 -67.8Q104.8 -75.2 102.2 -81.6Q99.6 -88 95.1 -92.9Q90.6 -97.8 84.7 -100.5Q78.8 -103.2 72.2 -103.2Q65.4 -103.2 59.5 -100.5Q53.6 -97.8 49.1 -92.9Q44.6 -88 42 -81.6Q39.4 -75.2 39.4 -67.8Q39.4 -60.6 42 -54.2Q44.6 -47.8 49.1 -42.9Q53.6 -38 59.5 -35.3Q65.4 -32.6 72 -32.6Z"
    private const val T_D = "M254 -138.4Q257.8 -138.4 261.2 -137.8Q264.6 -137.2 266.9 -134Q269.2 -130.8 269.2 -123Q269.2 -115.4 266.9 -112.1Q264.6 -108.8 261.1 -108.2Q257.6 -107.6 253.8 -107.6H226.2V-16Q226.2 -11.6 225.4 -7.5Q224.6 -3.4 220.9 -0.8Q217.2 1.8 208 1.8Q199.2 1.8 195.4 -0.9Q191.6 -3.6 190.9 -7.7Q190.2 -11.8 190.2 -16.2V-107.6H162.4Q158.8 -107.6 155.3 -108.3Q151.8 -109 149.5 -112.2Q147.2 -115.4 147.2 -123.2Q147.2 -130.8 149.5 -134Q151.8 -137.2 155.4 -137.8Q159 -138.4 162.6 -138.4Z"
    val B: Path by lazy { PathParser().parsePathString(B_D).toPath() }
    val O: Path by lazy { PathParser().parsePathString(O_D).toPath() }
    val T: Path by lazy { PathParser().parsePathString(T_D).toPath() }

    /** Where the telly sits in the wordmark, and the wordmark's bounds. */
    const val K = 0.505f
    const val TX = 244.769f
    const val TY = -198.114f
    const val LEFT = 2.800f
    const val RIGHT = 463.098f
    const val TOP = -181.942f
    const val WIDTH = RIGHT - LEFT
    const val HEIGHT = -TOP
}

/**
 * Draws the telly in 512-space (the caller scales). [antenna] wiggles the antennae (degrees);
 * [on] runs the "switching on" effect: 0 = screen off, a line of light opens up, then the B appears (1).
 */
fun DrawScope.drawTelly(color: Color, antenna: Float = 0f, on: Float = 1f, bColor: Color = color, alpha: Float = 1f) {
    val c = color.copy(alpha = color.alpha * alpha)
    rotate(antenna, Offset(226f, 134f)) {
        drawLine(c, Offset(226f, 134f), Offset(178f, 66f), 16f, StrokeCap.Round)
        drawCircle(c, 20f, Offset(174f, 60f))
    }
    rotate(-antenna * 0.8f, Offset(286f, 134f)) {
        drawLine(c, Offset(286f, 134f), Offset(338f, 62f), 16f, StrokeCap.Round)
        drawCircle(c, 20f, Offset(342f, 56f))
    }
    drawRoundRect(c, Offset(96f, 136f), Size(320f, 240f), CornerRadius(78f), style = Stroke(32f))
    if (on < 1f && on > 0f) {
        val grow = (on / 0.35f).coerceIn(0f, 1f)
        val open = ((on - 0.3f) / 0.3f).coerceIn(0f, 1f)
        val fade = 1f - ((on - 0.55f) / 0.35f).coerceIn(0f, 1f)
        val w = 280f * grow; val h = 8f + 196f * open
        drawRoundRect(c.copy(alpha = c.alpha * fade * 0.9f), Offset(256f - w / 2, 256f - h / 2), Size(w, h), CornerRadius(minOf(h, 60f) / 2))
    }
    val bAlpha = ((on - 0.5f) / 0.3f).coerceIn(0f, 1f)
    if (bAlpha > 0f) drawPath(Brand.B, bColor.copy(alpha = bColor.alpha * alpha * bAlpha))
}

/** The full OTB wordmark in wordmark units (the caller scales). */
fun DrawScope.drawWordmark(letters: Color, telly: Color) {
    drawPath(Brand.O, letters)
    drawPath(Brand.T, letters)
    translate(Brand.TX, Brand.TY) { scale(Brand.K, Offset.Zero) { drawTelly(telly) } }
}

/** The OTB wordmark, [height] tall: white OT, orange telly. */
@Composable
fun Wordmark(height: Dp, letters: Color = P.Text, telly: Color = Brand.Tango) {
    Canvas(Modifier.size(height * (Brand.WIDTH / Brand.HEIGHT), height)) {
        val s = size.height / Brand.HEIGHT
        translate(-Brand.LEFT * s, -Brand.TOP * s) { scale(s, Offset.Zero) { drawWordmark(letters, telly) } }
    }
}
