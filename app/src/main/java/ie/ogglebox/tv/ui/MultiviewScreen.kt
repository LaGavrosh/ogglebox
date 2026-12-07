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

/**
 * Up to four channels at once, never more than the account allows (so it can't get you flagged).
 * The tile you're on plays the sound.
 */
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
            Column(Modifier.align(Alignment.Center).padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(vm, height = 34.dp)
                Text("YOUR PLAN ALLOWS ONE SCREEN AT A TIME", color = P.Yellow, fontFamily = P.Display, fontSize = 24.sp, modifier = Modifier.padding(top = 20.dp))
                Text("Multiview needs a plan with 2 or more connections. Ask your provider about upgrading, and this lights up automatically.",
                    color = P.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp).width(560.dp))
                PopButton("Back home", { vm.back() }, Modifier.padding(top = 20.dp), vm, primary = true, focusRequester = first)
            }
            return@Box
        }
        val tiles = vm.multiview.take(n)
        val rows = if (tiles.size <= 2) listOf(tiles.indices.toList()) else listOf(listOf(0, 1), (2 until tiles.size).toList())
        Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { r ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.forEach { i ->
                        val c = tiles[i]
                        Tile(
                            { picking = i }, Modifier.weight(1f).fillMaxHeight(), vm,
                            focusRequester = if (i == 0) first else null, scaleBy = 1f, ring = P.Yellow,
                            onFocused = { active = i },
                        ) { _ -> MultiTile(vm, c, active == i) }
                    }
                }
            }
        }
        Text("OK to swap channel · the yellow-framed screen has the sound", color = P.Paper, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).background(P.Ink.copy(alpha = 0.8f)).padding(horizontal = 10.dp, vertical = 5.dp))

        picking?.let { idx ->
            val pick = remember { FocusRequester() }
            LaunchedEffect(idx) { delay(80); runCatching { pick.requestFocus() } }
            Box(Modifier.fillMaxHeight().width(360.dp).background(Color(0xF5101010)).align(Alignment.CenterStart)) {
                Column(Modifier.padding(24.dp)) {
                    Text("SWAP SCREEN ${idx + 1}", color = P.Yellow, fontFamily = P.Display, fontSize = 20.sp)
                    PopButton("Watch it full screen", { tiles.getOrNull(idx)?.let { vm.playChannel(it) }; picking = null },
                        Modifier.padding(top = 10.dp), vm, primary = true, focusRequester = pick)
                    LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items((vm.favouriteChannels + vm.recentChannelList + vm.channels).distinctBy { it.streamId }.take(300), key = { it.streamId }) { c ->
                            Tile({ vm.swapMultiview(idx, c); picking = null }, Modifier.fillMaxWidth(), vm, scaleBy = 1.02f) { focused ->
                                Text((if (c.streamId in vm.favourites) "★ " else "") + "${c.num}  ${c.name}", color = if (focused) P.Ink else P.Paper,
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().background(if (focused) P.Yellow else Color.Transparent).padding(8.dp))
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
    val player = remember(c.streamId) { ExoPlayer.Builder(context).build().apply { playWhenReady = true } }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(c.streamId, hls) {
        player.setMediaItem(MediaItem.fromUri(vm.liveUrlFor(c, hls))); player.prepare()
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { if (!hls) hls = true else failed = true }
        }
        player.addListener(l); onDispose { player.removeListener(l) }
    }
    LaunchedEffect(audio) { player.volume = if (audio) 1f else 0f }
    Box(Modifier.fillMaxSize().background(Color.Black).border(if (audio) 3.dp else 1.dp, if (audio) P.Yellow else P.Line)) {
        AndroidView(factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                isFocusable = false; descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                this.player = player
            }
        }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
        Text("${c.num} · ${c.name}".uppercase() + if (audio) "  · SOUND" else "", color = P.Ink, fontFamily = P.Display, fontSize = 10.sp, maxLines = 1,
            modifier = Modifier.padding(8.dp).background(if (audio) P.Yellow else P.Paper).padding(horizontal = 6.dp, vertical = 3.dp))
        if (failed) Text("NOT PLAYING", color = P.Yellow, fontFamily = P.Display, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
    }
}
