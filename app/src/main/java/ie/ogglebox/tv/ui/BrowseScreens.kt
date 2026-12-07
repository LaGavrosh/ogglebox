package ie.ogglebox.tv.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.ALL_ID
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.FAVOURITES_ID
import kotlinx.coroutines.delay

/** Left-hand list of groups: rounded glass highlight, landing on one shows it. */
@Composable
fun CategoryList(vm: AppViewModel, entries: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    LazyColumn(
        Modifier.width(230.dp).fillMaxHeight(),
        contentPadding = PaddingValues(start = 32.dp, end = 10.dp, top = 4.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(entries, key = { it.first }) { (id, name) ->
            val sel = id == selected
            Tile({ onSelect(id) }, Modifier.fillMaxWidth(), vm, RoundedCornerShape(12.dp), scaleBy = 1.02f, ring = false, onFocused = { onSelect(id) }) { focused ->
                Text(
                    name, fontFamily = P.Sans, fontWeight = if (focused || sel) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
                    color = if (focused || sel) P.Text else P.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                        .then(if (focused) Modifier.glass(true, RoundedCornerShape(12.dp)) else if (sel) Modifier.glass(false, RoundedCornerShape(12.dp)) else Modifier)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
fun PageTitle(text: String, count: Int? = null, modifier: Modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier) {
        Text(text, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text("$count", color = P.Faint, fontFamily = P.Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.padding(bottom = 3.dp))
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
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 22.dp)) {
            CategoryList(vm, cats, vm.browseCategory) { vm.browseCategory = it }
            Column(Modifier.fillMaxSize()) {
                PageTitle(vm.categoryName(vm.browseCategory), list.size)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(start = 12.dp, end = 40.dp, top = 6.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(list, key = { it.streamId }) { c ->
                        val (now, _) = vm.nowNext(c)
                        ArtCard(vm, (if (c.streamId in vm.favourites) "★ " else "") + c.name, now?.title ?: "Channel ${c.num}", c.icon,
                            now?.progress(System.currentTimeMillis() / 1000), { vm.playChannel(c, list) },
                            width = 156.dp, height = 88.dp, fit = ContentScale.Fit, onFocused = { vm.loadEpg(c) })
                    }
                }
            }
        }
    }
}

@Composable
fun FilmsScreen(vm: AppViewModel) {
    val id = vm.filmCategory
    val list = id?.let { vm.movies[it] }
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 22.dp)) {
            CategoryList(vm, vm.vodCategories.map { it.id to it.name }, id) { vm.selectFilmCategory(it) }
            PosterGrid(vm, vm.vodCategories.firstOrNull { it.id == id }?.name ?: "Films", list == null,
                list.orEmpty().map { m ->
                    val r = vm.resumes.firstOrNull { it.key == "movie:${m.streamId}" }
                    Poster(m.name, m.poster, "movie:${m.streamId}", m.rating?.takeIf { it != "0" && it.isNotBlank() }?.let { "★ $it" }, r?.takeIf { !it.finished }?.progress) { vm.playMovie(m) }
                })
        }
    }
}

@Composable
fun SeriesScreen(vm: AppViewModel) {
    val id = vm.seriesCategory
    val list = id?.let { vm.seriesLists[it] }
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 22.dp)) {
            CategoryList(vm, vm.seriesCategories.map { it.id to it.name }, id) { vm.selectSeriesCategory(it) }
            PosterGrid(vm, vm.seriesCategories.firstOrNull { it.id == id }?.name ?: "Series", list == null,
                list.orEmpty().map { s -> Poster(s.name, s.cover, "series:${s.seriesId}", null, null) { vm.openSeries(s) } })
        }
    }
}

data class Poster(val title: String, val image: String?, val key: String, val tag: String?, val progress: Float?, val onClick: () -> Unit)

@Composable
fun PosterGrid(vm: AppViewModel, title: String, loading: Boolean, posters: List<Poster>) {
    Column(Modifier.fillMaxSize()) {
        PageTitle(title, if (loading) null else posters.size)
        if (loading) Box(Modifier.padding(start = 12.dp, top = 20.dp)) { EyesLoader(80.dp) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            contentPadding = PaddingValues(start = 12.dp, end = 40.dp, top = 6.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(posters, key = { it.key }) { p ->
                ArtCard(vm, p.title, p.tag, p.image, p.progress, p.onClick, width = 104.dp, height = 156.dp)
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
        val last = vm.resumes.firstOrNull { it.kind == "episode" && it.ref.startsWith("${info.series.seriesId}|") }
        season = last?.ref?.split('|')?.getOrNull(3)?.toIntOrNull()?.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 0
    }
    val first = remember { FocusRequester() }
    val eps = info.seasons[season].orEmpty()
    val upNext = eps.firstOrNull { ep -> vm.resumes.none { it.key == "ep:${ep.id}" && it.finished } } ?: eps.firstOrNull()
    LaunchedEffect(eps.size, season) { delay(200); runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize()) {
        Backdrop(info.series.cover, Modifier.fillMaxWidth().height(420.dp))
        Column(Modifier.fillMaxSize()) {
            Header(vm)
            Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 30.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Box(Modifier.width(130.dp).height(195.dp).glass(false, RoundedCornerShape(16.dp))) { Art(info.series.cover, info.series.name, Modifier.fillMaxSize()) }
                Column(Modifier.weight(1f)) {
                    Text(info.series.name, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 38.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    info.series.plot?.let { Text(it, color = P.Sub, fontFamily = P.Sans, fontSize = 13.sp, lineHeight = 19.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp).width(560.dp)) }
                    if (seasons.isEmpty()) Box(Modifier.padding(top = 16.dp)) { EyesLoader(70.dp) }
                    LazyRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(seasons) { s -> Pill("Season $s", { season = s }, vm = vm, selected = s == season, small = true) }
                    }
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 40.dp, vertical = 22.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                itemsIndexed(eps, key = { _, e -> e.id }) { _, e ->
                    val r = vm.resumes.firstOrNull { it.key == "ep:${e.id}" }
                    val meta = when {
                        r == null -> "Episode ${e.number}" + (e.durationSecs?.let { " · ${it / 60} min" } ?: "")
                        r.finished -> "Episode ${e.number} · Watched"
                        else -> "Episode ${e.number} · ${mins(r.durationMs - r.positionMs)} left"
                    }
                    ArtCard(vm, e.title.ifBlank { "Episode ${e.number}" }, meta, e.image ?: info.series.cover, r?.takeIf { !it.finished }?.progress,
                        { vm.playEpisode(info, e) }, width = 210.dp, height = 118.dp,
                        focusRequester = if (e.id == upNext?.id) first else null)
                }
            }
        }
    }
}
