package ie.ogglebox.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Spotlight
import ie.ogglebox.tv.data.Channel
import ie.ogglebox.tv.data.Resume
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(vm: AppViewModel) {
    val cont = if (vm.showContinueRow) vm.continueWatching else emptyList()
    val done = vm.recordings.filter { it.status == "done" || it.status == "recording" }.sortedByDescending { it.start }
    val favs = vm.favouriteChannels
    val recents = vm.recentChannelList.filter { it.streamId !in vm.favourites }
    val first = remember { FocusRequester() }
    LaunchedEffect(cont.isEmpty(), done.isEmpty(), favs.isEmpty(), vm.categories.isEmpty()) { delay(200); runCatching { first.requestFocus() } }

    val spot = vm.spotlight ?: cont.firstOrNull()?.let { Spotlight(it.title, it.subtitle, it.image, it.progress) }
        ?: (favs + recents + vm.channels).firstOrNull()?.let { Spotlight(it.name, "Live TV", it.icon) }

    Box(Modifier.fillMaxSize()) {
        Backdrop(spot?.image, Modifier.fillMaxWidth().height(380.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 48.dp)) {
            item { Header(vm) }
            item { SpotlightBlock(vm, spot) }
            var firstUsed = false
            fun fr(): FocusRequester? = if (!firstUsed) { firstUsed = true; first } else null

            if (cont.isNotEmpty()) {
                val f = fr()
                item(key = "cont") {
                    Shelf("Carry on watching", hint = "Hold OK for options") {
                        itemsIndexed(cont, key = { _, r -> r.key }) { i, r ->
                            ArtCard(
                                vm, r.title, "${r.subtitle} · ${mins(r.durationMs - r.positionMs)} left", r.image, r.progress,
                                { vm.playResume(r) }, focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(r.title, r.subtitle, r.image, r.progress) },
                                onLongClick = { vm.options = r },
                            )
                        }
                    }
                }
            }
            if (done.isNotEmpty()) {
                val f = fr()
                item(key = "recs") {
                    Shelf("Recordings") {
                        itemsIndexed(done, key = { _, r -> r.id }) { i, rec ->
                            ArtCard(vm, rec.title, if (rec.status == "recording") "Recording now · ${rec.channel}" else "${rec.channel} · ${hhmm(rec.start)}",
                                null, null, { vm.playRecording(rec) }, badge = if (rec.status == "recording") "● REC" else null,
                                focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(rec.title, "Recorded on ${rec.channel}", null) })
                        }
                    }
                }
            }
            if (favs.isNotEmpty()) { val f = fr(); item(key = "favs") { ChannelShelf(vm, "Your channels", favs, f) } }
            if (recents.isNotEmpty()) { val f = fr(); item(key = "recent") { ChannelShelf(vm, "Watched lately", recents, f) } }
            vm.categories.take(12).forEach { cat ->
                val f = fr()
                item(key = "cat" + cat.id) { ChannelShelf(vm, cat.name, vm.channelsIn(cat.id).take(30), f) }
            }
            if (vm.categories.isEmpty()) item {
                Column(Modifier.padding(40.dp), horizontalAlignment = Alignment.Start) {
                    if (vm.loading) EyesLoader(90.dp)
                    else {
                        Text("Nothing loaded yet", color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        vm.error?.let { Text(it, color = P.Red, fontFamily = P.Sans, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
                        Pill("Try again", { vm.refresh() }, Modifier.padding(top = 14.dp), vm, primary = true, focusRequester = first)
                    }
                }
            }
        }
        vm.options?.let { r -> ResumeOptions(vm, r) }
    }
}

@Composable
private fun SpotlightBlock(vm: AppViewModel, spot: Spotlight?) {
    Column(Modifier.padding(start = 40.dp, end = 40.dp, top = 36.dp, bottom = 8.dp).height(150.dp).width(560.dp), verticalArrangement = Arrangement.Bottom) {
        if (spot != null) {
            Text(spot.title, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, letterSpacing = (-0.5).sp)
            Text(spot.meta, color = P.Sub, fontFamily = P.Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            if (spot.progress != null) ProgressBar(spot.progress, Modifier.padding(top = 12.dp).width(220.dp).height(4.dp), color = P.Red)
        }
    }
}

@Composable
fun Shelf(title: String, hint: String? = null, content: LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = 22.dp)) {
        Row(Modifier.padding(start = 40.dp, end = 40.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(title)
            if (hint != null) Text(hint, color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 40.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), content = content)
    }
}

@Composable
fun ChannelShelf(vm: AppViewModel, title: String, list: List<Channel>, first: FocusRequester? = null) {
    Shelf(title) {
        itemsIndexed(list, key = { _, c -> c.streamId }) { i, c ->
            val (now, _) = vm.nowNext(c)
            ArtCard(
                vm, c.name, now?.title ?: "Live", c.icon, now?.progress(System.currentTimeMillis() / 1000),
                { vm.playChannel(c, list) }, width = 170.dp, height = 96.dp, fit = ContentScale.Fit,
                focusRequester = if (i == 0) first else null,
                onFocused = { vm.loadEpg(c); vm.spotlight = Spotlight(now?.title ?: c.name, "${c.name} · Live", c.icon) },
            )
        }
    }
}

@Composable
private fun ResumeOptions(vm: AppViewModel, r: Resume) {
    val items = buildList<Pair<String, () -> Unit>> {
        add("Resume" to { vm.playResume(r) })
        add("Start from the beginning" to { vm.playResume(r.copy(positionMs = 0)) })
        if (r.kind == "episode") add("All episodes" to { r.ref.split('|').firstOrNull()?.toIntOrNull()?.let { vm.openSeriesById(it, r.title, r.image) } })
        add("Remove from Carry on watching" to { vm.removeResume(r.key); vm.spotlight = null })
        add("Hide Carry on watching" to { vm.changeShowContinue(false); vm.spotlight = null; vm.toast = "Hidden. Turn it back on in Settings." })
    }
    OptionsSheet(vm, r.title, r.subtitle, items) { vm.options = null }
}
