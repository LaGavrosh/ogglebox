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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Mood
import ie.ogglebox.tv.R
import ie.ogglebox.tv.Screen
import ie.ogglebox.tv.data.Profile
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.min

/** OggleBox design tokens: deep dark, white glass, one red accent. */
object P {
    val Bg = Color(0xFF0B0B0F)
    val Text = Color(0xFFF7F7FA)
    val Sub = Color(0xB3FFFFFF)
    val Faint = Color(0x73FFFFFF)
    val Glass = Color(0x17FFFFFF)
    val GlassHi = Color(0x2EFFFFFF)
    val Edge = Color(0x24FFFFFF)
    val EdgeHi = Color(0x8CFFFFFF)
    val Red = Color(0xFFFF4B3E)
    val Ink = Color(0xFF111111)
    val EyeWhite = Color(0xFFFFFDF6)
    val EyeShade = Color(0xFFE4DCCB)

    val Sans = FontFamily(
        Font(R.font.jakarta_regular, FontWeight.Normal),
        Font(R.font.jakarta_medium, FontWeight.Medium),
        Font(R.font.jakarta_semibold, FontWeight.SemiBold),
        Font(R.font.jakarta_bold, FontWeight.Bold),
        Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
    )
    val Logo = FontFamily(Font(R.font.bricolage_extrabold, FontWeight.ExtraBold))
    val Soft = FontFamily(Font(R.font.outfit_medium, FontWeight.Medium))

    /** Profile colours. */
    val Avatars = listOf(Color(0xFFFF4B3E), Color(0xFF3D7BFF), Color(0xFF1FBF8F), Color(0xFFFFB020), Color(0xFFB45CFF), Color(0xFFFF5FA8))
    /** Calm fallback tones when a show has no artwork. */
    private val tones = listOf(Color(0xFF2B2F3A), Color(0xFF2E2A3A), Color(0xFF233238), Color(0xFF3A2C2C), Color(0xFF2C3426))
    fun tone(seed: String) = tones[(seed.hashCode() and 0x7fffffff) % tones.size]
}

fun Modifier.glass(focused: Boolean = false, shape: Shape = RoundedCornerShape(16.dp)): Modifier =
    this.clip(shape)
        .background(if (focused) P.GlassHi else P.Glass, shape)
        .background(Brush.verticalGradient(0f to Color.White.copy(alpha = if (focused) 0.10f else 0.05f), 0.6f to Color.Transparent), shape)
        .border(1.dp, if (focused) P.EdgeHi else P.Edge, shape)

/**
 * Everything you can land on with the remote. Focus = lift, a crisp white edge and a soft glow;
 * the mascot eyes look at it. Hold OK for [onLongClick].
 */
@Composable
fun Tile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    vm: AppViewModel? = null,
    shape: Shape = RoundedCornerShape(14.dp),
    focusRequester: FocusRequester? = null,
    scaleBy: Float = 1.06f,
    ring: Boolean = true,
    onFocused: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) scaleBy else 1f, tween(160), label = "tile")
    var centre by remember { mutableStateOf(Offset.Zero) }
    var downAt by remember { mutableStateOf(false) }
    var longFired by remember { mutableStateOf(false) }
    LaunchedEffect(focused) { if (focused) { onFocused(); vm?.lookAt = centre } }
    Box(
        modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onGloballyPositioned { centre = it.boundsInRoot().center }
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focused && ring) Modifier.shadow(22.dp, shape, ambientColor = Color.White, spotColor = Color.White) else Modifier)
            .clip(shape)
            .then(if (focused && ring) Modifier.border(2.dp, Color.White.copy(alpha = 0.92f), shape) else Modifier)
            .then(
                if (onLongClick == null) Modifier else Modifier.onPreviewKeyEvent { e ->
                    val k = e.key.nativeKeyCode
                    if (k != AKey.KEYCODE_DPAD_CENTER && k != AKey.KEYCODE_ENTER && k != AKey.KEYCODE_NUMPAD_ENTER) return@onPreviewKeyEvent false
                    when (e.type) {
                        KeyEventType.KeyDown -> {
                            val rep = e.nativeKeyEvent.repeatCount
                            if (rep == 0) { downAt = true; longFired = false }
                            if (rep >= 8 && !longFired) { longFired = true; onLongClick() }
                            true
                        }
                        KeyEventType.KeyUp -> { if (downAt && !longFired) onClick(); downAt = false; true }
                        else -> true
                    }
                },
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) { content(focused) }
}

