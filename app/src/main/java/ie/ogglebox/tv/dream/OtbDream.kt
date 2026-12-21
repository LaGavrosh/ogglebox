package ie.ogglebox.tv.dream

import android.service.dreams.DreamService
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import coil.compose.AsyncImage
import ie.ogglebox.tv.data.Prefs
import ie.ogglebox.tv.ui.Brand
import ie.ogglebox.tv.ui.Clock
import ie.ogglebox.tv.ui.P
import ie.ogglebox.tv.ui.drawTelly
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * The OTB screensaver: slow, crossfading artwork from your films and series, and the OTB telly
 * drifting gently around the screen so nothing burns in. Pick it in the Shield's Settings › Screen saver.
 */
class OtbDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        val art = Prefs(this).dreamArt.shuffled()
        val view = ComposeView(this).apply { setContent { Screensaver(art) } }
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        setContentView(view)
    }

    override fun onDreamingStarted() { super.onDreamingStarted(); registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
    override fun onDreamingStopped() { registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE); super.onDreamingStopped() }
    override fun onDetachedFromWindow() { registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY); super.onDetachedFromWindow() }
}

@Composable
private fun Screensaver(art: List<Pair<String, String>>) {
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(art) { while (art.size > 1) { delay(12_000); i = (i + 1) % art.size } }
    val t = rememberInfiniteTransition(label = "dream")
    val zoom by t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")
    // The telly drifts on a slow, never-repeating-looking path.
    val dx by t.animateFloat(0f, 1f, infiniteRepeatable(tween(47_000, easing = LinearEasing), RepeatMode.Reverse), label = "dx")
    val dy by t.animateFloat(0f, 1f, infiniteRepeatable(tween(31_000, easing = LinearEasing), RepeatMode.Reverse), label = "dy")
    val wiggle by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "w")

    Box(Modifier.fillMaxSize().background(P.Bg)) {
        Crossfade(art.getOrNull(i), animationSpec = tween(2500), label = "art") { a ->
            if (a != null) AsyncImage(a.second, a.first, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom }, contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x66000000), 0.55f to Color.Transparent, 1f to Color(0xCC000000))))
        art.getOrNull(i)?.let { (title, _) ->
            Column(Modifier.align(Alignment.BottomStart).padding(start = 56.dp, bottom = 44.dp)) {
                Text("ON OTB", color = Brand.Tango, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                Text(title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, maxLines = 1)
            }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 56.dp)) { Clock(size = 22) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val s = 120.dp
            val x = (maxWidth - s) * dx
            val y = (maxHeight - s) * (0.15f + 0.6f * dy)
            Canvas(Modifier.offset(x, y).size(s)) {
                scale(size.width / 512f, Offset.Zero) { drawTelly(Brand.Tango, antenna = wiggle * abs(1f), bColor = Color.White) }
            }
        }
    }
}
