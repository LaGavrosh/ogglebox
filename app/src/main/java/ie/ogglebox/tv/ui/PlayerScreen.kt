package ie.ogglebox.tv.ui

import android.view.KeyEvent as AKey
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import ie.ogglebox.tv.Mood
import ie.ogglebox.tv.Playable
import ie.ogglebox.tv.Screen
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(vm: AppViewModel) {
    val item = vm.playing ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val context = LocalContext.current
    val live = item.kind == "live"
    val player = remember { ExoPlayer.Builder(context).build().apply { playWhenReady = true } }

    var hls by remember(item.key) { mutableStateOf(item.url.endsWith(".m3u8")) }
    var failed by remember(item.key) { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var paused by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(true) }
    var showActions by remember { mutableStateOf(false) }
    var showList by remember { mutableStateOf(false) }
    var poke by remember { mutableIntStateOf(0) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    val root = remember { FocusRequester() }
    val firstAction = remember { FocusRequester() }

    fun save() { if (!live) vm.savePosition(item, player.currentPosition, player.duration.coerceAtLeast(0)) }

    // Load whatever we've been asked to play.
    LaunchedEffect(item.key, hls) {
        val url = if (live && item.channel != null) vm.liveUrlFor(item.channel, hls) else item.url
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        if (!live && item.startMs > 0) player.seekTo(item.startMs)
        player.playWhenReady = true
        vm.mood = Mood.Normal
    }
    DisposableEffect(item.key) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (live && !hls) { hls = true } else {
                    failed = true; vm.mood = Mood.SideEye
                    item.channel?.let { vm.channelFailed(it) }
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    failed = false
                    item.channel?.let { vm.channelWorked(it); vm.prefs.preferHls = hls }
                }
                if (state == Player.STATE_ENDED && !live) {
                    vm.savePosition(item, player.duration, player.duration)
                    if (item.next != null) vm.playNext() else vm.back()
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { paused = !isPlaying && !buffering }
        }
        player.addListener(l)
        onDispose { save(); player.removeListener(l) }
    }
    DisposableEffect(Unit) { onDispose { player.release(); vm.mood = Mood.Normal } }

    // Keep the clock, save your place every 10 seconds, and doze off if you leave it paused.
    LaunchedEffect(item.key) {
        var still = 0
        while (true) {
            pos = player.currentPosition; dur = player.duration.coerceAtLeast(0)
            if (paused) { still++; if (still > 30) vm.mood = Mood.Sleepy } else { still = 0; if (vm.mood == Mood.Sleepy) vm.mood = Mood.Normal }
            if (!live && still == 0 && pos > 0 && (pos / 1000) % 10 == 0L) save()
            delay(1000)
        }
    }
    LaunchedEffect(item.key) { showInfo = true; poke++ }
    LaunchedEffect(poke, showList, showActions, paused) {
        if (!showList && !showActions && !paused) { delay(5000); showInfo = false }
    }
    LaunchedEffect(showList, showActions) {
        if (showActions) { delay(80); runCatching { firstAction.requestFocus() } }
        else if (!showList) { delay(60); runCatching { root.requestFocus() } }
    }

    BackHandler {
        when {
            showList -> showList = false
            showActions -> { showActions = false; showInfo = false }
            else -> { save(); vm.back() }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(root)
            .onKeyEvent { e ->
                if (showList || showActions || e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val k = e.key.nativeKeyCode
                if (live) when (k) {
                    AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_CHANNEL_UP -> { vm.zap(+1); true }
                    AKey.KEYCODE_DPAD_DOWN, AKey.KEYCODE_CHANNEL_DOWN -> { vm.zap(-1); true }
                    AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_MENU -> { showList = true; true }
                    AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> { showInfo = true; showActions = true; true }
                    AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_INFO -> { showInfo = !showInfo; poke++; true }
                    else -> false
                } else when (k) {
                    AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER, AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_SPACE -> {
                        if (player.isPlaying) player.pause() else player.play(); showInfo = true; poke++; true
                    }
                    AKey.KEYCODE_MEDIA_PLAY -> { player.play(); true }
                    AKey.KEYCODE_MEDIA_PAUSE -> { player.pause(); showInfo = true; true }
                    AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_MEDIA_REWIND -> { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)); showInfo = true; poke++; true }
                    AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_MEDIA_FAST_FORWARD -> { player.seekTo(player.currentPosition + 30_000); showInfo = true; poke++; true }
                    AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_DPAD_DOWN, AKey.KEYCODE_INFO -> { showInfo = !showInfo; poke++; true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (failed) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(vm, height = 40.dp)
                Text("THIS ONE WON'T PLAY RIGHT NOW", color = P.Yellow, fontFamily = P.Display, fontSize = 26.sp, modifier = Modifier.padding(top = 18.dp))
                Text(if (live) "Press ▲ or ▼ to try another channel." else "Press Back and try again in a minute.", color = P.Muted, fontSize = 14.sp)
            }
        } else if (buffering) {
            Text("TUNING…", color = P.Muted, fontFamily = P.Display, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center))
        }
        if (vm.mood == Mood.Sleepy) {
            Box(Modifier.align(Alignment.TopEnd).padding(26.dp).background(P.Bg.copy(alpha = 0.85f)).padding(12.dp)) { Logo(vm, height = 22.dp) }
        }

        AnimatedVisibility(showInfo || showList || showActions || paused, enter = fadeIn(), exit = fadeOut()) {
            if (live) LiveInfo(vm, item, showActions, firstAction) { showActions = false; showInfo = false }
            else VodInfo(item, pos, dur, paused)
        }
        AnimatedVisibility(showList, enter = slideInHorizontally { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut()) {
            ChannelList(vm) { showList = false }
        }
    }
}

@Composable
private fun InfoShell(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.align(Alignment.TopEnd).padding(24.dp), verticalAlignment = Alignment.CenterVertically) { Clock(size = 22) }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color(0xF0101010)))
                .padding(start = 40.dp, end = 40.dp, top = 70.dp, bottom = 28.dp),
        ) { content() }
    }
}

