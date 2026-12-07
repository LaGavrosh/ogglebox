package ie.ogglebox.tv.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.ALL_ID
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.FAVOURITES_ID
import ie.ogglebox.tv.data.Category
import kotlinx.coroutines.delay

/** Left-hand list of groups. Landing on one shows it. */
@Composable
fun CategoryList(vm: AppViewModel, entries: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    LazyColumn(
        Modifier.width(210.dp).fillMaxHeight(),
        contentPadding = PaddingValues(start = 44.dp, end = 10.dp, top = 6.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items(entries, key = { it.first }) { (id, name) ->
            val sel = id == selected
            Tile({ onSelect(id) }, Modifier.fillMaxWidth(), vm, scaleBy = 1.02f, onFocused = { onSelect(id) }) { focused ->
                Text(
                    name.uppercase(), color = if (focused || sel) P.Ink else P.Muted, fontFamily = P.Display, fontSize = 10.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                        .background(if (focused) P.Yellow else if (sel) P.Paper else Color.Transparent)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
fun LiveScreen(vm: AppViewModel) {
    val cats = buildList {
        add(ALL_ID to "All channels")
        if (vm.favourites.isNotEmpty()) add(FAVOURITES_ID to "Favourites")
        vm.categories.forEach { add(it.id to it.name) }
    }
    val list = vm.channelsIn(vm.browseCategory)
    Column(Modifier.fillMaxSize().background(P.Bg)) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 18.dp)) {
            CategoryList(vm, cats, vm.browseCategory) { vm.browseCategory = it }
            Column(Modifier.fillMaxSize()) {
                Text("${vm.categoryName(vm.browseCategory)} · ${list.size}".uppercase(), color = P.Yellow, fontFamily = P.Display, fontSize = 22.sp,
                    style = TextStyle(shadow = Shadow(P.Pink, Offset(4f, 4f), 0f)), modifier = Modifier.padding(start = 12.dp, bottom = 10.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(start = 12.dp, end = 44.dp, top = 6.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(list, key = { it.streamId }) { c ->
                        val (now, _) = vm.nowNext(c)
                        PrintCard(vm, c.name, (if (c.streamId in vm.favourites) "★ " else "") + "Live · ${c.num}", now?.title ?: " ", c.icon, c.name,
                            now?.progress(System.currentTimeMillis() / 1000), { vm.playChannel(c, list) }, width = 160.dp, height = 90.dp,
                            onFocused = { vm.loadEpg(c) })
                    }
                }
            }
        }
    }
}

@Composable
fun FilmsScreen(vm: AppViewModel) {
    val cats = vm.vodCategories.map { it.id to it.name }
    val id = vm.filmCategory
    val list = id?.let { vm.movies[it] }
    Column(Modifier.fillMaxSize().background(P.Bg)) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 18.dp)) {
            CategoryList(vm, cats, id) { vm.selectFilmCategory(it) }
            PosterGrid(
                vm, title = vm.vodCategories.firstOrNull { it.id == id }?.name ?: "Films",
                loading = list == null,
                posters = list.orEmpty().map { m ->
                    val r = vm.resumes.firstOrNull { it.key == "movie:${m.streamId}" }
                    Poster(m.name, m.poster, "movie:${m.streamId}", m.rating?.let { "★ $it" }, r?.takeIf { !it.finished }?.progress) { vm.playMovie(m) }
                },
            )
        }
    }
}

@Composable
fun SeriesScreen(vm: AppViewModel) {
    val cats = vm.seriesCategories.map { it.id to it.name }
    val id = vm.seriesCategory
    val list = id?.let { vm.seriesLists[it] }
    Column(Modifier.fillMaxSize().background(P.Bg)) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 18.dp)) {
            CategoryList(vm, cats, id) { vm.selectSeriesCategory(it) }
            PosterGrid(
                vm, title = vm.seriesCategories.firstOrNull { it.id == id }?.name ?: "Series",
                loading = list == null,
                posters = list.orEmpty().map { s -> Poster(s.name, s.cover, "series:${s.seriesId}", null, null) { vm.openSeries(s) } },
            )
        }
    }
}

data class Poster(val title: String, val image: String?, val key: String, val tag: String?, val progress: Float?, val onClick: () -> Unit)