/** Rounded pill button: glass at rest, solid white when the remote is on it. */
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
) {
    Tile(onClick, modifier, vm, CircleShape, focusRequester, scaleBy = 1.05f, ring = false) { focused ->
        val solid = focused || primary
        Box(
            Modifier
                .then(if (solid) Modifier.background(if (focused) Color.White else Color.White.copy(alpha = 0.9f), CircleShape) else Modifier.glass(selected, CircleShape))
                .padding(horizontal = if (small) 14.dp else 20.dp, vertical = if (small) 7.dp else 10.dp),
        ) {
            Text(label, color = if (solid) P.Ink else P.Text, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = if (small) 12.sp else 14.sp)
        }
    }
}

/** Kept for older screens: same as Pill. */
@Composable
fun PopButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, vm: AppViewModel? = null, primary: Boolean = false, focusRequester: FocusRequester? = null) =
    Pill(label, onClick, modifier, vm, primary, focusRequester)

/** Original artwork. If there's none, a calm tone with the title on it. */
@Composable
fun Art(url: String?, title: String, modifier: Modifier = Modifier, fit: ContentScale = ContentScale.Crop) {
    Box(modifier.background(P.tone(title))) {
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = fit, modifier = Modifier.fillMaxSize())
        else Text(title, color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
}

/** A soft, blurred wash of the current artwork behind the screen (a tiny image scaled up). */
@Composable
fun Backdrop(url: String?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(modifier) {
        if (url != null) AsyncImage(
            model = ImageRequest.Builder(ctx).data(url).size(36).crossfade(400).build(),
            contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
            modifier = Modifier.fillMaxSize().alpha(0.55f),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to P.Bg, 0.55f to P.Bg.copy(alpha = 0.55f), 1f to P.Bg.copy(alpha = 0.2f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to P.Bg)))
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = Color.White, track: Color = Color.White.copy(alpha = 0.22f)) {
    Box(modifier.clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(CircleShape).background(color))
    }
}

/** A card with original artwork, a title underneath and an optional progress bar. */
@Composable
fun ArtCard(
    vm: AppViewModel,
    title: String,
    subtitle: String?,
    image: String?,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 196.dp,
    height: Dp = 110.dp,
    badge: String? = null,
    fit: ContentScale = ContentScale.Crop,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    Column(modifier.width(width)) {
        Tile(onClick, Modifier.width(width).height(height), vm, focusRequester = focusRequester, onFocused = onFocused, onLongClick = onLongClick) {
            Art(image, title, Modifier.fillMaxSize(), fit)
            if (badge != null) Text(
                badge, color = Color.White, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 9.sp,
                modifier = Modifier.padding(8.dp).glass(false, RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (progress != null) ProgressBar(progress, Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 9.dp).fillMaxWidth().height(4.dp), color = P.Red)
        }
        Text(title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp))
        if (subtitle != null) Text(subtitle, color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = modifier)
}

@Composable
fun Clock(modifier: Modifier = Modifier, size: Int = 16, color: Color = P.Text) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(10_000) } }
    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), modifier, color = color, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = size.sp)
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

/** One cartoon eye: white, ink ring, shaded bottom, shiny pupil, expressive brow. */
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
        val cover = maxOf(1f - blink, lid)
        drawArc(P.Bg, 180f, 180f, true, topLeft = c - Offset(r, r), size = Size(2 * r, (4 * r * cover).coerceAtMost(2 * r)))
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

/** The OggleBox eyes behind red glasses. They follow the remote, doze and side-eye. */
@Composable
fun EyesMark(vm: AppViewModel?, size: Dp = 40.dp, brows: Boolean = true) {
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
    Canvas(Modifier.width(size).height(size * 0.62f).onGloballyPositioned { centre = it.boundsInRoot().center }) {
        val gw = this.size.width
        val s = gw / Glasses.W
        val gc = Offset(gw / 2, this.size.height * 0.58f)
        Glasses.lensCentres.forEachIndexed { i, lc ->
            val c = gc + Offset((lc.x - Glasses.W / 2) * s, (lc.y - Glasses.H / 2) * s)
            drawEye(c, Glasses.LENS_R * s * 0.95f, look, Color.White, browLift = Glasses.LENS_R * s * 0.55f,
                browTilt = if (vm?.mood == Mood.SideEye) (if (i == 0) 8f else -12f) else 0f, lid = lid, showBrow = brows)
        }
        with(Glasses) { drawGlasses(gc, gw, 0f, P.Red, lens = 12f, barW = 8f) }
    }
}

