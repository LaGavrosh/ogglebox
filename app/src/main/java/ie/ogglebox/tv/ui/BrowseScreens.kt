package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ie.ogglebox.tv.ALL_ID
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.FAVOURITES_ID
import ie.ogglebox.tv.data.Ratings
import ie.ogglebox.tv.data.Episode
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Groups down the left. The current one is white; landing on one shows it. */
@Composable
fun CategoryList(vm: AppViewModel, entries: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    LazyColumn(
        Modifier.width(196.dp).fillMaxHeight(),
        contentPadding = PaddingValues(start = H_PAD.dp - 10.dp, end = 8.dp, top = 2.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(entries, key = { it.first }) { (id, name) ->
            val sel = id == selected
            Tile({ onSelect(id) }, Modifier.fillMaxWidth(), vm, RoundedCornerShape(8.dp), scaleBy = 1.02f, ring = false, onFocused = { onSelect(id) }) { f ->
                Text(
                    name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = T.Item.copy(fontWeight = if (f || sel) FontWeight.SemiBold else FontWeight.Medium, color = when { f -> P.Ink; sel -> P.Text; else -> P.Text.copy(alpha = 0.6f) }),
                    modifier = Modifier.fillMaxWidth().background(if (f) Color.White else if (sel) P.Glass else Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
fun PageTitle(text: String, count: Int? = null, modifier: Modifier = Modifier.padding(start = 10.dp, bottom = 10.dp)) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        Text(text, style = T.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Text("$count", style = T.Meta.copy(color = P.Faint), modifier = Modifier.padding(bottom = 3.dp))
    }
}

@Composable
fun LiveScreen(vm: AppViewModel) {
    val cats = buildList {
        add(ALL_ID to "All channels")
        if (vm.favourites.isNotEmpty()) add(FAVOURITES_ID to "My channels")
        vm.categories.forEach { add(it.id to it.name) }
    }
    val list = vm.channelsIn(vm.browseCategory)
    var options by remember { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 14.dp)) {
            CategoryList(vm, cats, vm.browseCategory) { vm.browseCategory = it }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(end = H_PAD.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    PageTitle(vm.categoryName(vm.browseCategory), list.size)
                    Pill("Multiview", { vm.openMultiview() }, vm = vm, small = true)
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    contentPadding = PaddingValues(start = 10.dp, end = H_PAD.dp, top = 6.dp, bottom = 40.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(list, key = { it.streamId }) { c ->
                        val (now, _) = vm.nowNext(c)
                        ChannelCard(vm, c.name, c.icon, (if (c.streamId in vm.favourites) "★ " else "") + (now?.title ?: c.name),
                            now?.progress(System.currentTimeMillis() / 1000), { vm.playChannel(c, list) }, width = 124.dp,
                            onFocused = { vm.loadEpg(c) }, onLongClick = { options = c.streamId }, quality = c.badge)
                    }
                }
            }
        }
    }
    vm.channel(options)?.let { c ->
        OptionsSheet(vm, c.name, "Channel ${c.num}", buildList<Pair<String, () -> Unit>> {
            add("Watch" to { vm.playChannel(c, list) })
            if (c.archiveDays > 0) vm.nowNext(c).first?.let { now -> add("↺  Watch \"${now.title}\" from the start" to { vm.playChannel(c, list); vm.watchFromStart(c, now) }) }
            vm.versionsOf(c).filter { it.streamId != c.streamId }.forEach { v -> add("Watch ${v.quality ?: "other"} version (${v.num})" to { vm.playChannel(v, list) }) }
            add((if (c.streamId in vm.favourites) "Remove from My channels" else "Add to My channels") to { vm.toggleFavourite(c) })
            add("Record what's on" to { vm.recordNow(c) })
            add("Open in Multiview" to { vm.openMultiview(c) })
        }) { options = -1 }
    }
}

@Composable
fun FilmsScreen(vm: AppViewModel) {
    val id = vm.filmCategory ?: ie.ogglebox.tv.DISCOVER_ID
    val entries = listOf(ie.ogglebox.tv.DISCOVER_ID to "Discover", ie.ogglebox.tv.ALL_ID to "All films") + vm.vodCategories.map { it.id to it.name }
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 14.dp)) {
            CategoryList(vm, entries, id) { c -> if (c == ie.ogglebox.tv.DISCOVER_ID) vm.filmCategory = c else vm.selectFilmCategory(c) }
            if (id == ie.ogglebox.tv.DISCOVER_ID) DiscoverFilms(vm)
            else {
                if (id == ie.ogglebox.tv.ALL_ID) LaunchedEffect(Unit) { vm.loadLibrary() }
                val raw = if (id == ie.ogglebox.tv.ALL_ID) null else vm.movies[id]
                val tick = vm.enriched
                val groups = remember(id, raw, vm.library, vm.filmSort, vm.filmFilter, tick) {
                    val base = if (id == ie.ogglebox.tv.ALL_ID) vm.library.takeIf { it.isNotEmpty() } else raw?.let { ie.ogglebox.tv.data.Library.group(it) }
                    base?.let { vm.sortedGroups(if (vm.filmFilter.active) vm.filtered(it) else it) }
                }
                var filtering by remember { mutableStateOf(false) }
                val title = (if (id == ie.ogglebox.tv.ALL_ID) "All films" else vm.vodCategories.firstOrNull { it.id == id }?.name ?: "Films") +
                    (if (vm.filmFilter.active) "  ·  " + vm.filmFilter.label() else "")
                PosterGrid(vm, title, groups == null,
                    groups.orEmpty().map { g ->
                        val r = g.versions.firstNotNullOfOrNull { v -> vm.resumes.firstOrNull { it.key == "movie:${v.streamId}" } }
                        val meta = when (vm.filmSort) { 1 -> vm.scoreOf(g).takeIf { it > 0 }?.let { "★ " + "%.1f".format(it) } ?: g.year; else -> g.year }
                        Poster(g.title, g.poster, "film:${g.key}", meta, r?.takeIf { !it.finished }?.progress) { vm.openGroup(g) }
                    }, sort = vm.filmSort, onSort = { vm.changeFilmSort(it) },
                    extra = { Pill(if (vm.filmFilter.active) "Filter · on" else "Filter", { filtering = true }, vm = vm, small = true, selected = vm.filmFilter.active) })
                if (filtering) FilterSheet(vm) { filtering = false }
            }
        }
    }
}

@Composable
fun SeriesScreen(vm: AppViewModel) {
    val id = vm.seriesCategory
    val list = id?.let { vm.seriesLists[it] }
    Column(Modifier.fillMaxSize()) {
        Header(vm)
        Row(Modifier.fillMaxSize().padding(top = 14.dp)) {
            CategoryList(vm, listOf(ie.ogglebox.tv.ALL_ID to "All series") + vm.seriesCategories.map { it.id to it.name }, id) { vm.selectSeriesCategory(it) }
            val sorted = remember(list, vm.seriesSort) { list?.let { vm.sortedSeries(it) } }
            PosterGrid(vm, if (id == ie.ogglebox.tv.ALL_ID) "All series" else vm.seriesCategories.firstOrNull { it.id == id }?.name ?: "Series", list == null,
                sorted.orEmpty().map { s ->
                    val meta = if (vm.seriesSort == 1) s.rating?.let { "★ $it" } ?: s.year else s.year
                    Poster(s.name, s.cover, "series:${s.seriesId}", meta, null) { vm.openSeries(s) }
                }, sort = vm.seriesSort, onSort = { vm.changeSeriesSort(it) })
        }
    }
}

data class Poster(val title: String, val image: String?, val key: String, val tag: String?, val progress: Float?, val onClick: () -> Unit)

@Composable
fun PosterGrid(vm: AppViewModel, title: String, loading: Boolean, posters: List<Poster>, sort: Int = -1, onSort: (Int) -> Unit = {}, extra: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxSize()) {
        PageTitle(title, if (loading) null else posters.size)
        if (sort >= 0) Row(Modifier.padding(start = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Recently added", "Top rated", "Newest", "A–Z").forEachIndexed { i, label ->
                Pill(label, { onSort(i) }, vm = vm, selected = sort == i, small = true)
            }
            extra?.invoke()
        }
        if (loading) Box(Modifier.padding(start = 10.dp, top = 16.dp)) { EyesLoader(64.dp) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            contentPadding = PaddingValues(start = 10.dp, end = H_PAD.dp, top = 6.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(posters, key = { it.key }) { p ->
                ArtCard(vm, p.title, p.title, p.image, p.progress, p.onClick, width = 92.dp, height = 138.dp)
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
    var focusedEp by remember(info.series.seriesId) { mutableStateOf<Episode?>(null) }
    val eps = info.seasons[season].orEmpty()
    val upNext = eps.firstOrNull { ep -> vm.resumes.none { it.key == "ep:${ep.id}" && it.finished } } ?: eps.firstOrNull()
    LaunchedEffect(eps.size, season) { delay(200); runCatching { first.requestFocus() } }

    Box(Modifier.fillMaxSize()) {
        HeroArt(info.series.backdrop ?: info.series.cover, info.series.backdrop != null, Modifier.fillMaxWidth().height(360.dp))
        Header(vm)
        Column(Modifier.fillMaxSize().padding(top = 70.dp)) {
            Column(Modifier.padding(horizontal = H_PAD.dp).width(440.dp)) {
                Text("SERIES" + (info.series.year?.let { "  ·  $it" } ?: "") + "  ·  ${seasons.size} season${if (seasons.size == 1) "" else "s"}", style = T.Caption)
                Text(info.series.name, style = T.Display, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                ScoresRow(vm, info.series.name, info.series.year, series = true, Modifier.padding(top = 10.dp))
                info.series.plot?.let { Text(it, style = T.Body, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)) }
                    ?: if (seasons.isNotEmpty()) Text("No description from your provider for this one.", style = T.Small, modifier = Modifier.padding(top = 8.dp)) else Unit
                val ctx = androidx.compose.ui.platform.LocalContext.current
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    upNext?.let { e ->
                        val r = vm.resumes.firstOrNull { it.key == "ep:${e.id}" }
                        Pill(if (r != null && !r.finished) "▶  Resume S${e.season} E${e.number}" else "▶  Play S${e.season} E${e.number}", { vm.playEpisode(info, e) }, vm = vm, primary = true)
                    }
                    info.series.trailer?.let { t -> Pill("Trailer", { vm.playTrailer(ctx, t) }, vm = vm) }
                    val saved = ie.ogglebox.tv.data.Saved("s", info.series.seriesId, info.series.name, info.series.cover, null, info.series.categoryId)
                    Pill(if (vm.inMyList(saved.key)) "✓  My List" else "+  My List", { vm.toggleMyList(saved) }, vm = vm)
                }
            }
            if (seasons.isEmpty()) Box(Modifier.padding(start = H_PAD.dp, top = 16.dp)) { EyesLoader(56.dp) }
            LazyRow(Modifier.padding(top = 18.dp), contentPadding = PaddingValues(horizontal = H_PAD.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(seasons) { s -> Pill("Season $s", { season = s }, vm = vm, selected = s == season, small = true) }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = H_PAD.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(eps, key = { _, e -> e.id }) { _, e ->
                    val r = vm.resumes.firstOrNull { it.key == "ep:${e.id}" }
                    val meta = when {
                        r == null -> "E${e.number}  ·  " + e.title.ifBlank { "Episode ${e.number}" }
                        r.finished -> "E${e.number}  ·  Watched"
                        else -> "E${e.number}  ·  ${mins(r.durationMs - r.positionMs)} left"
                    }
                    ArtCard(vm, e.title.ifBlank { "Episode ${e.number}" }, meta, e.image ?: info.series.backdrop ?: info.series.cover, r?.takeIf { !it.finished }?.progress,
                        { vm.playEpisode(info, e) }, width = 168.dp, height = 94.dp,
                        focusRequester = if (e.id == upNext?.id) first else null, onFocused = { focusedEp = e })
                }
            }
            focusedEp?.takeIf { it.season == season }?.let { e ->
                Column(Modifier.padding(horizontal = H_PAD.dp).width(620.dp)) {
                    Text("S${e.season} E${e.number}  ·  " + e.title.ifBlank { "Episode ${e.number}" } + (e.durationSecs?.let { "  ·  ${it / 60} min" } ?: ""), style = T.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    e.plot?.let { Text(it, style = T.Small, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)) }
                }
            }
        }
    }
}


/** IMDb, Rotten Tomatoes and Metacritic scores, when the viewer has added an OMDb key. */
@Composable
fun ScoresRow(vm: AppViewModel, name: String, year: String?, series: Boolean, modifier: Modifier = Modifier) {
    LaunchedEffect(name, year, vm.omdbKey) { vm.loadScores(name, year, series) }
    val s = vm.scoresFor(name, year, series) ?: return
    if (s.empty) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        s.imdb?.let { Score("IMDb", it, Color(0xFFF5C518), Color(0xFF111111)) }
        s.rotten?.let { v ->
            val fresh = (v.removeSuffix("%").toIntOrNull() ?: 0) >= 60
            Score("Rotten Tomatoes", v, if (fresh) Color(0xFFFA320A) else Color(0xFF0AC855), Color.White)
        }
        s.meta?.let { Score("Metacritic", it, Color(0xFF2B2B2B), Color.White) }
    }
}

@Composable
private fun Score(tag: String, value: String, bg: Color, fg: Color, label: String = tag) {
    Row(Modifier.background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)).padding(end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tag, color = fg, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 9.sp,
            modifier = Modifier.background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 4.dp))
        Text(value, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(start = 7.dp))
    }
}

