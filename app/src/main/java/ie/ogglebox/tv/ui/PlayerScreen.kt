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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Mood
import ie.ogglebox.tv.Playable
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(vm: AppViewModel) {
    val item = vm.playing ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val context = LocalContext.current
    val live = item.kind == "live"
    val player = remember { ie.ogglebox.tv.player.buildPlayer(context, vm.surround).apply { playWhenReady = true } }

    var hls by remember(item.key) { mutableStateOf(item.url.endsWith(".m3u8")) }
    var failed by remember(item.key) { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var paused by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(true) }
    var showOptions by remember { mutableStateOf(false) }
    var tracksTick by remember { mutableIntStateOf(0) }
    var showList by remember { mutableStateOf(false) }
    var poke by remember { mutableIntStateOf(0) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    val root = remember { FocusRequester() }

    fun save() { if (!live) vm.savePosition(item, player.currentPosition, player.duration.coerceAtLeast(0)) }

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
                    val c = item.channel
                    val alt = c?.let { vm.alternative(it) }
                    if (c != null) vm.channelFailed(c)
                    if (alt != null) { vm.toast = "That version wasn't playing, trying ${alt.quality ?: "another"}"; vm.switchChannel(alt) }
                    else { failed = true; vm.mood = Mood.SideEye }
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
            override fun onTracksChanged(tracks: Tracks) {
                tracksTick++
                val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                if (audio.isNotEmpty() && audio.none { it.isSelected }) {
                    val f = audio.first().getTrackFormat(0)
                    vm.toast = "No sound: this version's audio (${f.sampleMimeType?.substringAfter('/') ?: "unknown"}) won't play. Press ▼ to try another audio track or version."
                }
            }
        }
        val a = object : AnalyticsListener {
            override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
                vm.toast = "Sound problem: ${audioSinkError.message?.take(80) ?: "audio output failed"}"
            }
            override fun onAudioCodecError(eventTime: AnalyticsListener.EventTime, audioCodecError: Exception) {
                vm.toast = "Sound problem: ${audioCodecError.message?.take(80) ?: "couldn't decode the sound"}"
            }
        }
        player.addListener(l); player.addAnalyticsListener(a)
        onDispose { save(); player.removeListener(l); player.removeAnalyticsListener(a) }
    }
    DisposableEffect(Unit) { onDispose { player.release(); vm.mood = Mood.Normal } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> { save(); player.pause() }
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    if (live) { player.seekToDefaultPosition(); if (player.playbackState == Player.STATE_IDLE) player.prepare() }
                    player.play()
                }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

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
    LaunchedEffect(item.key) { if (live) { delay(60_000); item.channel?.let { vm.markWatched(it) } } }
    LaunchedEffect(poke, showList, showOptions, paused) {
        if (!showList && !showOptions && !paused) { delay(5000); showInfo = false }
    }
    LaunchedEffect(showList, showOptions) {
        if (!showList && !showOptions) { delay(60); runCatching { root.requestFocus() } }
    }

    BackHandler {
        when {
            showList -> showList = false
            showOptions -> showOptions = false
            else -> { save(); vm.back() }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(root)
            .onKeyEvent { e ->
                if (showList || showOptions || e.type != KeyEventType.KeyDown) return@onKeyEvent false
                val k = e.key.nativeKeyCode
                if (k == AKey.KEYCODE_DPAD_DOWN || k == AKey.KEYCODE_MENU || k == AKey.KEYCODE_CAPTIONS) { showInfo = true; showOptions = true; return@onKeyEvent true }
                if (live) when (k) {
                    AKey.KEYCODE_CHANNEL_UP -> { vm.zap(+1); true }
                    AKey.KEYCODE_CHANNEL_DOWN -> { vm.zap(-1); true }
                    AKey.KEYCODE_DPAD_LEFT -> { showList = true; true }
                    AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER ->
                        { if (showInfo) showOptions = true else showInfo = true; poke++; true }
                    AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_INFO -> { showInfo = !showInfo; poke++; true }
                    else -> false
                } else when (k) {
                    AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER, AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_SPACE -> {
                        if (player.isPlaying) player.pause() else player.play(); showInfo = true; poke++; true
                    }
                    AKey.KEYCODE_MEDIA_PLAY -> { player.play(); true }
                    AKey.KEYCODE_MEDIA_PAUSE -> { player.pause(); showInfo = true; true }
                    AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_MEDIA_REWIND -> { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)); showInfo = true; poke++; true }
                    AKey.KEYCODE_DPAD_RIGHT, AKey.KEYCODE_MEDIA_FAST_FORWARD -> { player.seekTo(player.currentPosition + 30_000); showInfo = true; poke++; true }
                    AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_INFO -> { showInfo = !showInfo; poke++; true }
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
            Column(Modifier.align(Alignment.Center).glass(false, RoundedCornerShape(24.dp)).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                EyesMark(vm, 64.dp)
                Text("This one won't play right now", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 14.dp))
                Text(if (live) "Press ◀ for the channel list, or ▼ to try another version." else "Press Back and try again in a minute.", color = P.Sub, fontFamily = P.Sans, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        } else if (buffering) {
            Box(Modifier.align(Alignment.Center)) { EyesLoader(64.dp) }
        }
        if (vm.mood == Mood.Sleepy) {
            Box(Modifier.align(Alignment.TopEnd).padding(26.dp).glass(false, RoundedCornerShape(18.dp)).padding(12.dp)) { EyesMark(vm, 64.dp) }
        }

        AnimatedVisibility(showInfo || showList || showOptions || paused, enter = fadeIn(), exit = fadeOut()) {
            if (live) LiveInfo(vm, item) else VodInfo(item, pos, dur, paused)
        }
        if (showOptions) PlayerOptions(vm, player, item, tracksTick) { showOptions = false }
        AnimatedVisibility(showList, enter = slideInHorizontally { -it } + fadeIn(), exit = slideOutHorizontally { -it } + fadeOut()) {
            ChannelList(vm) { showList = false }
        }
    }
}