/** Header logo (interim, while new logo options are on the canvas). */
@Composable
fun Logo(vm: AppViewModel?, height: Dp = 22.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EyesMark(vm, size = height * 2.1f)
        Text("OggleBox", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = (height.value * 0.95f).sp, letterSpacing = (-0.3).sp)
    }
}

/** Loading: the eyes looking left and right, blinking now and then. Replaces "Tuning…". */
@Composable
fun EyesLoader(size: Dp = 70.dp) {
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

/** A profile picture: the OggleBox eyes on the person's colour. */
@Composable
fun Avatar(profile: Profile?, size: Dp, look: Offset = Offset(0.25f, 0.25f)) {
    val colour = P.Avatars[(profile?.colour ?: 0) % P.Avatars.size]
    Canvas(Modifier.size(size)) {
        drawCircle(colour)
        drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)), radius = this.size.minDimension / 2)
        val r = this.size.minDimension * 0.17f
        val cy = this.size.height * 0.52f
        drawEye(Offset(this.size.width / 2 - r * 1.15f, cy), r, look, Color.White, showBrow = false)
        drawEye(Offset(this.size.width / 2 + r * 1.15f, cy), r, look, Color.White, showBrow = false)
    }
}

/** Magnifying glass. */
@Composable
fun SearchIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        drawCircle(color, s * 0.32f, Offset(s * 0.42f, s * 0.42f), style = Stroke(s * 0.12f))
        drawLine(color, Offset(s * 0.66f, s * 0.66f), Offset(s * 0.92f, s * 0.92f), strokeWidth = s * 0.13f, cap = StrokeCap.Round)
    }
}

/** Top bar: logo, a glass navigation pill, clock and who's watching. */
@Composable
fun Header(vm: AppViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Logo(vm)
        Row(Modifier.glass(false, CircleShape).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Tile({ vm.openSearch() }, vm = vm, shape = CircleShape, scaleBy = 1.05f, ring = false) { f ->
                Box(Modifier.background(if (f) Color.White else Color.Transparent, CircleShape).padding(9.dp)) { SearchIcon(if (f) P.Ink else P.Text) }
            }
            NavItem(vm, "Home", vm.screen == Screen.Home) { vm.go(Screen.Home) }
            NavItem(vm, "Live TV", vm.screen == Screen.Live) { vm.go(Screen.Live) }
            NavItem(vm, "Series", vm.screen == Screen.Series || vm.screen == Screen.SeriesDetail) { vm.openSeriesList() }
            NavItem(vm, "Films", vm.screen == Screen.Films) { vm.openFilms() }
            NavItem(vm, "Recordings", vm.screen == Screen.Recordings) { vm.refreshRecordings(); vm.go(Screen.Recordings) }
            NavItem(vm, "Multiview", vm.screen == Screen.Multiview) { vm.openMultiview() }
            NavItem(vm, "Settings", vm.screen == Screen.Settings) { vm.go(Screen.Settings) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Clock()
            Tile({ vm.go(Screen.Profiles) }, vm = vm, shape = CircleShape, scaleBy = 1.1f) { Avatar(vm.profile, 30.dp) }
        }
    }
}

@Composable
private fun NavItem(vm: AppViewModel, label: String, selected: Boolean, onClick: () -> Unit) {
    Tile(onClick, vm = vm, shape = CircleShape, scaleBy = 1.04f, ring = false) { focused ->
        Text(
            label, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            color = if (focused) P.Ink else if (selected) P.Text else P.Sub,
            modifier = Modifier
                .background(if (focused) Color.White else if (selected) P.GlassHi else Color.Transparent, CircleShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/** A floating glass menu: hold OK on something to get one. */
@Composable
fun OptionsSheet(vm: AppViewModel, title: String, subtitle: String?, items: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(title) { delay(60); runCatching { first.requestFocus() } }
    androidx.activity.compose.BackHandler { onDismiss() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(360.dp).glass(false, RoundedCornerShape(24.dp)).background(Color(0xCC16161C)).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = P.Faint, fontFamily = P.Sans, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
            items.forEachIndexed { i, (label, action) ->
                Pill(label, { action(); onDismiss() }, Modifier.fillMaxWidth(), vm, focusRequester = if (i == 0) first else null)
            }
        }
    }
}
