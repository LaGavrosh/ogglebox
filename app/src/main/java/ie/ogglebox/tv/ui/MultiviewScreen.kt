package ie.ogglebox.tv.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.data.Channel
import kotlinx.coroutines.delay

/** Up to four channels at once, never more than the account allows. The screen you're on has the sound. */
@Composable
fun MultiviewScreen(vm: AppViewModel) {
    val n = vm.maxConnections.coerceIn(1, 4)
    var active by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf<Int?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    BackHandler(enabled = picking != null) { picking = null }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (n < 2) {
            Column(Modifier.align(Alignment.Center).glass(false, RoundedCornerShape(28.dp)).padding(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                EyesMark(vm, 64.dp)
                Text("Your plan allows one screen at a time", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp))
                Text("Multiview needs a plan with 2 or more connections. If you upgrade, it switches on by itself.",
                    color = P.Sub, fontFamily = P.Sans, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp).width(480.dp))
                Pill("Back home", { vm.back() }, Modifier.padding(top = 20.dp), vm, primary = true, focusRequester = first)
            }
            return@Box
        }
        val tiles = vm.multiview.take(n)
        val rows = if (tiles.size <= 2) listOf(tiles.indices.toList()) else listOf(listOf(0, 1), (2 until tiles.size).toList())
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { r ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.forEach { i ->
                        Tile({ picking = i }, Modifier.weight(1f).fillMaxHeight(), vm, RoundedCornerShape(16.dp),
                            focusRequester = if (i == 0) first else null, scaleBy = 1f, ring = false, onFocused = { active = i }) { _ ->
                            MultiTile(vm, tiles[i], active == i)
                        }
                    }
                }
            }
        }
        Text("OK to swap a channel  ·  the highlighted screen has the sound", color = P.Text, fontFamily = P.Sans, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).glass(false, CircleShape).padding(horizontal = 14.dp, vertical = 7.dp))

        picking?.let { idx ->
            val pick = remember { FocusRequester() }
            LaunchedEffect(idx) { delay(80); runCatching { pick.requestFocus() } }
            Box(Modifier.fillMaxHeight().width(380.dp).padding(16.dp).glass(false, RoundedCornerShape(24.dp)).background(Color(0xE612121A)).align(Alignment.CenterStart)) {
                Column(Modifier.padding(20.dp)) {
                    Text("Screen ${idx + 1}", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Pill("Watch full screen", { tiles.getOrNull(idx)?.let { vm.playChannel(it) }; picking = null },
                        Modifier.padding(top = 12.dp), vm, primary = true, focusRequester = pick)
                    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items((vm.favouriteChannels + vm.recentChannelList + vm.channels).distinctBy { it.streamId }.take(300), key = { it.streamId }) { c ->
                            Tile({ vm.swapMultiview(idx, c); picking = null }, Modifier.fillMaxWidth(), vm, RoundedCornerShape(12.dp), scaleBy = 1.02f, ring = false) { f ->
                                Text((if (c.streamId in vm.favourites) "★ " else "") + "${c.num}   ${c.name}", color = P.Text, fontFamily = P.Sans,
                                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().then(if (f) Modifier.glass(true, RoundedCornerShape(12.dp)) else Modifier).padding(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiTile(vm: AppViewModel, c: Channel, audio: Boolean) {
    val context = LocalContext.current
    var hls by remember(c.streamId) { mutableStateOf(vm.prefs.preferHls) }
    var failed by remember(c.streamId) { mutableStateOf(false) }
    var loading by remember(c.streamId) { mutableStateOf(true) }
    val player = remember(c.streamId) { ie.ogglebox.tv.player.buildPlayer(context, vm.surround, handleFocus = false).apply { playWhenReady = true } }
    DisposableEffect(player) {
        val boost = ie.ogglebox.tv.player.VolumeBoost(player, if (vm.surround) 0 else vm.volumeBoost)
        onDispose { boost.release(); player.release() }
    }
    LaunchedEffect(c.streamId, hls) { player.setMediaItem(MediaItem.fromUri(vm.liveUrlFor(c, hls))); player.prepare() }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { if (!hls) hls = true else failed = true }
            override fun onPlaybackStateChanged(state: Int) { loading = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE }
        }
        player.addListener(l); onDispose { player.removeListener(l) }
    }
    LaunchedEffect(audio) { player.volume = if (audio) 1f else 0f }
    Box(Modifier.fillMaxSize().background(Color.Black).border(if (audio) 3.dp else 1.dp, if (audio) Color.White else P.Edge, RoundedCornerShape(16.dp))) {
        AndroidView(factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                isFocusable = false; descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                this.player = player
            }
        }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
        Text("${c.num}  ${c.name}" + if (audio) "   ·   Sound" else "", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1,
            modifier = Modifier.padding(10.dp).glass(audio, CircleShape).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 4.dp))
        if (failed) Text("Not playing", color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
        else if (loading) Box(Modifier.align(Alignment.Center)) { EyesLoader(48.dp) }
    }
}