@Composable
private fun LiveInfo(vm: AppViewModel, item: Playable, actions: Boolean, firstAction: FocusRequester, close: () -> Unit) {
    val ch = item.channel ?: return
    val (now, next) = vm.nowNext(ch)
    val nowSec = System.currentTimeMillis() / 1000
    InfoShell {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("● LIVE", color = P.Ink, fontFamily = P.Display, fontSize = 10.sp, modifier = Modifier.background(P.Red).padding(horizontal = 7.dp, vertical = 3.dp))
            Text("${ch.num} · ${ch.name}".uppercase() + vm.categoryName(ch.categoryId).let { if (it.isBlank()) "" else " · ${it.uppercase()}" },
                color = P.Yellow, fontFamily = P.Display, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text((now?.title ?: ch.name).uppercase(), color = P.Paper, fontFamily = P.Display, fontSize = 34.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(P.Pink, Offset(5f, 5f), 0f)), modifier = Modifier.padding(top = 6.dp))
        val line = buildString {
            if (now != null) append("${hhmm(now.start)} – ${hhmm(now.end)}")
            if (next != null) append((if (isNotEmpty()) "  ·  " else "") + "Next: ${next.title} at ${hhmm(next.start)}")
            if (isEmpty()) append("No guide information for this channel")
        }
        Text(line, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        if (now != null) ProgressBar(now.progress(nowSec), Modifier.padding(top = 12.dp).fillMaxWidth().height(5.dp), color = P.Yellow, track = P.Line)
        if (actions) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PopButton("● Record this", { vm.recordNow(ch); close() }, vm = vm, primary = true, focusRequester = firstAction)
                if (now != null) PopButton("Record the series", { vm.recordSeries(ch, now.title); close() }, vm = vm)
                PopButton(if (ch.streamId in vm.favourites) "★ Favourite" else "☆ Favourite", { vm.toggleFavourite(ch) }, vm = vm)
                PopButton("Multiview", { vm.openMultiview(ch) }, vm = vm)
            }
        } else {
            Text("▲▼ change channel   ◀ channel list   OK record & more   ▶ info", color = P.Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun VodInfo(item: Playable, pos: Long, dur: Long, paused: Boolean) {
    InfoShell {
        Text(item.subtitle.uppercase(), color = P.Yellow, fontFamily = P.Display, fontSize = 11.sp, maxLines = 1)
        Text(item.title.uppercase(), color = P.Paper, fontFamily = P.Display, fontSize = 34.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(P.Pink, Offset(5f, 5f), 0f)), modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(clock(pos), color = P.Paper, fontFamily = P.Display, fontSize = 12.sp)
            ProgressBar(if (dur > 0) pos.toFloat() / dur else 0f, Modifier.weight(1f).height(6.dp), color = P.Yellow, track = P.Line)
            Text(clock(dur), color = P.Muted, fontFamily = P.Display, fontSize = 12.sp)
        }
        Text(
            (if (paused) "PAUSED  ·  " else "") + "OK play/pause   ◀ back 10s   ▶ forward 30s" + (if (item.next != null) "   ·   Next: ${item.next.subtitle}" else ""),
            color = P.Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp),
        )
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun ChannelList(vm: AppViewModel, onClose: () -> Unit) {
    val list = vm.zapList.ifEmpty { vm.channels }
    val start = list.indexOfFirst { it.streamId == vm.playing?.channel?.streamId }.coerceAtLeast(0)
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (start - 3).coerceAtLeast(0))
    val cur = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { cur.requestFocus() } }
    Box(Modifier.fillMaxHeight().width(380.dp).background(Brush.horizontalGradient(0.75f to Color(0xF5101010), 1f to Color.Transparent))) {
        Column(Modifier.padding(start = 26.dp, top = 26.dp, end = 20.dp)) {
            Text("CHANNELS", color = P.Yellow, fontFamily = P.Display, fontSize = 22.sp, style = TextStyle(shadow = Shadow(P.Pink, Offset(4f, 4f), 0f)))
            Text("OK to watch · ▶ to star", color = P.Dim, fontSize = 11.sp)
            LazyColumn(state = state, contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                itemsIndexed(list, key = { _, c -> c.streamId }) { i, c ->
                    val (now, _) = vm.nowNext(c)
                    val playing = c.streamId == vm.playing?.channel?.streamId
                    Tile(
                        { vm.switchChannel(c); onClose() },
                        Modifier.fillMaxWidth().onKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key.nativeKeyCode == AKey.KEYCODE_DPAD_RIGHT) { vm.toggleFavourite(c); true } else false
                        },
                        vm, focusRequester = if (i == start) cur else null, scaleBy = 1.02f, onFocused = { vm.loadEpg(c) },
                    ) { focused ->
                        Row(
                            Modifier.fillMaxWidth().background(if (focused) P.Yellow else Color.Transparent).padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(c.num.toString(), color = if (focused) P.Ink else P.Dim, fontFamily = P.Display, fontSize = 11.sp, modifier = Modifier.width(34.dp))
                            Box(Modifier.size(32.dp).border(1.dp, P.Ink)) { PrintedArt(c.icon, c.name, Modifier.fillMaxSize()) }
                            Column(Modifier.weight(1f)) {
                                Text((if (c.streamId in vm.favourites) "★ " else "") + c.name, color = if (focused) P.Ink else if (playing) P.Yellow else P.Paper,
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(now?.title ?: " ", color = if (focused) P.Ink else P.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
