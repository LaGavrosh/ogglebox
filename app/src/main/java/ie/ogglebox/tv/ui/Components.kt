package ie.ogglebox.tv.ui

import android.view.KeyEvent as AKey
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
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
import ie.ogglebox.tv.data.Profile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min

/** OggleBox design tokens. Sizes are tuned for a 1080p TV seen from the sofa. */
object P {
    val Bg = Color(0xFF0A0A0D)
    val Card = Color(0xFF16161C)
    val CardHi = Color(0xFF1E1E26)
    val Text = Color(0xFFF5F5F7)
    val Sub = Color(0xB8FFFFFF)
    val Faint = Color(0x8CFFFFFF)
    val Glass = Color(0x14FFFFFF)
    val GlassHi = Color(0x2EFFFFFF)
    val Edge = Color(0x12FFFFFF)
    val EdgeHi = Color(0x80FFFFFF)
    val Red = Color(0xFFFF4B3E)
    val Ink = Color(0xFF0A0A0D)
    val EyeWhite = Color(0xFFFFFDF6)
    val EyeShade = Color(0xFFE4DCCB)

    val Sans = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
        Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    )
    val Logo = FontFamily(Font(R.font.bricolage_extrabold, FontWeight.ExtraBold))
    val Soft = FontFamily(Font(R.font.outfit_medium, FontWeight.Medium))

    val Avatars = listOf(Color(0xFFFF4B3E), Color(0xFF3D7BFF), Color(0xFF1FBF8F), Color(0xFFFFB020), Color(0xFFB45CFF), Color(0xFFFF5FA8))
    private val tones = listOf(Color(0xFF23252E), Color(0xFF26222E), Color(0xFF1F2A2E), Color(0xFF2E2424), Color(0xFF242B22))
    fun tone(seed: String) = tones[(seed.hashCode() and 0x7fffffff) % tones.size]
}

/** One type scale, used everywhere. */
object T {
    val Display = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 33.sp, letterSpacing = (-0.8).sp, color = P.Text)
    val Title = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.5).sp, color = P.Text)
    val Row = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = P.Text.copy(alpha = 0.92f))
    val Item = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = P.Text)
    val Meta = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = P.Sub)
    val Body = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 17.sp, color = P.Sub)
    val Small = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.Normal, fontSize = 10.sp, color = P.Faint)
    val Caption = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, letterSpacing = 0.6.sp, color = P.Faint)
}

const val H_PAD = 48

fun Modifier.glass(focused: Boolean = false, shape: Shape = RoundedCornerShape(12.dp)): Modifier =
    this.clip(shape).background(if (focused) P.GlassHi else P.Glass, shape).border(1.dp, if (focused) P.EdgeHi else P.Edge, shape)

/**
 * Everything you can land on with the remote: lifts a little and gets a crisp white edge (no glow).
 * The mascot eyes look at it. Hold OK (about half a second) for [onLongClick].
 */
@Composable
fun Tile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AppViewModel? = null,
    shape: Shape = RoundedCornerShape(8.dp),
    focusRequester: FocusRequester? = null,
    scaleBy: Float = 1.08f,
    ring: Boolean = true,
    onFocused: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) scaleBy else 1f, tween(140), label = "tile")
    var centre by remember { mutableStateOf(Offset.Zero) }
    var down by remember { mutableStateOf(false) }
    var longFired by remember { mutableStateOf(false) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(focused) { if (focused) { onFocused(); vm?.lookAt = centre } else { holdJob?.cancel(); down = false } }
    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onGloballyPositioned { centre = it.boundsInRoot().center }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focused && ring) Modifier.shadow(10.dp, shape, ambientColor = Color.Black, spotColor = Color.Black) else Modifier)
            .clip(shape)
            .then(
                if (onLongClick == null) Modifier else Modifier.onPreviewKeyEvent { e ->
                    val k = e.key.nativeKeyCode
                    // The remote's menu button opens the options straight away: no timing needed.
                    if (k == AKey.KEYCODE_MENU || k == AKey.KEYCODE_INFO) {
                        if (e.type == KeyEventType.KeyUp) onLongClick()
                        return@onPreviewKeyEvent true
                    }
                    if (k != AKey.KEYCODE_DPAD_CENTER && k != AKey.KEYCODE_ENTER && k != AKey.KEYCODE_NUMPAD_ENTER && k != AKey.KEYCODE_BUTTON_A) return@onPreviewKeyEvent false
                    when (e.type) {
                        KeyEventType.KeyDown -> {
                            // Our own stopwatch: the Shield remote doesn't send "still held" repeats for OK.
                            if (!down) {
                                down = true; longFired = false
                                holdJob?.cancel()
                                holdJob = scope.launch { delay(550); if (down && !longFired) { longFired = true; down = false; ie.ogglebox.tv.OkGuard.swallowRelease = true; onLongClick() } }
                            }
                            true
                        }
                        KeyEventType.KeyUp -> {
                            holdJob?.cancel()
                            if (down && !longFired) onClick()
                            down = false; longFired = false
                            true
                        }
                        else -> true
                    }
                },
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        content(focused)
        if (focused && ring) Box(Modifier.matchParentSize().border(2.dp, Color.White, shape))
    }
}

