package ie.ogglebox.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RectangleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Mood
import ie.ogglebox.tv.R
import ie.ogglebox.tv.Screen
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min

/** The pop-art palette. */
object P {
    val Bg = Color(0xFF151515)
    val Ink = Color(0xFF111111)
    val Paper = Color(0xFFF5F0E6)
    val Muted = Color(0xFFBDB6AA)
    val Dim = Color(0xFF7C766C)
    val Line = Color(0xFF3A3632)
    val Yellow = Color(0xFFFFE14D)
    val Pink = Color(0xFFFF3EA5)
    val Teal = Color(0xFF00B8C8)
    val Orange = Color(0xFFFF6A13)
    val Mint = Color(0xFF7CF0C8)
    val Red = Color(0xFFFF4B3E)
    val EyeWhite = Color(0xFFFFFDF6)
    val EyeShade = Color(0xFFE4DCCB)

    val Display = FontFamily(Font(R.font.archivo_black))
    val Logo = FontFamily(Font(R.font.bricolage_extrabold, FontWeight.ExtraBold))
    val Soft = FontFamily(Font(R.font.outfit_medium, FontWeight.Medium))

    /** Two-ink screen-print pairs: (shadows, highlights). */
    val Prints = listOf(
        Color(0xFFB0125E) to Color(0xFFFFE14D),
        Color(0xFF005F6B) to Color(0xFFFF9A3C),
        Color(0xFF1B2FB8) to Color(0xFFFFE14D),
        Color(0xFFB8380A) to Color(0xFF86F2CF),
        Color(0xFF0A6B43) to Color(0xFFFF9BD0),
    )
    fun print(seed: String) = Prints[(seed.hashCode() and 0x7fffffff) % Prints.size]
}

/** Turns any artwork into a two-colour screen print. */
fun duotone(dark: Color, light: Color): ColorFilter {
    fun row(d: Float, l: Float) = floatArrayOf(0.299f * (l - d), 0.587f * (l - d), 0.114f * (l - d), 0f, d * 255f)
    return ColorFilter.colorMatrix(ColorMatrix(row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** Artwork printed in two inks. With no picture, a flat field of the dark ink with the title. */
@Composable
fun PrintedArt(url: String?, seed: String, modifier: Modifier = Modifier) {
    val (d, l) = P.print(seed)
    Box(modifier.background(d).clipToBounds()) {
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop,
                colorFilter = duotone(d, l), modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * A focusable surface. When the remote lands on it, it gets a yellow ring, a little lift,
 * and tells the mascot where to look.
 */
@Composable
fun Tile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AppViewModel? = null,
    shape: Shape = RectangleShape,
    focusRequester: FocusRequester? = null,
    scaleBy: Float = 1.05f,
    ring: Color = P.Yellow,
    onFocused: () -> Unit = {},
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) scaleBy else 1f, label = "tile")
    var centre by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(focused) { if (focused) { onFocused(); vm?.lookAt = centre } }
    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onGloballyPositioned { centre = it.boundsInRoot().center }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(if (focused) 4.dp else 0.dp, if (focused) ring else Color.Transparent, shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) { content(focused) }
}

/** Chunky print-style button. */
@Composable
fun PopButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AppViewModel? = null,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    Tile(onClick, modifier, vm, focusRequester = focusRequester, scaleBy = 1.06f, ring = P.Pink) { focused ->
        Box(
            Modifier
                .background(if (primary || focused) P.Yellow else Color.Transparent)
                .border(2.dp, if (primary || focused) P.Ink else P.Paper)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Text(label.uppercase(), color = if (primary || focused) P.Ink else P.Paper, fontFamily = P.Display, fontSize = 13.sp)
        }
    }
}

@Composable
fun Clock(modifier: Modifier = Modifier, size: Int = 20, color: Color = P.Paper) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(10_000) } }
    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), modifier, color = color, fontFamily = P.Display, fontSize = size.sp)
}

fun hhmm(epochSec: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSec * 1000))
fun mins(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60} hr ${m % 60}" else "$m min"
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = P.Yellow, track: Color = Color.Black.copy(alpha = 0.45f)) {
    Box(modifier.background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(color))
    }
}

// ---------------------------------------------------------------- Glasses & eyes