@Composable
private fun InfoShell(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopEnd).padding(24.dp).glass(false, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp)) { Clock(size = 12) }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color(0xE6000000)))
                .padding(start = 48.dp, end = 48.dp, top = 70.dp, bottom = 26.dp),
        ) { content() }
    }
}

@Composable
private fun LiveInfo(vm: AppViewModel, item: Playable) {
    val ch = item.channel ?: return
    val (now, next) = vm.nowNext(ch)
    val nowSec = System.currentTimeMillis() / 1000
    InfoShell {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp, 26.dp).glass(false, RoundedCornerShape(8.dp))) { Art(ch.icon, ch.name, Modifier.fillMaxSize().padding(3.dp), ContentScale.Fit) }
            Text("LIVE", color = Color.White, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp,
                modifier = Modifier.background(P.Red, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 3.dp))
            Text("${ch.num}  ${ch.name}" + (ch.quality?.let { "  ·  $it" } ?: "") + vm.categoryName(ch.categoryId).let { if (it.isBlank()) "" else "  ·  $it" },
                color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(now?.title ?: ch.name, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        val line = buildString {
            if (now != null) append("${hhmm(now.start)} – ${hhmm(now.end)}")
            if (next != null) append((if (isNotEmpty()) "   ·   " else "") + "Next: ${next.title} at ${hhmm(next.start)}")
            if (isEmpty()) append("No guide information for this channel")
        }
        Text(line, color = P.Sub, fontFamily = P.Sans, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        if (now != null) ProgressBar(now.progress(nowSec), Modifier.padding(top = 14.dp).fillMaxWidth().height(5.dp), color = P.Red)
        Text("◀ channel list    ▼ options: audio, subtitles, record    CH +/− change channel", color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun VodInfo(item: Playable, pos: Long, dur: Long, paused: Boolean) {
    InfoShell {
        Text(item.subtitle, color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
        Text(item.title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(clock(pos), color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            ProgressBar(if (dur > 0) pos.toFloat() / dur else 0f, Modifier.weight(1f).height(6.dp), color = P.Red)
            Text("-" + clock((dur - pos).coerceAtLeast(0)), color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }
        Text(
            (if (paused) "Paused   ·   " else "") + "OK play/pause    ◀ back 10s    ▶ forward 30s    ▼ audio & subtitles" + (if (item.next != null) "    ·    Up next: ${item.next.subtitle}" else ""),
            color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp),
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
    Box(Modifier.fillMaxHeight().width(330.dp).padding(14.dp).glass(false, RoundedCornerShape(24.dp)).background(Color(0xD912121A))) {
        Column(Modifier.padding(start = 18.dp, top = 20.dp, end = 14.dp)) {
            Text("Channels", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Text("OK to watch  ·  ▶ to favourite", color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp)
            LazyColumn(state = state, contentPadding = PaddingValues(top = 12.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(list, key = { _, c -> c.streamId }) { i, c ->
                    val (now, _) = vm.nowNext(c)
                    val playing = c.streamId == vm.playing?.channel?.streamId
                    Tile(
                        { vm.switchChannel(c); onClose() },
                        Modifier.fillMaxWidth().onKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key.nativeKeyCode == AKey.KEYCODE_DPAD_RIGHT) { vm.toggleFavourite(c); true } else false
                        },
                        vm, RoundedCornerShape(12.dp), focusRequester = if (i == start) cur else null, scaleBy = 1.02f, ring = false, onFocused = { vm.loadEpg(c) },
                    ) { focused ->
                        Row(
                            Modifier.fillMaxWidth().then(if (focused) Modifier.glass(true, RoundedCornerShape(12.dp)) else Modifier).padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(c.num.toString(), color = P.Faint, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.width(32.dp))
                            Box(Modifier.size(44.dp, 28.dp).glass(false, RoundedCornerShape(6.dp))) { Art(c.icon, c.name, Modifier.fillMaxSize().padding(2.dp), ContentScale.Fit) }
                            Column(Modifier.weight(1f)) {
                                Text((if (c.streamId in vm.favourites) "★ " else "") + c.name, color = if (playing) P.Red else P.Text, fontFamily = P.Sans,
                                    fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(now?.title ?: " ", color = P.Sub, fontFamily = P.Sans, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