/** Rounded pill button: soft glass at rest, solid white when the remote is on it. */
@Composable
fun Pill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AppViewModel? = null,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
    selected: Boolean = false,
    small: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Tile(onClick, modifier, vm, CircleShape, focusRequester, scaleBy = 1.04f, ring = false, onLongClick = onLongClick) { focused ->
        Box(
            Modifier
                .background(
                    when { focused -> Color.White; primary -> Color.White.copy(alpha = 0.88f); selected -> P.GlassHi; else -> P.Glass },
                    CircleShape,
                )
                .padding(horizontal = if (small) 11.dp else 16.dp, vertical = if (small) 5.dp else 8.dp),
        ) {
            Text(label, style = T.Item.copy(fontSize = if (small) 11.sp else 12.sp, color = if (focused || primary) P.Ink else P.Text))
        }
    }
}

@Composable
fun PopButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, vm: AppViewModel? = null, primary: Boolean = false, focusRequester: FocusRequester? = null) =
    Pill(label, onClick, modifier, vm, primary, focusRequester)

/** Original artwork; a calm tone with the title if there's none. */
@Composable
fun Art(url: String?, title: String, modifier: Modifier = Modifier, fit: ContentScale = ContentScale.Crop, align: Alignment = Alignment.Center) {
    Box(modifier.background(P.tone(title))) {
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = fit, alignment = align, modifier = Modifier.fillMaxSize())
        else Text(title, style = T.Item.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(9.dp))
    }
}

/** Big artwork behind the top of a page, faded into the background on the left and bottom. */
@Composable
fun HeroArt(url: String?, wide: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) {
        if (url != null) AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            alignment = if (wide) Alignment.Center else Alignment.TopCenter,
            modifier = Modifier.align(Alignment.TopEnd).width(620.dp).fillMaxHeight(),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to P.Bg, 0.34f to P.Bg, 0.52f to P.Bg.copy(alpha = 0.75f), 0.75f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to P.Bg.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.6f to Color.Transparent, 1f to P.Bg)))
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = P.Red, track: Color = Color.White.copy(alpha = 0.22f)) {
    Box(modifier.clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

/** A landscape or poster card. No text on top unless there's no artwork; the hero shows the details. */
@Composable
fun ArtCard(
    vm: AppViewModel,
    title: String,
    label: String?,
    image: String?,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 150.dp,
    height: Dp = 84.dp,
    badge: String? = null,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    Column(modifier.width(width)) {
        Tile(onClick, Modifier.width(width).height(height), vm, focusRequester = focusRequester, onFocused = onFocused, onLongClick = onLongClick) {
            Art(image, title, Modifier.fillMaxSize(), align = if (height > width) Alignment.Center else Alignment.TopCenter)
            if (badge != null) Text(badge, style = T.Caption.copy(color = Color.White, fontSize = 9.sp),
                modifier = Modifier.padding(6.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp), track = Color.White.copy(alpha = 0.25f))
        }
        if (label != null) Text(label, style = T.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A live channel: the logo sits small and centred on a dark card, now-showing underneath. */
@Composable
fun ChannelCard(
    vm: AppViewModel, name: String, logo: String?, now: String?, progress: Float?, onClick: () -> Unit,
    modifier: Modifier = Modifier, width: Dp = 132.dp, focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {}, onLongClick: (() -> Unit)? = null, quality: String? = null,
) {
    Column(modifier.width(width)) {
        Tile(onClick, Modifier.width(width).height(width * 0.56f), vm, focusRequester = focusRequester, onFocused = onFocused, onLongClick = onLongClick) {
            Box(Modifier.fillMaxSize().background(P.Card).border(1.dp, P.Edge, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                if (logo != null) AsyncImage(model = logo, contentDescription = name, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(0.62f).fillMaxHeight(0.46f))
                else Text(name, style = T.Item.copy(fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
                if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp), track = Color.White.copy(alpha = 0.1f))
                if (quality != null) Text(quality, style = T.Caption.copy(fontSize = 8.sp, letterSpacing = 0.3.sp, color = if (quality == "4K" || quality == "FHD") P.Text else P.Faint),
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(3.dp)).padding(horizontal = 3.dp, vertical = 1.dp))
            }
        }
        Text(now ?: name, style = T.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) { Text(text, style = T.Row, modifier = modifier) }

@Composable
fun Clock(modifier: Modifier = Modifier, size: Int = 12, color: Color = P.Text.copy(alpha = 0.8f)) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(10_000) } }
    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), modifier, style = T.Item.copy(fontSize = size.sp, color = color))
}

fun hhmm(epochSec: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSec * 1000))
fun mins(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m >= 60) "${m / 60} hr ${m % 60} min" else "$m min"
}