/** A film's page: big artwork, scores, plot, Play / Resume and Trailer. */
@Composable
fun FilmDetailScreen(vm: AppViewModel) {
    val m = vm.film ?: return
    val info = vm.filmInfo
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val r = vm.resumes.firstOrNull { it.key == "movie:${m.streamId}" }
    val first = remember { FocusRequester() }
    LaunchedEffect(m.streamId) { delay(200); runCatching { first.requestFocus() } }
    val year = info?.year ?: Ratings.clean(m.name).second
    Box(Modifier.fillMaxSize()) {
        HeroArt(info?.backdrop ?: m.poster, info?.backdrop != null, Modifier.fillMaxWidth().height(400.dp))
        Header(vm)
        Column(Modifier.padding(start = H_PAD.dp, top = 96.dp).width(480.dp)) {
            Text(listOfNotNull("FILM", year, info?.genre?.split(',')?.take(2)?.joinToString(" / ")?.trim(), info?.runtime).joinToString("  ·  "), style = T.Caption)
            Text(vm.filmGroup?.title ?: Ratings.clean(m.name).first.ifBlank { m.name }, style = T.Display, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            ScoresRow(vm, m.name, year, series = false, Modifier.padding(top = 10.dp))
            (info?.plot)?.let { Text(it, style = T.Body, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp)) }
            info?.director?.let { Text("Directed by $it", style = T.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)) }
            info?.cast?.let { Text("Starring ${it.split(',').take(4).joinToString(", ") { s -> s.trim() }}", style = T.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (r != null && !r.finished) "▶  Resume · ${mins(r.durationMs - r.positionMs)} left" else "▶  Play", { vm.playMovie(m) }, vm = vm, primary = true, focusRequester = first)
                if (r != null && !r.finished) Pill("Start again", { vm.removeResume(r.key); vm.playMovie(m) }, vm = vm)
                info?.trailer?.let { t -> Pill("Trailer", { vm.playTrailer(ctx, t) }, vm = vm) }
                val saved = ie.ogglebox.tv.data.Saved("m", m.streamId, vm.filmGroup?.title ?: m.name, m.poster, m.ext, m.categoryId)
                Pill(if (vm.inMyList(saved.key)) "✓  My List" else "+  My List", { vm.toggleMyList(saved) }, vm = vm)
            }
            vm.filmGroup?.takeIf { it.versions.size > 1 }?.let { g ->
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Versions", style = T.Small)
                    g.versions.take(6).forEach { v -> Pill(ie.ogglebox.tv.data.Library.versionLabel(v), { vm.playMovie(v) }, vm = vm, small = true, selected = v.streamId == m.streamId) }
                }
            }
            if (info == null) Box(Modifier.padding(top = 16.dp)) { EyesLoader(44.dp) }
        }
    }
}
