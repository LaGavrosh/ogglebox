package ie.ogglebox.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.ogglebox.tv.AppViewModel
import ie.ogglebox.tv.data.FilmGroup
import ie.ogglebox.tv.data.Tmdb
import kotlinx.coroutines.delay

/** A film poster tile for a merged film. */
@Composable
fun FilmTile(vm: AppViewModel, g: FilmGroup, meta: String? = null, focusRequester: FocusRequester? = null) {
    val r = g.versions.firstNotNullOfOrNull { v -> vm.resumes.firstOrNull { it.key == "movie:${v.streamId}" } }
    ArtCard(vm, g.title, meta ?: g.year, g.poster, r?.takeIf { !it.finished }?.progress, { vm.openGroup(g) }, width = 96.dp, height = 144.dp, focusRequester = focusRequester)
}

/** The Films front page: rows built from your own library, Netflix-style. */
@Composable
fun DiscoverFilms(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadLibrary() }
    var filtering by remember { mutableStateOf(false) }
    var surprising by remember { mutableStateOf(false) }
    val lib = vm.library
    val tick = vm.enriched
    val rows: List<Pair<String, List<FilmGroup>>> = remember(lib, tick, vm.trending, vm.because, vm.myList, vm.resumes.size) {
        buildList {
            val cont = vm.resumes.filter { it.kind == "movie" && !it.finished }.mapNotNull { r -> lib.firstOrNull { g -> g.versions.any { "movie:${it.streamId}" == r.key } } }
            if (cont.isNotEmpty()) add("Continue watching" to cont)
            val mine = vm.myList.filter { it.kind == "m" }.mapNotNull { s -> lib.firstOrNull { g -> g.versions.any { it.streamId == s.id } } }
            if (mine.isNotEmpty()) add("My List" to mine)
            val trending = vm.trendingFilms
            if (trending.isNotEmpty()) add("Trending this week" to trending.take(30))
            add("New on OTB" to lib.sortedByDescending { it.added }.take(30))
            if (vm.because.isNotEmpty()) add("Because you watched ${vm.becauseTitle}" to vm.because.take(30))
            add("Top rated" to lib.filter { vm.scoreOf(it) >= 7f }.sortedByDescending { vm.scoreOf(it) }.take(30))
            if (vm.tmdbKey != null) {
                for ((id, name) in Tmdb.GENRES.entries.take(10)) {
                    val list = lib.filter { vm.tmdbOf(it)?.genres?.contains(id) == true }.sortedByDescending { vm.tmdbOf(it)?.popularity ?: 0f }.take(30)
                    if (list.size >= 5) add(name to list)
                }
                val gems = lib.filter { g -> vm.tmdbOf(g)?.let { it.vote >= 7.2f && it.votes in 150..2500 } == true }.shuffled(java.util.Random(lib.size.toLong())).take(30)
                if (gems.size >= 5) add("Hidden gems" to gems)
            }
        }.filter { it.second.isNotEmpty() }
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(lib.isNotEmpty()) { if (lib.isNotEmpty()) { delay(200); runCatching { first.requestFocus() } } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 10.dp, end = H_PAD.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Films", style = T.Title)
            Box(Modifier.weight(1f))
            Pill("Filter", { filtering = true }, vm = vm, small = true)
            Pill("Surprise me", { surprising = true }, vm = vm, small = true)
        }
        when {
            lib.isEmpty() -> Row(Modifier.padding(start = 10.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EyesLoader(56.dp); Text("Gathering your films…", style = T.Meta)
            }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                if (vm.tmdbKey == null) item {
                    Text("Add a free TMDB key in Settings › Films for genre rows, Trending, Because you watched and Hidden gems.", style = T.Small, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                } else if (vm.enriched < lib.size / 2) item {
                    Text("Matching your films on TMDB: ${vm.enriched} of ${lib.size}. Rows fill in as it goes.", style = T.Small, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                }
                itemsIndexed(rows, key = { _, r -> r.first }) { ri, (title, list) ->
                    Column(Modifier.padding(bottom = 12.dp)) {
                        SectionTitle(title, Modifier.padding(start = 10.dp, bottom = 4.dp))
                        androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(start = 10.dp, end = H_PAD.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(list, key = { _, g -> g.key }) { i, g ->
                                val meta = when (title) { "Top rated", "Hidden gems" -> "★ " + "%.1f".format(vm.scoreOf(g)); else -> g.year }
                                FilmTile(vm, g, meta, if (ri == 0 && i == 0) first else null)
                            }
                        }
                    }
                }
            }
        }
    }
    if (filtering) FilterSheet(vm) { filtering = false }
    if (surprising) SurpriseSheet(vm) { surprising = false }
}

/** Genre / decade / rating / language, all combinable. Applies to All films. */
@Composable
fun FilterSheet(vm: AppViewModel, onClose: () -> Unit) {
    var page by remember { mutableStateOf("main") }
    val f = vm.filmFilter
    fun set(n: AppViewModel.FilmFilter) { vm.changeFilmFilter(n); page = "main" }
    val rows: List<Triple<String, String?, () -> Unit>> = when (page) {
        "genre" -> listOf(Triple("Any genre", null) { set(f.copy(genre = null)) }) +
            Tmdb.GENRES.map { (id, n) -> Triple((if (f.genre == id) "✓  " else "") + n, null) { set(f.copy(genre = id)) } }
        "decade" -> listOf(null to "Any time", 2020 to "2020s", 2010 to "2010s", 2000 to "2000s", 1990 to "1990s", 1980 to "1980s", -1 to "Before 1980")
            .map { (d, n) -> Triple((if (f.decade == d) "✓  " else "") + n, null) { set(f.copy(decade = d)) } }
        "rating" -> listOf(null to "Any rating", 6 to "6 and up", 7 to "7 and up", 8 to "8 and up")
            .map { (r, n) -> Triple((if (f.minRating == r) "✓  " else "") + n, null) { set(f.copy(minRating = r)) } }
        else -> listOf(
            Triple("Genre", f.genre?.let { Tmdb.GENRES[it] } ?: (if (vm.tmdbKey == null) "Needs TMDB key" else "Any")) { if (vm.tmdbKey != null) page = "genre" else vm.toast = "Add a TMDB key in Settings › Films to filter by genre." },
            Triple("Decade", f.decade?.let { if (it < 0) "Before 1980" else "${it}s" } ?: "Any") { page = "decade" },
            Triple("Rating", f.minRating?.let { "$it+" } ?: "Any") { page = "rating" },
            Triple("English only", if (f.english) "On" else "Off") { vm.changeFilmFilter(f.copy(english = !f.english)) },
            Triple("Show films", null) { onClose() },
            Triple("Clear filters", null) { vm.changeFilmFilter(AppViewModel.FilmFilter()) },
        )
    }
    val first = remember(page) { FocusRequester() }
    LaunchedEffect(page) { delay(70); runCatching { first.requestFocus() } }
    TvDialog({ if (page == "main") onClose() else page = "main" }) {
        Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(340.dp).padding(14.dp).glass(false, RoundedCornerShape(24.dp)).background(Color(0xE612121A))) {
            Column(Modifier.padding(start = 16.dp, top = 20.dp, end = 14.dp)) {
                Text(when (page) { "genre" -> "Genre"; "decade" -> "Decade"; "rating" -> "Rating"; else -> "Filter films" }, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(if (f.active) f.label() else "Pick any mix, e.g. Thriller · 1990s · 7+", color = P.Faint, fontFamily = P.Sans, fontSize = 11.sp)
                LazyColumn(contentPadding = PaddingValues(top = 12.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(rows, key = { i, r -> "$page$i${r.first}" }) { i, (label, trailing, act) ->
                        Column { MenuRow(vm, label, act, if (i == 0) first else null, trailing = trailing) }
                    }
                }
            }
        }
    }
}

private val MOODS = listOf(
    "Something funny" to listOf(35),
    "Edge of my seat" to listOf(53, 80, 9648),
    "Scare me" to listOf(27),
    "Feel-good" to listOf(10751, 10749, 16),
    "Blow my mind" to listOf(878, 14, 9648),
    "Action-packed" to listOf(28, 12),
    "A good cry" to listOf(18, 10749),
    "Anything good" to emptyList(),
)

/** Pick a mood, get three good films. */
@Composable
fun SurpriseSheet(vm: AppViewModel, onClose: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadLibrary() }
    var mood by remember { mutableStateOf<Pair<String, List<Int>>?>(null) }
    var picks by remember { mutableStateOf<List<FilmGroup>>(emptyList()) }
    val first = remember(mood, picks) { FocusRequester() }
    LaunchedEffect(mood, picks) { delay(80); runCatching { first.requestFocus() } }
    TvDialog({ if (mood == null) onClose() else { mood = null; picks = emptyList() } }) {
        Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
            Column(Modifier.width(560.dp).glass(false, RoundedCornerShape(28.dp)).background(Color(0xF012121A)).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (mood == null) "What are you in the mood for?" else mood!!.first, color = P.Text, fontFamily = P.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                if (mood == null) {
                    if (vm.tmdbKey == null) Text("Moods need a TMDB key (Settings › Films). Without one, \"Anything good\" still works.", style = T.Small, modifier = Modifier.padding(top = 6.dp))
                    Column(Modifier.padding(top = 16.dp).width(300.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MOODS.forEachIndexed { i, m ->
                            MenuRow(vm, m.first, { mood = m; picks = vm.surprise(m.second) }, if (i == 0) first else null)
                        }
                    }
                } else {
                    if (picks.isEmpty()) Text("Nothing matched yet. Try another mood, or give TMDB matching a few minutes to finish.", style = T.Small, modifier = Modifier.padding(top = 14.dp))
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        picks.forEachIndexed { i, g ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                ArtCard(vm, g.title, null, g.poster, null, { onClose(); vm.openGroup(g) }, width = 120.dp, height = 180.dp, focusRequester = if (i == 0) first else null)
                                Text(g.title, style = T.Small.copy(color = P.Text), maxLines = 1, modifier = Modifier.width(120.dp).padding(top = 6.dp))
                                Text(listOfNotNull(g.year, "★ " + "%.1f".format(vm.scoreOf(g))).joinToString("  ·  "), style = T.Small)
                            }
                        }
                    }
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Shuffle again", { picks = vm.surprise(mood!!.second) }, vm = vm, small = true, focusRequester = if (picks.isEmpty()) first else null)
                        Pill("Another mood", { mood = null; picks = emptyList() }, vm = vm, small = true)
                    }
                }
            }
        }
    }
}