// ---------------------------------------------------------------- Glasses & eyes

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()
object Glasses {
    val lensL by lazy { path("M14 24 H100 Q105 24 104 30 L97 88 Q95 102 80 102 H36 Q21 102 19 88 L12 30 Q11 24 14 24 Z") }
    val lensR by lazy { path("M206 24 H120 Q115 24 116 30 L123 88 Q125 102 140 102 H184 Q199 102 201 88 L208 30 Q209 24 206 24 Z") }
    val bar by lazy { path("M4 20 Q110 8 216 20 L214 32 Q110 24 6 32 Z") }
    const val W = 220f
    const val H = 110f
    val lensCentres = listOf(Offset(58f, 64f), Offset(162f, 64f))
    const val LENS_R = 36f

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

fun DrawScope.drawEye(
    c: Offset, r: Float, look: Offset, browColor: Color, browLift: Float = 0f, browTilt: Float = 0f,
    blink: Float = 1f, lid: Float = 0f, showBrow: Boolean = true,
) {
    drawCircle(P.EyeWhite, r, c)
    drawCircle(P.EyeShade, r * 0.98f, c + Offset(0f, r * 0.18f), alpha = 0.6f)
    drawCircle(P.EyeWhite, r * 0.9f, c - Offset(0f, r * 0.08f))
    drawCircle(Color(0xFF111111), r, c, style = Stroke(r * 0.1f))
    val pr = r * 0.46f
    val pc = c + Offset(look.x * r * 0.4f, look.y * r * 0.4f)
    scale(1f, blink, pivot = c) {
        drawCircle(Color(0xFF111111), pr, pc)
        drawCircle(P.EyeWhite, pr * 0.28f, pc + Offset(pr * 0.35f, -pr * 0.4f))
        drawCircle(P.EyeWhite, pr * 0.12f, pc + Offset(-pr * 0.05f, pr * 0.05f))
    }
    if (blink < 0.99f || lid > 0f) {
        val cover = maxOf(1f - blink, lid)
        drawArc(P.Bg, 180f, 180f, true, topLeft = c - Offset(r, r), size = Size(2 * r, (4 * r * cover).coerceAtMost(2 * r)))
        drawCircle(Color(0xFF111111), r, c, style = Stroke(r * 0.1f))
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

/** The OggleBox eyes behind red glasses. They follow the remote, doze and side-eye. */
@Composable
fun EyesMark(vm: AppViewModel?, size: Dp = 32.dp, brows: Boolean = false) {
    var centre by remember { mutableStateOf(Offset.Zero) }
    val target = vm?.lookAt
    val look by animateOffsetAsState(
        when {
            vm?.mood == Mood.SideEye -> Offset(0.95f, 0.1f)
            vm?.mood == Mood.Sleepy -> Offset(0f, 0.6f)
            target == null || centre == Offset.Zero -> Offset(0.3f, 0.3f)
            else -> {
                val d = target - centre
                val len = hypot(d.x, d.y).coerceAtLeast(1f)
                Offset(d.x / len, d.y / len) * min(1f, len / 300f)
            }
        },
        tween(350), label = "look",
    )
    val lid by animateFloatAsState(if (vm?.mood == Mood.Sleepy) 0.55f else 0f, tween(600), label = "lid")
    Canvas(Modifier.width(size).height(size * 0.56f).onGloballyPositioned { centre = it.boundsInRoot().center }) {
        val gw = this.size.width
        val s = gw / Glasses.W
        val gc = Offset(gw / 2, this.size.height * 0.52f)
        Glasses.lensCentres.forEachIndexed { i, lc ->
            val c = gc + Offset((lc.x - Glasses.W / 2) * s, (lc.y - Glasses.H / 2) * s)
            drawEye(c, Glasses.LENS_R * s * 0.95f, look, Color.White, browLift = Glasses.LENS_R * s * 0.55f,
                browTilt = if (vm?.mood == Mood.SideEye) (if (i == 0) 8f else -12f) else 0f, lid = lid, showBrow = brows)
        }
        with(Glasses) { drawGlasses(gc, gw, 0f, P.Red, lens = 12f, barW = 8f) }
    }
}

@Composable
fun Logo(vm: AppViewModel?, height: Dp = 15.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        EyesMark(vm, size = height * 2.1f)
        Text("OggleBox", style = TextStyle(fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = (height.value * 0.95f).sp, letterSpacing = (-0.2).sp, color = P.Text))
    }
}

/** Loading: the eyes glancing left and right, with the odd blink. */
@Composable
fun EyesLoader(size: Dp = 56.dp) {
    val t = rememberInfiniteTransition(label = "loader")
    val x by t.animateFloat(-0.8f, 0.8f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "x")
    val blink by t.animateFloat(1f, 1f, infiniteRepeatable(keyframes { durationMillis = 2600; 1f at 2300; 0.1f at 2400; 1f at 2500 }), label = "b")
    Canvas(Modifier.width(size).height(size * 0.45f)) {
        val r = this.size.height / 2.2f
        listOf(this.size.width / 2 - r * 1.15f, this.size.width / 2 + r * 1.15f).forEach { cx ->
            drawEye(Offset(cx, this.size.height / 2), r, Offset(x, 0.15f), Color.White, showBrow = false, blink = blink)
        }
    }
}

@Composable
fun Avatar(profile: Profile?, size: Dp, look: Offset = Offset(0.25f, 0.25f)) {
    val colour = P.Avatars[(profile?.colour ?: 0) % P.Avatars.size]
    Canvas(Modifier.size(size)) {
        drawCircle(colour)
        drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent)), radius = this.size.minDimension / 2)
        val r = this.size.minDimension * 0.17f
        val cy = this.size.height * 0.52f
        drawEye(Offset(this.size.width / 2 - r * 1.15f, cy), r, look, Color.White, showBrow = false)
        drawEye(Offset(this.size.width / 2 + r * 1.15f, cy), r, look, Color.White, showBrow = false)
    }
}

