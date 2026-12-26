package ie.ogglebox.tv.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.Spotlight
import ie.ogglebox.tv.data.Channel
import ie.ogglebox.tv.data.Resume
import kotlinx.coroutines.delay

/** Home: a hero that describes whatever you're on, with rows underneath (Netflix / Apple TV style). */
@Composable
fun HomeScreen(vm: AppViewModel) {
    LaunchedEffect(vm.account) { vm.loadHomeExtras() }
    val cont = if (vm.showContinueRow) vm.continueWatching else emptyList()
    val done = vm.recordings.filter { it.status == "done" || it.status == "recording" }.sortedByDescending { it.start }
    val favs = vm.favouriteChannels
    val first = remember { FocusRequester() }
    LaunchedEffect(cont.isEmpty(), favs.isEmpty(), vm.homeSeries.isEmpty(), vm.categories.isEmpty()) { delay(250); runCatching { first.requestFocus() } }

    val fallback = cont.firstOrNull()?.let { r -> Spotlight(r.title, r.subtitle, r.image, r.progress, "Continue watching") }
        ?: vm.homeSeries.firstOrNull()?.let { s -> Spotlight(s.name, listOfNotNull(s.year, s.rating?.let { "★ $it" }).joinToString("  ·  "), s.backdrop ?: s.cover, null, vm.homeSeriesTitle, s.plot, s.backdrop != null) }
    val spot = vm.spotlight ?: fallback

    Box(Modifier.fillMaxSize()) {
        HeroArt(spot?.image, spot?.wide == true, Modifier.fillMaxWidth().height(330.dp))
        Header(vm)
        AnimatedContent(spot, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "hero",
            modifier = Modifier.padding(start = H_PAD.dp, top = 76.dp).width(400.dp)) { s ->
            if (s != null) Column {
                if (s.caption != null) Text(s.caption.uppercase(), style = T.Caption)
                Text(s.title, style = T.Display, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                if (s.meta.isNotBlank()) Text(s.meta, style = T.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                if (s.description != null) Text(s.description, style = T.Body, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
                if (s.progress != null) Row(Modifier.padding(top = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressBar(s.progress, Modifier.width(120.dp).height(3.dp))
                }
            }
        }

        LazyColumn(Modifier.fillMaxSize().padding(top = 248.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            var used = false
            fun fr(): FocusRequester? = if (!used) { used = true; first } else null

            if (cont.isNotEmpty()) {
                val f = fr()
                item(key = "cont") {
                    Shelf("Continue watching", "Hold OK for options") {
                        itemsIndexed(cont, key = { _, r -> r.key }) { i, r ->
                            ArtCard(vm, r.title, null, r.image, r.progress, { vm.playResume(r) },
                                focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(r.title, r.subtitle + "  ·  " + mins(r.durationMs - r.positionMs) + " left", r.image, r.progress, "Continue watching") },
                                onLongClick = { vm.options = r })
                        }
                    }
                }
            }
            if (vm.myList.isNotEmpty()) {
                val f = fr()
                item(key = "mylist") {
                    Shelf("My List") {
                        itemsIndexed(vm.myList, key = { _, x -> x.key }) { i, x ->
                            ArtCard(vm, x.name, null, x.image, null, { vm.openSaved(x) }, width = 96.dp, height = 144.dp,
                                focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(x.name, if (x.kind == "s") "Series" else "Film", x.image, null, "My List") })
                        }
                    }
                }
            }
            if (done.isNotEmpty()) {
                val f = fr()
                item(key = "recs") {
                    Shelf("Recordings") {
                        itemsIndexed(done, key = { _, r -> r.id }) { i, rec ->
                            ArtCard(vm, rec.title, null, null, null, { vm.playRecording(rec) }, badge = if (rec.status == "recording") "● REC" else null,
                                focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(rec.title, "${rec.channel}  ·  ${hhmm(rec.start)}", null, null, "Recording") })
                        }
                    }
                }
            }
            if (favs.isNotEmpty()) { val f = fr(); item(key = "favs") { ChannelShelf(vm, "My channels", favs, f) } }
            if (vm.homeSeries.isNotEmpty()) {
                val f = fr()
                item(key = "series") {
                    Shelf(vm.homeSeriesTitle) {
                        itemsIndexed(vm.homeSeries, key = { _, s -> s.seriesId }) { i, s ->
                            ArtCard(vm, s.name, null, s.cover, null, { vm.openSeries(s) }, width = 96.dp, height = 144.dp, focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(s.name, listOfNotNull(s.year, s.rating?.let { "★ $it" }).joinToString("  ·  "), s.backdrop ?: s.cover, null, "Series", s.plot, s.backdrop != null) })
                        }
                    }
                }
            }
            vm.categories.take(2).forEach { cat ->
                val f = fr()
                item(key = "cat" + cat.id) { ChannelShelf(vm, cat.name, vm.channelsIn(cat.id).take(30), f) }
            }
            if (vm.homeFilms.isNotEmpty()) {
                val f = fr()
                item(key = "films") {
                    Shelf(vm.homeFilmsTitle) {
                        itemsIndexed(vm.homeFilms, key = { _, m -> m.streamId }) { i, m ->
                            val r = vm.resumes.firstOrNull { it.key == "movie:${m.streamId}" }
                            ArtCard(vm, m.name, null, m.poster, r?.takeIf { !it.finished }?.progress, { vm.openFilm(m) }, width = 96.dp, height = 144.dp,
                                focusRequester = if (i == 0) f else null,
                                onFocused = { vm.spotlight = Spotlight(m.name, m.rating?.takeIf { it != "0" && it.isNotBlank() }?.let { "★ $it" } ?: "Film", m.poster, null, "Film") })
                        }
                    }
                }
            }
            vm.categories.drop(2).take(8).forEach { cat ->
                item(key = "cat" + cat.id) { ChannelShelf(vm, cat.name, vm.channelsIn(cat.id).take(30)) }
            }
            if (vm.categories.isEmpty()) item {
                Column(Modifier.padding(horizontal = H_PAD.dp, vertical = 20.dp)) {
                    if (vm.loading) EyesLoader(70.dp)
                    else {
                        Text("Nothing loaded yet", style = T.Title)
                        vm.error?.let { Text(it, style = T.Meta.copy(color = P.Red), modifier = Modifier.padding(top = 6.dp)) }
                        Pill("Try again", { vm.refresh() }, Modifier.padding(top = 12.dp), vm, primary = true, focusRequester = first)
                    }
                }
            }
        }
        vm.options?.let { r -> ResumeOptions(vm, r) }
    }
}

@Composable
fun Shelf(title: String, hint: String? = null, content: LazyListScope.() -> Unit) {
    Column(Modifier.padding(bottom = 14.dp)) {
        Row(Modifier.padding(start = H_PAD.dp, end = H_PAD.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(title)
            if (hint != null) Text(hint, style = T.Small)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = H_PAD.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun ChannelShelf(vm: AppViewModel, title: String, list: List<Channel>, first: FocusRequester? = null) {
    Shelf(title) {
        itemsIndexed(list, key = { _, c -> c.streamId }) { i, c ->
            val (now, next) = vm.nowNext(c)
            ChannelCard(
                vm, c.name, c.icon, now?.title, now?.progress(System.currentTimeMillis() / 1000), { vm.playChannel(c, list) },
                focusRequester = if (i == 0) first else null, quality = c.badge,
                onFocused = {
                    vm.loadEpg(c)
                    vm.spotlight = Spotlight(
                        now?.title ?: c.name,
                        listOfNotNull(now?.let { "${hhmm(it.start)} – ${hhmm(it.end)}" }, next?.let { "Next: ${it.title}" }).joinToString("  ·  ").ifBlank { "Live now" },
                        null, now?.progress(System.currentTimeMillis() / 1000), "Live  ·  ${c.name}", now?.description?.ifBlank { null },
                    )
                },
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
        add("Remove from Continue watching" to { vm.removeResume(r.key); vm.spotlight = null })
        add("Hide Continue watching" to { vm.changeShowContinue(false); vm.spotlight = null; vm.toast = "Hidden. You can bring it back in Settings." })
    }
    OptionsSheet(vm, r.title, r.subtitle, items) { vm.options = null }
}