private val parser = PathParser()
private fun path(d: String): Path = PathParser().parsePathString(d).toPath()
object Glasses {
    val lensL by lazy { path("M14 24 H100 Q105 24 104 30 L97 88 Q95 102 80 102 H36 Q21 102 19 88 L12 30 Q11 24 14 24 Z") }
    val lensR by lazy { path("M206 24 H120 Q115 24 116 30 L123 88 Q125 102 140 102 H184 Q199 102 201 88 L208 30 Q209 24 206 24 Z") }
    val bar by lazy { path("M4 20 Q110 8 216 20 L214 32 Q110 24 6 32 Z") }
    const val W = 220f
    const val H = 110f
    val lensCentres = listOf(Offset(58f, 64f), Offset(162f, 64f))
    const val LENS_R = 36f

    /** Draws the glasses centred at [c], [width] wide, rotated [deg], frames [lens]/[bar] thick in glasses units. */
    fun DrawScope.drawGlasses(c: Offset, width: Float, deg: Float, color: Color, lens: Float = 20f, barW: Float = 14f) {
        val s = width / W
        translate(c.x, c.y) {
            rotate(deg, pivot = Offset.Zero) {
                scale(s, s, pivot = Offset.Zero) {
                    translate(-W / 2, -H / 2) {
                        drawPath(lensL, color, style = Stroke(lens, join = StrokeJoin.Round))
                        drawPath(lensR, color, style = Stroke(lens, join = StrokeJoin.Round))
                        drawPath(bar, color, style = Fill)
                        drawPath(bar, color, style = Stroke(barW, join = StrokeJoin.Round))
                    }
                }
            }
        }
    }
}

/** One cartoon eye: white, ink ring, shaded bottom, shiny pupil, and an expressive brow. */
fun DrawScope.drawEye(
    c: Offset, r: Float, look: Offset, browColor: Color, browLift: Float = 0f, browTilt: Float = 0f,
    blink: Float = 1f, lid: Float = 0f, showBrow: Boolean = true,
) {
    drawCircle(P.EyeWhite, r, c)
    drawCircle(P.EyeShade, r * 0.98f, c + Offset(0f, r * 0.18f), alpha = 0.6f)
    drawCircle(P.EyeWhite, r * 0.9f, c - Offset(0f, r * 0.08f))
    drawCircle(P.Ink, r, c, style = Stroke(r * 0.1f))
    val pr = r * 0.46f
    val pc = c + Offset(look.x * r * 0.4f, look.y * r * 0.4f)
    scale(1f, blink, pivot = c) {
        drawCircle(P.Ink, pr, pc)
        drawCircle(P.EyeWhite, pr * 0.28f, pc + Offset(pr * 0.35f, -pr * 0.4f))
        drawCircle(P.EyeWhite, pr * 0.12f, pc + Offset(-pr * 0.05f, pr * 0.05f))
    }
    if (blink < 0.99f || lid > 0f) {
        // Eyelid: closes from the top for blinks and dozes.
        val cover = maxOf(1f - blink, lid)
        drawArc(P.Bg, 180f, 180f, true, topLeft = c - Offset(r, r), size = Size(2 * r, 2 * r * cover * 2f).let { Size(it.width, it.height.coerceAtMost(2 * r)) })
        drawCircle(P.Ink, r, c, style = Stroke(r * 0.1f))
    }
    if (showBrow) {
        rotate(browTilt, pivot = c) {
            val y = c.y - r * 1.05f - browLift
            val p = Path().apply {
                moveTo(c.x - r * 0.9f, y + r * 0.12f)
                quadraticBezierTo(c.x - r * 0.1f, y - r * 0.32f, c.x + r * 0.95f, y + r * 0.2f)
            }
            drawPath(p, browColor, style = Stroke(r * 0.24f, cap = StrokeCap.Round))
        }
    }
}

/**
 * The OggleBox logo: two eyes (the mascot), "ggle", the glasses-B and an "x".
 * The eyes follow whatever the remote has landed on.
 */