@Composable
fun SearchIcon(color: Color, size: Dp = 15.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        drawCircle(color, s * 0.31f, Offset(s * 0.43f, s * 0.43f), style = Stroke(s * 0.11f))
        drawLine(color, Offset(s * 0.66f, s * 0.66f), Offset(s * 0.9f, s * 0.9f), strokeWidth = s * 0.11f, cap = StrokeCap.Round)
    }
}

/** Slim top bar: logo, sections (current one underlined in red), search, clock and profile. */
@Composable
fun Header(vm: AppViewModel, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(52.dp).padding(horizontal = H_PAD.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { Logo(vm) }
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            NavItem(vm, "Home", vm.screen == Screen.Home) { vm.go(Screen.Home) }
            NavItem(vm, "Live TV", vm.screen == Screen.Live) { vm.go(Screen.Live) }
            NavItem(vm, "Guide", vm.screen == Screen.Guide) { vm.go(Screen.Guide) }
            NavItem(vm, "Series", vm.screen == Screen.Series || vm.screen == Screen.SeriesDetail) { vm.openSeriesList() }
            NavItem(vm, "Films", vm.screen == Screen.Films) { vm.openFilms() }
            NavItem(vm, "Recordings", vm.screen == Screen.Recordings) { vm.refreshRecordings(); vm.go(Screen.Recordings) }
        }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile({ vm.openSearch() }, vm = vm, shape = CircleShape, scaleBy = 1.05f, ring = false) { f ->
                Box(Modifier.background(if (f) Color.White else Color.Transparent, CircleShape).padding(7.dp)) { SearchIcon(if (f) P.Ink else P.Text) }
            }
            Clock(Modifier.padding(horizontal = 4.dp))
            Tile({ vm.profileMenu = true }, vm = vm, shape = CircleShape, scaleBy = 1.12f, ring = false) { f ->
                Box(Modifier.border(2.dp, if (f) Color.White else Color.Transparent, CircleShape).padding(2.dp)) {
                    Avatar(vm.profile, 24.dp)
                    if (vm.update != null) Box(Modifier.align(Alignment.TopEnd).size(7.dp).background(P.Red, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun NavItem(vm: AppViewModel, label: String, selected: Boolean, onClick: () -> Unit) {
    Tile(onClick, vm = vm, shape = CircleShape, scaleBy = 1.04f, ring = false) { focused ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                style = T.Item.copy(fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium, color = when {
                    focused -> P.Ink; selected -> P.Text; else -> P.Text.copy(alpha = 0.62f)
                }),
                modifier = Modifier.background(if (focused) Color.White else Color.Transparent, CircleShape).padding(horizontal = 11.dp, vertical = 6.dp),
            )
            Box(Modifier.offset(y = (-1).dp).width(14.dp).height(2.dp).background(if (selected && !focused) P.Red else Color.Transparent, CircleShape))
        }
    }
}

/** A floating menu. */
@Composable
fun OptionsSheet(vm: AppViewModel, title: String, subtitle: String?, items: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(title) { delay(60); runCatching { first.requestFocus() } }
    TvDialog({ onDismiss() }) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(300.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xF21A1A21)).border(1.dp, P.Edge, RoundedCornerShape(18.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = T.Title.copy(fontSize = 17.sp, lineHeight = 21.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = T.Meta, modifier = Modifier.padding(bottom = 6.dp))
            items.forEachIndexed { i, (label, action) ->
                MenuRow(vm, label, { action(); onDismiss() }, if (i == 0) first else null)
            }
        }
    }
    }
}

@Composable
fun MenuRow(vm: AppViewModel, label: String, onClick: () -> Unit, focusRequester: FocusRequester? = null, trailing: String? = null, onLongClick: (() -> Unit)? = null) {
    Tile(onClick, Modifier.fillMaxWidth(), vm, RoundedCornerShape(10.dp), focusRequester, scaleBy = 1.02f, ring = false, onLongClick = onLongClick) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) Color.White else Color.Transparent).padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = T.Item.copy(fontSize = 13.sp, color = if (f) P.Ink else P.Text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (trailing != null) Text(trailing, style = T.Small.copy(color = if (f) P.Ink.copy(alpha = 0.6f) else P.Faint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
        }
    }
}


