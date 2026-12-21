package ie.ogglebox.tv.ui

import android.view.KeyEvent as AKey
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import ie.ogglebox.tv.ALL_ID
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.FAVOURITES_ID
import ie.ogglebox.tv.data.Channel
import ie.ogglebox.tv.data.Programme
import kotlinx.coroutines.delay

private const val SLOT_MIN = 30
private val SLOT_W = 110.dp
private const val WINDOW_MIN = 180

/** The TV guide: channels down the side, time across the top, a red line for now. */
@Composable
fun GuideScreen(vm: AppViewModel) {
    val groups = buildList {
        add(FAVOURITES_ID to "My channels")
        vm.categories.forEach { add(it.id to it.name) }
        add(ALL_ID to "All")
    }
    var picking by remember { mutableStateOf(false) }
    val group = vm.guideGroup?.takeIf { g -> groups.any { it.first == g } } ?: groups.firstOrNull()?.first ?: ALL_ID
    val channels = vm.channelsIn(group)
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); nowSec = System.currentTimeMillis() / 1000 } }
    var windowStart by remember { mutableLongStateOf(nowSec - nowSec % (SLOT_MIN * 60)) }
    var focus by remember { mutableStateOf<Pair<Channel, Programme?>?>(null) }
    var menu by remember { mutableStateOf<Pair<Channel, Programme?>?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(group, channels.isEmpty()) { delay(250); runCatching { first.requestFocus() } }
    val windowEnd = windowStart + WINDOW_MIN * 60

    Box(Modifier.fillMaxSize()) {
        Header(vm)
        // ---- preview of whatever is highlighted
        Column(Modifier.padding(start = H_PAD.dp, top = 62.dp).width(560.dp).height(110.dp)) {
            val (c, p) = focus ?: (channels.firstOrNull() to null)
            if (c != null) {
                Text(
                    (c.name + (p?.let { "  ·  ${hhmm(it.start)} – ${hhmm(it.end)}" } ?: "")).uppercase(),
                    style = T.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(p?.title ?: c.name, style = T.Title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                val hint = when {
                    p == null -> "OK to watch"
                    p.start <= nowSec && p.end > nowSec -> "On now  ·  ${((p.end - nowSec) / 60)} min left  ·  OK to watch, hold OK for more"
                    p.start > nowSec -> "Starts in ${mins((p.start - nowSec) * 1000)}  ·  OK to record"
                    else -> "Earlier"
                }
                Text(hint, style = T.Meta, modifier = Modifier.padding(top = 6.dp))
                p?.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = T.Body, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp)) }
            }
        }
        // ---- group chips
        Row(Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = H_PAD.dp).width(330.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Find & add", { picking = true }, vm = vm, small = true)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(groups, key = { it.first }) { (id, name) -> Pill(name, { vm.guideGroup = id }, vm = vm, selected = id == group, small = true) }
            }
        }

        // ---- grid
        Column(Modifier.fillMaxSize().padding(start = H_PAD.dp, top = 178.dp)) {
            Row(Modifier.padding(start = 172.dp).height(22.dp)) {
                (0 until WINDOW_MIN / SLOT_MIN).forEach { i -> Text(hhmm(windowStart + i * SLOT_MIN * 60), style = T.Caption, modifier = Modifier.width(SLOT_W)) }
            }
            Box(Modifier.fillMaxSize()) {
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(channels, key = { _, c -> c.streamId }) { i, c ->
                        LaunchedEffect(c.streamId) { vm.loadEpg(c, 16) }
                        GuideRow(vm, c, vm.epg[c.streamId].orEmpty(), windowStart, windowEnd, nowSec,
                            first = if (i == 0) first else null,
                            onFocus = { p -> focus = c to p },
                            onOpen = { p ->
                                if (p == null || (p.start <= nowSec && p.end > nowSec)) vm.playChannel(c, channels)
                                else if (p.start > nowSec) menu = c to p
                            },
                            onMore = { p -> menu = c to p },
                            onEdge = { forward -> windowStart = (windowStart + if (forward) 3600 else -3600).coerceAtLeast(nowSec - nowSec % 1800 - 3600) },
                        )
                    }
                }
                // now line
                val nowX = ((nowSec - windowStart) / 60f) * (SLOT_W.value / SLOT_MIN)
                if (nowSec in windowStart until windowEnd) {
                    Box(Modifier.offset(x = 172.dp + nowX.dp).width(2.dp).fillMaxHeight().background(P.Red.copy(alpha = 0.85f)))
                    Box(Modifier.offset(x = 172.dp + nowX.dp - 3.dp, y = (-4).dp).size(8.dp).background(P.Red, CircleShape))
                }
            }
        }
        if (channels.isEmpty()) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            if (group == FAVOURITES_ID && vm.categories.isNotEmpty()) {
                Text("Make your own guide", style = T.Title)
                Text("Add just the channels you actually watch.", style = T.Meta, modifier = Modifier.padding(top = 6.dp))
                Pill("Find & add channels", { picking = true }, Modifier.padding(top = 14.dp), vm, primary = true, focusRequester = first)
            } else EyesLoader(56.dp)
        }
        if (picking) ChannelPicker(vm) { picking = false }

        menu?.let { (c, p) ->
            val live = p == null || (p.start <= nowSec && p.end > nowSec)
            OptionsSheet(vm, p?.title ?: c.name, (c.name + (p?.let { "  ·  ${hhmm(it.start)} – ${hhmm(it.end)}" } ?: "")), buildList<Pair<String, () -> Unit>> {
                if (live) add("Watch now" to { vm.playChannel(c, channels) })
                if (p != null && c.archiveDays > 0 && p.start < nowSec) add("↺  Watch from the start" to { vm.playChannel(c, channels); vm.watchFromStart(c, p) })
                if (p != null && p.end > nowSec) add((if (live) "Record this" else "Record") to { vm.recordProgramme(c, p) })
                if (p != null) add("Record the series" to { vm.recordSeries(c, p.title) })
                add((if (c.streamId in vm.favourites) "Remove from My channels" else "Add to My channels") to { vm.toggleFavourite(c) })
            }) { menu = null }
        }
    }
}