@Composable
fun PosterGrid(vm: AppViewModel, title: String, loading: Boolean, posters: List<Poster>) {
    Column(Modifier.fillMaxSize()) {
        Text(title.uppercase(), color = P.Yellow, fontFamily = P.Display, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(P.Pink, Offset(4f, 4f), 0f)), modifier = Modifier.padding(start = 12.dp, bottom = 10.dp))
        if (loading) Text("Loading…", color = P.Muted, modifier = Modifier.padding(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            contentPadding = PaddingValues(start = 12.dp, end = 44.dp, top = 6.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(posters, key = { it.key }) { p ->
                val light = P.print(p.key).second
                Column {
                    Tile(p.onClick, Modifier.fillMaxWidth().height(160.dp), vm) {
                        Box(Modifier.fillMaxSize().border(2.dp, P.Ink)) {
                            PrintedArt(p.image, p.key, Modifier.fillMaxSize())
                            if (p.image == null) Text(p.title.uppercase(), color = light, fontFamily = P.Display, fontSize = 14.sp, lineHeight = 14.sp,
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
                            if (p.tag != null) Text(p.tag, color = light, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(6.dp).background(P.Ink).padding(horizontal = 4.dp, vertical = 2.dp))
                            if (p.progress != null) ProgressBar(p.progress, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp), color = light)
                        }
                    }
                    Text(p.title, color = P.Paper, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
fun SeriesDetailScreen(vm: AppViewModel) {
    val info = vm.seriesInfo ?: return
    val seasons = info.seasons.keys.toList()
    var season by remember(info.series.seriesId) { mutableIntStateOf(0) }
    LaunchedEffect(seasons) {
        // Open on the season you were part-way through.
        val last = vm.resumes.firstOrNull { it.kind == "episode" && it.ref.startsWith("${info.series.seriesId}|") }
        val s = last?.ref?.split('|')?.getOrNull(3)?.toIntOrNull()
        season = s ?: seasons.firstOrNull() ?: 0
    }
    val first = remember { FocusRequester() }
    val eps = info.seasons[season].orEmpty()
    val upNext = eps.firstOrNull { ep -> vm.resumes.none { it.key == "ep:${ep.id}" && it.finished } } ?: eps.firstOrNull()
    val (dark, light) = P.print("series:${info.series.seriesId}")
    LaunchedEffect(eps.size) { delay(200); runCatching { first.requestFocus() } }

    Column(Modifier.fillMaxSize().background(P.Bg)) {
        Header(vm)
        Row(Modifier.fillMaxWidth().padding(start = 44.dp, end = 44.dp, top = 24.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Box(Modifier.width(150.dp).height(220.dp).border(3.dp, P.Paper)) { PrintedArt(info.series.cover, "series:${info.series.seriesId}", Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f)) {
                Text(info.series.name.uppercase(), color = P.Yellow, fontFamily = P.Display, fontSize = 40.sp, lineHeight = 40.sp, maxLines = 2,
                    style = TextStyle(shadow = Shadow(P.Pink, Offset(6f, 6f), 0f)))
                info.series.plot?.let { Text(it, color = P.Muted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp)) }
                if (seasons.isEmpty()) Text("Loading episodes…", color = P.Muted, modifier = Modifier.padding(top = 14.dp))
                LazyRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(seasons) { s ->
                        Tile({ season = s }, vm = vm, onFocused = { season = s }) { focused ->
                            Text("SEASON $s", color = if (focused || s == season) P.Ink else P.Muted, fontFamily = P.Display, fontSize = 11.sp,
                                modifier = Modifier.background(if (focused) P.Yellow else if (s == season) P.Paper else Color.Transparent).padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 44.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(eps, key = { it.id }) { e ->
                val r = vm.resumes.firstOrNull { it.key == "ep:${e.id}" }
                val meta = when {
                    r == null -> e.durationSecs?.let { "${it / 60} min" } ?: " "
                    r.finished -> "Watched"
                    else -> "${mins(r.durationMs - r.positionMs)} left"
                }
                PrintCard(vm, e.title.ifBlank { "Episode ${e.number}" }, "E${e.number}", meta, e.image ?: info.series.cover, "ep:${e.id}",
                    r?.progress, { vm.playEpisode(info, e) }, width = 190.dp, height = 107.dp,
                    focusRequester = if (e.id == upNext?.id) first else null)
            }
        }
        Text("Tip: episodes carry on automatically, and you'll always resume where you stopped.", color = P.Dim, fontSize = 11.sp, modifier = Modifier.padding(start = 44.dp))
    }
}