/**
 * A pop-up that owns the remote: it opens in its own window, so ▲▼◀▶ can only move between
 * its own options and nothing on the screen behind can be reached or pressed. Back closes it.
 * A held OK that opened it can't press anything in it, and neither can letting go of OK.
 */
@Composable
fun TvDialog(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = androidx.compose.ui.platform.LocalView.current
        LaunchedEffect(view) {
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                w.setDimAmount(0f)
                w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                w.setWindowAnimations(0)
            }
        }
        Box(
            Modifier.fillMaxSize().onPreviewKeyEvent { e ->
                val n = e.nativeKeyEvent
                val ok = n.keyCode == AKey.KEYCODE_DPAD_CENTER || n.keyCode == AKey.KEYCODE_ENTER || n.keyCode == AKey.KEYCODE_NUMPAD_ENTER || n.keyCode == AKey.KEYCODE_BUTTON_A
                when {
                    !ok -> false
                    n.action == AKey.ACTION_DOWN && n.repeatCount > 0 -> true
                    n.action == AKey.ACTION_DOWN -> { ie.ogglebox.tv.OkGuard.swallowRelease = false; false }
                    n.action == AKey.ACTION_UP && ie.ogglebox.tv.OkGuard.swallowRelease -> { ie.ogglebox.tv.OkGuard.swallowRelease = false; true }
                    else -> false
                }
            },
            content = content,
        )
    }
}