@Composable
private fun GuideRow(
    vm: AppViewModel, c: Channel, guide: List<Programme>, windowStart: Long, windowEnd: Long, nowSec: Long,
    first: FocusRequester?, onFocus: (Programme?) -> Unit, onOpen: (Programme?) -> Unit, onMore: (Programme?) -> Unit, onEdge: (Boolean) -> Unit,
) {
    val perMin = SLOT_W.value / SLOT_MIN
    val shown = guide.filter { it.end > windowStart && it.start < windowEnd }
    Row(Modifier.height(42.dp)) {
        Tile({ onOpen(null) }, Modifier.width(168.dp).fillMaxHeight(), vm, RoundedCornerShape(8.dp), scaleBy = 1.02f, ring = false,
            onFocused = { onFocus(null) }, onLongClick = { onMore(null) }) { f ->
            Row(Modifier.fillMaxSize().background(if (f) Color.White else P.Card).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(c.num.toString(), style = T.Small.copy(fontWeight = FontWeight.SemiBold, color = if (f) P.Ink.copy(alpha = 0.6f) else P.Faint), modifier = Modifier.width(24.dp))
                if (c.icon != null) AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(34.dp, 20.dp))
                Text(c.name, style = T.Item.copy(fontWeight = FontWeight.Bold, color = if (f) P.Ink else P.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.padding(start = 4.dp).fillMaxSize().clip(RoundedCornerShape(8.dp))) {
            if (shown.isEmpty()) {
                Tile({ onOpen(null) }, Modifier.fillMaxSize(), vm, RoundedCornerShape(8.dp), focusRequester = first, scaleBy = 1f, ring = false,
                    onFocused = { onFocus(null) }) { f ->
                    Box(Modifier.fillMaxSize().background(if (f) Color.White else P.Card).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                        Text(if (guide.isEmpty()) "Loading guide…" else "No information", style = T.Meta.copy(color = if (f) P.Ink else P.Faint))
                    }
                }
            }
            shown.forEachIndexed { i, p ->
                val s = maxOf(p.start, windowStart); val e = minOf(p.end, windowEnd)
                val x = ((s - windowStart) / 60f) * perMin
                val w = ((e - s) / 60f) * perMin
                val live = p.start <= nowSec && p.end > nowSec
                Tile(
                    { onOpen(p) },
                    Modifier.offset(x = (x + 2).dp).width((w - 4).coerceAtLeast(6f).dp).fillMaxHeight()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (ev.key.nativeKeyCode) {
                                AKey.KEYCODE_DPAD_RIGHT -> if (i == shown.lastIndex && p.end > windowEnd) { onEdge(true); true } else false
                                AKey.KEYCODE_DPAD_LEFT -> if (i == 0 && p.start < windowStart && windowStart > nowSec - 3600) { onEdge(false); true } else false
                                else -> false
                            }
                        },
                    vm, RoundedCornerShape(8.dp), focusRequester = if (i == 0 || (live && i == 0)) first else null, scaleBy = 1f, ring = false,
                    onFocused = { onFocus(p) }, onLongClick = { onMore(p) },
                ) { f ->
                    Box(Modifier.fillMaxSize().background(if (f) Color.White else if (live) P.CardHi else P.Card).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                        Text(p.title, style = T.Item.copy(fontWeight = if (live || f) FontWeight.SemiBold else FontWeight.Medium, color = if (f) P.Ink else if (live) P.Text else P.Sub),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (live && !f) ProgressBar(p.progress(nowSec), Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp), track = Color.Transparent)
                    }
                }
            }
        }
    }
}


/** Search every channel and tick the ones you want in My channels. */
@Composable
fun ChannelPicker(vm: AppViewModel, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { field.requestFocus() } }
    val all = vm.channels
    val shown = remember(q, all, vm.favourites) {
        val words = q.trim().lowercase().split(' ').filter { it.isNotBlank() }
        val match = if (words.isEmpty()) all else all.filter { c -> val n = c.name.lowercase(); words.all { n.contains(it) } }
        (match.filter { it.streamId in vm.favourites } + match.filter { it.streamId !in vm.favourites }).take(400)
    }
    TvDialog({ onClose() }) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(400.dp).padding(14.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xF71A1A21)).border(1.dp, P.Edge, RoundedCornerShape(18.dp)).padding(16.dp),
        ) {
            Text("My channels", style = T.Title.copy(fontSize = 17.sp))
            Text("${vm.favourites.size} picked  ·  OK adds or removes a channel", style = T.Small, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
            androidx.compose.material3.OutlinedTextField(
                q, { q = it }, singleLine = true, textStyle = T.Item.copy(fontSize = 14.sp),
                placeholder = { Text("Search channels", style = T.Meta) }, leadingIcon = { SearchIcon(P.Sub) },
                shape = RoundedCornerShape(50),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = P.Text, unfocusedTextColor = P.Text, focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.15f), cursorColor = Color.White,
                    focusedContainerColor = P.Glass, unfocusedContainerColor = P.Glass,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(field),
            )
            LazyColumn(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(shown, key = { it.streamId }) { c ->
                    val on = c.streamId in vm.favourites
                    Tile({ vm.toggleFavourite(c) }, Modifier.fillMaxWidth(), vm, RoundedCornerShape(10.dp), scaleBy = 1.02f, ring = false) { f ->
                        Row(Modifier.fillMaxWidth().background(if (f) Color.White else Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(40.dp, 24.dp).clip(RoundedCornerShape(5.dp)).background(P.Card), contentAlignment = Alignment.Center) {
                                if (c.icon != null) AsyncImage(model = c.icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(2.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = T.Item.copy(color = if (f) P.Ink else P.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(vm.categoryName(c.categoryId), style = T.Small.copy(color = if (f) P.Ink.copy(alpha = 0.55f) else P.Faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(if (on) "✓" else "+", style = T.Title.copy(fontSize = 16.sp, color = if (f) P.Ink else if (on) P.Red else P.Faint))
                        }
                    }
                }
            }
        }
    }
    }
}