@Composable
fun Logo(vm: AppViewModel?, height: Dp = 26.dp, text: Color = P.Paper) {
    val eye = height * 0.82f
    var eyeCentre by remember { mutableStateOf(Offset.Zero) }
    val target = vm?.lookAt
    val look by animateOffsetAsState(
        when {
            vm?.mood == Mood.SideEye -> Offset(0.95f, 0.1f)
            vm?.mood == Mood.Sleepy -> Offset(0f, 0.6f)
            target == null || eyeCentre == Offset.Zero -> Offset(0.35f, 0.35f)
            else -> {
                val d = target - eyeCentre
                val len = hypot(d.x, d.y).coerceAtLeast(1f)
                Offset(d.x / len, d.y / len) * min(1f, len / 300f)
            }
        },
        tween(350), label = "look",
    )
    val lid by animateFloatAsState(if (vm?.mood == Mood.Sleepy) 0.55f else 0f, tween(600), label = "lid")
    val lift by animateFloatAsState(if (vm?.mood == Mood.SideEye) 6f else 0f, label = "brow")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.onGloballyPositioned { eyeCentre = it.boundsInRoot().center }) {
        Canvas(Modifier.size(eye).offset(y = height * 0.1f)) {
            drawEye(center, size.minDimension / 2.1f, look, P.Red, browLift = lift, browTilt = if (vm?.mood == Mood.SideEye) 8f else 0f, lid = lid)
        }
        Text("ggle", color = text, fontFamily = P.Logo, fontSize = (height.value * 1.15f).sp, letterSpacing = (-0.5).sp, modifier = Modifier.padding(start = 1.dp))
        Canvas(Modifier.width(height * 0.5f).height(height).offset(y = height * 0.08f)) {
            with(Glasses) { drawGlasses(center, size.height, -90f, P.Red, lens = 22f, barW = 16f) }
        }
        Spacer(Modifier.width(height * 0.12f))
        Canvas(Modifier.size(eye).offset(y = height * 0.1f)) {
            drawEye(center, size.minDimension / 2.1f, look, P.Red, browLift = lift * 1.6f, browTilt = if (vm?.mood == Mood.SideEye) -10f else 0f, lid = lid)
        }
        Text("x", color = P.Red, fontFamily = P.Soft, fontSize = (height.value * 1.15f).sp, modifier = Modifier.padding(start = 1.dp))
    }
}

/** Top bar: logo, sections, clock. */
@Composable
fun Header(vm: AppViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 44.dp, end = 44.dp, top = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Logo(vm)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                NavItem(vm, "Home", vm.screen == Screen.Home) { vm.go(Screen.Home) }
                NavItem(vm, "Live", vm.screen == Screen.Live) { vm.go(Screen.Live) }
                NavItem(vm, "Series", vm.screen == Screen.Series || vm.screen == Screen.SeriesDetail) { vm.openSeriesList() }
                NavItem(vm, "Films", vm.screen == Screen.Films) { vm.openFilms() }
                NavItem(vm, "Recordings", vm.screen == Screen.Recordings) { vm.refreshRecordings(); vm.go(Screen.Recordings) }
                NavItem(vm, "Multiview", vm.screen == Screen.Multiview) { vm.openMultiview() }
                NavItem(vm, "Tidy", vm.screen == Screen.Settings) { vm.go(Screen.Settings) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (vm.loading) Text("Updating…", color = P.Dim, fontSize = 12.sp)
            Clock()
        }
    }
}

@Composable
private fun NavItem(vm: AppViewModel, label: String, selected: Boolean, onClick: () -> Unit) {
    Tile(onClick, vm = vm, scaleBy = 1.04f, ring = P.Pink) { focused ->
        Text(
            label.uppercase(),
            color = if (selected || focused) P.Ink else P.Muted,
            fontFamily = P.Display, fontSize = 12.sp,
            modifier = Modifier.background(if (focused) P.Yellow else if (selected) P.Yellow.copy(alpha = 0.85f) else Color.Transparent)
                .padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

/** A printed card for rows: art, tag, title, progress. */
@Composable
fun PrintCard(
    vm: AppViewModel,
    title: String,
    tag: String?,
    meta: String?,
    image: String?,
    seed: String,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 150.dp,
    height: Dp = 84.dp,
    onFocused: () -> Unit = {},
    focusRequester: FocusRequester? = null,
) {
    val light = P.print(seed).second
    androidx.compose.foundation.layout.Column(modifier.width(width)) {
        Tile(onClick, Modifier.width(width).height(height), vm, focusRequester = focusRequester, onFocused = onFocused) {
            Box(Modifier.fillMaxSize().border(2.dp, P.Ink)) {
                PrintedArt(image, seed, Modifier.fillMaxSize())
                if (tag != null) Text(
                    tag.uppercase(), color = light, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(7.dp).background(P.Ink).padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Text(
                    title.uppercase(), color = light, fontFamily = P.Display, fontSize = 13.sp, lineHeight = 13.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 7.dp, end = 7.dp, bottom = 9.dp),
                    style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(P.Ink, Offset(2f, 2f), 0f)),
                )
                if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp), color = light)
            }
        }
        if (meta != null) Text(meta, color = P.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = P.Paper, fontFamily = P.Display, fontSize = 14.sp, modifier = modifier)
}
