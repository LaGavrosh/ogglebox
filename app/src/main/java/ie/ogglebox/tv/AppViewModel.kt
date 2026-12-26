package ie.ogglebox.tv

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ie.ogglebox.tv.data.Account
import ie.ogglebox.tv.data.Category
import ie.ogglebox.tv.data.Channel
import ie.ogglebox.tv.data.Episode
import ie.ogglebox.tv.data.Movie
import ie.ogglebox.tv.data.FilmGroup
import ie.ogglebox.tv.data.Library
import ie.ogglebox.tv.data.Saved
import ie.ogglebox.tv.data.Tmdb
import ie.ogglebox.tv.data.TmdbCache
import ie.ogglebox.tv.data.TmdbHit
import ie.ogglebox.tv.data.MovieInfo
import ie.ogglebox.tv.data.Ratings
import ie.ogglebox.tv.data.Scores
import ie.ogglebox.tv.data.Names
import ie.ogglebox.tv.data.Prefs
import ie.ogglebox.tv.data.Profile
import ie.ogglebox.tv.data.Programme
import ie.ogglebox.tv.data.Recording
import ie.ogglebox.tv.data.Resume
import ie.ogglebox.tv.data.Series
import ie.ogglebox.tv.data.SeriesInfo
import ie.ogglebox.tv.data.SeriesRule
import ie.ogglebox.tv.data.Tidy
import ie.ogglebox.tv.data.Update
import ie.ogglebox.tv.data.Updater
import ie.ogglebox.tv.data.UserInfo
import ie.ogglebox.tv.data.Xtream
import ie.ogglebox.tv.data.XtreamException
import ie.ogglebox.tv.rec.Scheduler
import ie.ogglebox.tv.rec.SeriesWorker
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID

enum class Screen { Intro, Login, Profiles, Search, Home, Live, Guide, Films, Series, SeriesDetail, FilmDetail, Player, Multiview, Recordings, Settings }
enum class Mood { Normal, Sleepy, SideEye }

/** Anything the player can play. */
data class Playable(
    val key: String,
    val kind: String, // "live" | "movie" | "episode" | "recording"
    val title: String,
    val subtitle: String,
    val image: String?,
    val url: String,
    val ref: String,
    val startMs: Long = 0,
    val channel: Channel? = null,
    val next: Playable? = null,
)

/** What the big backdrop at the top of a screen is showing: whatever the remote is on. */
data class Spotlight(
    val title: String, val meta: String, val image: String?, val progress: Float? = null,
    val caption: String? = null, val description: String? = null, val wide: Boolean = false,
)

const val FAVOURITES_ID = "__fav"
const val ALL_ID = "__all"
const val DISCOVER_ID = "__discover"

/** Auto night mode choices: index 0 is off. */
val NIGHT_HOURS = listOf(0 to 0, 23 to 7, 22 to 7, 0 to 8)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)

    var account by mutableStateOf(prefs.account); private set
    private val stack = mutableStateListOf<Screen>()
    val screen: Screen get() = stack.lastOrNull() ?: Screen.Home
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var userInfo by mutableStateOf<UserInfo?>(null); private set
    val maxConnections: Int get() = userInfo?.maxConnections ?: prefs.maxConnections

    // ---- Live ----
    private var allCategories by mutableStateOf<List<Category>>(emptyList())
    private var allChannels by mutableStateOf<List<Channel>>(emptyList())
    private var byCategory: Map<String?, List<Channel>> = emptyMap()
    private var byId: Map<Int, Channel> = emptyMap()
    private var variants: Map<String, List<Channel>> = emptyMap()
    fun versionsOf(c: Channel): List<Channel> = variants["${c.categoryId}|${c.name.lowercase()}"] ?: listOf(c)
    /** The next-best version of a channel to try when one won't play. */
    fun alternative(c: Channel): Channel? = versionsOf(c).let { v -> v.getOrNull(v.indexOfFirst { it.streamId == c.streamId } + 1) }
    var surround by mutableStateOf(prefs.surround); private set
    fun changeSurround(v: Boolean) { surround = v; prefs.surround = v }
    var hiddenCategories by mutableStateOf(prefs.hiddenCategories); private set
    var homeFirst by mutableStateOf(prefs.homeFirst); private set
    var deadCounts by mutableStateOf(prefs.deadCounts); private set
    var favourites by mutableStateOf(prefs.favourites); private set
    var recentChannels by mutableStateOf(prefs.recentChannels); private set
    val epg = mutableStateMapOf<Int, List<Programme>>()
    private val epgFetchedAt = mutableMapOf<Int, Long>()
    var browseCategory by mutableStateOf(ALL_ID)

    // ---- Films & series ----
    var vodCategories by mutableStateOf<List<Category>>(emptyList()); private set
    var seriesCategories by mutableStateOf<List<Category>>(emptyList()); private set
    val movies = mutableStateMapOf<String, List<Movie>>()
    val seriesLists = mutableStateMapOf<String, List<Series>>()
    var filmCategory by mutableStateOf<String?>(null)
    var seriesCategory by mutableStateOf<String?>(null)
    var seriesInfo by mutableStateOf<SeriesInfo?>(null); private set

    // ---- Watching ----
    var resumes by mutableStateOf(prefs.resumes); private set
    var recordings by mutableStateOf(prefs.recordings); private set
    var rules by mutableStateOf(prefs.seriesRules); private set
    var playing by mutableStateOf<Playable?>(null); private set
    var zapList by mutableStateOf<List<Channel>>(emptyList()); private set
    var multiview = mutableStateListOf<Channel>()

    // ---- Profiles ----
    var profiles by mutableStateOf(prefs.profiles.ifEmpty { prefs.profileId; prefs.profiles }); private set
    var profileId by mutableStateOf(prefs.profileId); private set
    val profile: Profile? get() = profiles.firstOrNull { it.id == profileId } ?: profiles.firstOrNull()
    var showContinueRow by mutableStateOf(prefs.showContinueRow); private set

    // ---- Search ----
    var query by mutableStateOf("")
    var allMovies by mutableStateOf<List<Movie>?>(null); private set
    var allSeries by mutableStateOf<List<Series>?>(null); private set
    private var searchLoading = false

    // ---- Home ----
    var spotlight by mutableStateOf<Spotlight?>(null)
    var options by mutableStateOf<Resume?>(null)
    var homeSeries by mutableStateOf<List<Series>>(emptyList()); private set
    var homeFilms by mutableStateOf<List<Movie>>(emptyList()); private set
    var homeSeriesTitle by mutableStateOf("Series"); private set
    var homeFilmsTitle by mutableStateOf("Films"); private set
    var profileMenu by mutableStateOf(false)

    // ---- Guide ----
    var guideGroup by mutableStateOf<String?>(null)

    // ---- Software update ----
    var update by mutableStateOf<Update?>(null); private set
    var updateProgress by mutableStateOf<Float?>(null); private set
    var updateChecked by mutableStateOf(false); private set
    val installedBuild: Int get() = Updater.installedBuild(getApplication<Application>())

    // ---- Mascot ----
    var lookAt by mutableStateOf<Offset?>(null)
    var mood by mutableStateOf(Mood.Normal)

    var toast by mutableStateOf<String?>(null)

    init {
        // Coming back within 30 minutes (Android may have closed us to free memory): no intro, no
        // "who's watching", straight back where you were, and back on the channel you were watching.
        val quick = account != null && System.currentTimeMillis() - prefs.leftAt < 30 * 60_000L
        stack.add(if (quick) Screen.Home else Screen.Intro)
        if (account != null) refresh(if (quick) prefs.leftChannel else -1)
        prefs.leftAt = 0L
        checkUpdate(announce = true)
        viewModelScope.launch { ie.ogglebox.tv.data.Stats.hello(prefs, ie.ogglebox.tv.BuildConfig.VERSION_NAME) }
    }
    var shareStats by mutableStateOf(prefs.shareStats); private set
    var soundMode by mutableStateOf(prefs.soundMode); private set
    var targetLufs by mutableStateOf(prefs.targetLufs); private set
    var clearDialogue by mutableStateOf(prefs.clearDialogue); private set
    var speaker by mutableStateOf(prefs.speaker); private set
    var autoNight by mutableStateOf(prefs.autoNight); private set
    var lipSyncMs by mutableStateOf(prefs.lipSyncMs); private set
    private fun applySound() {
        val S = ie.ogglebox.tv.player.Sound
        S.mode = soundMode; S.targetLufs = targetLufs.toFloat(); S.clearDialogue = clearDialogue
        S.speaker = speaker; S.lipSyncMs = lipSyncMs
        val hours = NIGHT_HOURS.getOrNull(autoNight)
        S.autoNight = hours != null && autoNight > 0
        if (hours != null) { S.nightFrom = hours.first; S.nightTo = hours.second }
    }
    fun changeSpeaker(v: Int) { speaker = v; prefs.speaker = v; applySound() }
    fun changeAutoNight(v: Int) { autoNight = v; prefs.autoNight = v; applySound() }
    fun changeLipSync(v: Int) { lipSyncMs = v; prefs.lipSyncMs = v; applySound() }
    fun saveSoundMemory() { prefs.soundMemory = ie.ogglebox.tv.player.Sound.memory.toMap() }
    fun changeSoundMode(v: Int) { soundMode = v; prefs.soundMode = v; applySound() }
    fun changeTargetLufs(v: Int) { targetLufs = v; prefs.targetLufs = v; applySound() }
    fun changeClearDialogue(v: Boolean) { clearDialogue = v; prefs.clearDialogue = v; applySound() }
    init { ie.ogglebox.tv.player.Sound.memory.putAll(prefs.soundMemory); applySound() }

    // ---- Films: one tile per film, TMDB, My List, filters, Surprise me
    val tmdbCache = TmdbCache(app)
    var tmdbKey by mutableStateOf(prefs.tmdbKey); private set
    fun changeTmdbKey(v: String) { prefs.tmdbKey = v; tmdbKey = prefs.tmdbKey; trending = emptyList(); enrichJob?.cancel(); startEnrich() }
    var library by mutableStateOf<List<FilmGroup>>(emptyList()); private set
    var libraryLoading by mutableStateOf(false); private set
    var enriched by mutableIntStateOf(0); private set
    var trending by mutableStateOf<List<TmdbHit>>(emptyList()); private set
    var becauseTitle by mutableStateOf<String?>(null); private set
    var because by mutableStateOf<List<FilmGroup>>(emptyList()); private set
    private var enrichJob: kotlinx.coroutines.Job? = null

    /** Loads every film once, merges copies of the same film, and starts matching them on TMDB in the background. */
    fun loadLibrary() {
        if (library.isNotEmpty() || libraryLoading) return
        val acc = account ?: return
        libraryLoading = true
        viewModelScope.launch {
            if (vodCategories.isEmpty()) runCatching { Xtream.vodCategories(acc) }.onSuccess { list -> vodCategories = Tidy.sort(list.map { it.copy(name = Names.group(it.name)) }, homeFirst) }
            val shown = vodCategories.map { it.id }.toSet()
            val all = runCatching { allMovies ?: Xtream.movies(acc, null).also { allMovies = it } }.getOrDefault(emptyList())
            val groups = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                tmdbCache.load()
                Library.group(if (shown.isEmpty()) all else all.filter { it.categoryId in shown })
            }
            library = groups
            libraryLoading = false
            enriched = tmdbCache.size
            startEnrich()
            loadTrending()
            loadBecause()
        }
    }
    private fun startEnrich() {
        val key = tmdbKey ?: return
        if (enrichJob?.isActive == true || library.isEmpty()) return
        enrichJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            tmdbCache.load()
            var n = 0
            for (g in library.sortedByDescending { it.added }) {
                if (tmdbCache.has(g.key)) continue
                try {
                    val h = Tmdb.search(key, g.title, g.year)
                    tmdbCache.put(g.key, h)
                } catch (e: ie.ogglebox.tv.data.XtreamException) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { toast = e.message }; break
                } catch (_: Exception) { kotlinx.coroutines.delay(3000); continue }
                if (++n % 25 == 0) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { enriched = tmdbCache.size }
                kotlinx.coroutines.delay(120)
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { enriched = tmdbCache.size; loadBecause() }
        }
    }
    fun tmdbOf(g: FilmGroup): TmdbHit? = tmdbCache[g.key]
    /** The rating shown on a film: TMDB's (once 50+ people have voted). Without a TMDB key, the provider's. */
    fun scoreOf(g: FilmGroup): Float =
        if (tmdbKey == null) g.providerRating ?: 0f else tmdbOf(g)?.takeIf { it.votes >= 50 }?.vote ?: 0f
    fun ratingLabel(g: FilmGroup): String? = scoreOf(g).takeIf { it > 0f }?.let { "★ " + "%.1f".format(it) }
    /**
     * What "Top rated" ranks by: the score, weighted by how many people voted (the way IMDb's Top 250 works),
     * so a 9.0 from 12 people doesn't beat a 8.4 from 40,000.
     */
    fun rankOf(g: FilmGroup): Float {
        if (tmdbKey == null) return g.providerRating ?: 0f
        val t = tmdbOf(g) ?: return 0f
        val v = t.votes.toFloat(); val m = 1500f; val c = 6.4f
        return (v / (v + m)) * t.vote + (m / (v + m)) * c
    }
    private fun groupsById(): Map<Int, FilmGroup> = library.mapNotNull { g -> tmdbOf(g)?.let { it.id to g } }.toMap()
    private fun match(hits: List<TmdbHit>): List<FilmGroup> {
        val byId = groupsById(); val byKey = library.associateBy { it.key }; val byTitle = library.groupBy { Library.key(it.title, null) }
        return hits.filter { !it.tv }.mapNotNull { h -> byId[h.id] ?: byKey[Library.key(h.title, h.year)] ?: byTitle[Library.key(h.title, null)]?.singleOrNull() }.distinctBy { it.key }
    }
    private fun loadTrending() {
        val key = tmdbKey ?: return
        if (trending.isNotEmpty()) return
        viewModelScope.launch { runCatching { Tmdb.trending(key) }.onSuccess { trending = it } }
    }
    val trendingFilms: List<FilmGroup> get() = match(trending)
    private fun loadBecause() {
        val key = tmdbKey ?: return
        val last = resumes.firstOrNull { it.kind == "movie" } ?: return
        val g = library.firstOrNull { gr -> gr.versions.any { "movie:${it.streamId}" == last.key } } ?: return
        val id = tmdbOf(g)?.id ?: return
        viewModelScope.launch { runCatching { Tmdb.moreLike(key, id) }.onSuccess { hits -> becauseTitle = g.title; because = match(hits).filter { it.key != g.key } } }
    }

    var film by mutableStateOf<Movie?>(null); private set
    var filmGroup by mutableStateOf<FilmGroup?>(null); private set
    fun openGroup(g: FilmGroup) { filmGroup = g; openFilmOnly(g.best) }

    // Filters
    data class FilmFilter(val genre: Int? = null, val decade: Int? = null, val minRating: Int? = null, val english: Boolean = false) {
        val active get() = genre != null || decade != null || minRating != null || english
        fun label() = listOfNotNull(genre?.let { Tmdb.GENRES[it] }, decade?.let { if (it < 0) "Before 1980" else "${it}s" }, minRating?.let { "$it+" }, if (english) "English" else null).joinToString(" · ")
    }
    var filmFilter by mutableStateOf(FilmFilter()); private set
    fun changeFilmFilter(f: FilmFilter) { filmFilter = f; if (f.active) filmCategory = ALL_ID.also { loadLibrary() } }
    fun filtered(list: List<FilmGroup>, f: FilmFilter = filmFilter): List<FilmGroup> = list.filter { g ->
        val t = tmdbOf(g)
        (f.genre == null || t?.genres?.contains(f.genre) == true) &&
            (f.decade == null || g.year?.toIntOrNull()?.let { y -> if (f.decade < 0) y < 1980 else y / 10 * 10 == f.decade } == true) &&
            (f.minRating == null || scoreOf(g) >= f.minRating) &&
            (!f.english || (t?.lang?.let { it == "en" } ?: Library.english(g.best.name)))
    }
    fun sortedGroups(list: List<FilmGroup>): List<FilmGroup> = when (filmSort) {
        1 -> list.sortedByDescending { rankOf(it) }
        2 -> list.sortedByDescending { it.year ?: "" }
        3 -> list.sortedBy { it.title.lowercase() }
        else -> list.sortedByDescending { it.added }
    }

    /** Surprise me: three good films for a mood. */
    fun surprise(genres: List<Int>): List<FilmGroup> {
        val pool = library.filter { g ->
            val t = tmdbOf(g)
            (if (tmdbKey == null) scoreOf(g) >= 7f else (t != null && t.votes >= 300 && t.vote >= 6.8f)) && (genres.isEmpty() || (t != null && t.genres.any { it in genres }))
        }
        return pool.shuffled().take(3)
    }

    // My List
    var myList by mutableStateOf(prefs.myList); private set
    fun inMyList(key: String) = myList.any { it.key == key }
    fun toggleMyList(item: Saved) {
        myList = if (inMyList(item.key)) myList.filter { it.key != item.key } else listOf(item) + myList
        prefs.myList = myList
        toast = if (inMyList(item.key)) "Added to My List" else "Removed from My List"
    }
    fun openSaved(s: Saved) {
        if (s.kind == "s") openSeries(Series(s.id, s.name, s.image, s.category, null))
        else {
            val g = library.firstOrNull { gr -> gr.versions.any { it.streamId == s.id } }
            if (g != null) openGroup(g) else openFilm(Movie(s.id, s.name, s.image, s.category, s.ext ?: "mp4", null))
        }
    }

    // People: "Brad Pitt" in Search
    var person by mutableStateOf<Pair<String, Pair<List<FilmGroup>, List<Series>>>?>(null); private set
    private var personJob: kotlinx.coroutines.Job? = null
    fun searchPerson(q: String) {
        personJob?.cancel(); person = null
        val key = tmdbKey ?: return
        if (q.trim().length < 4) return
        personJob = viewModelScope.launch {
            kotlinx.coroutines.delay(600)
            loadLibrary()
            val r = runCatching { Tmdb.person(key, q.trim()) }.getOrNull() ?: return@launch
            val films = match(r.second)
            val seriesByTitle = allSeries.orEmpty().groupBy { Library.key(Ratings.clean(it.name).first, null) }
            val shows = r.second.filter { it.tv }.mapNotNull { h -> seriesByTitle[Library.key(h.title, null)]?.firstOrNull() }.distinctBy { it.seriesId }
            if (films.isNotEmpty() || shows.isNotEmpty()) person = r.first to (films to shows)
        }
    }

    // ---- Sorting films and series
    var filmSort by mutableStateOf(0); private set
    var seriesSort by mutableStateOf(0); private set
    fun changeFilmSort(v: Int) { filmSort = v }
    fun changeSeriesSort(v: Int) { seriesSort = v }
    fun sortedMovies(list: List<Movie>): List<Movie> = when (filmSort) {
        1 -> list.sortedByDescending { it.rating?.toFloatOrNull() ?: -1f }
        2 -> list.sortedByDescending { it.year ?: "" }
        3 -> list.sortedBy { Ratings.clean(it.name).first.lowercase() }
        else -> list.sortedByDescending { it.added }
    }
    fun sortedSeries(list: List<Series>): List<Series> = when (seriesSort) {
        1 -> list.sortedByDescending { it.rating?.toFloatOrNull() ?: -1f }
        2 -> list.sortedByDescending { it.year ?: "" }
        3 -> list.sortedBy { Ratings.clean(it.name).first.lowercase() }
        else -> list.sortedByDescending { it.added }
    }
    fun changeShareStats(v: Boolean) { shareStats = v; prefs.shareStats = v }

    /** Called when the app goes into the background. */
    fun onLeave() {
        prefs.leftAt = System.currentTimeMillis()
        prefs.leftChannel = if (screen == Screen.Player && playing?.kind == "live") playing?.channel?.streamId ?: -1 else -1
    }
    /** Called when the app comes back (and wasn't closed in between). */
    fun onReturn() { prefs.leftAt = 0L }

    // ---------------- Navigation ----------------
    fun go(s: Screen) {
        if (s == Screen.Home) { stack.clear(); stack.add(Screen.Home); return }
        if (screen == s) return
        if (screen == Screen.Player && s != Screen.Player) stack.removeAt(stack.lastIndex)
        stack.add(s)
    }
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex); return true
    }
    fun introDone() {
        stack.clear(); stack.add(afterSignIn())
    }
    private fun afterSignIn(): Screen = when {
        account == null -> Screen.Login
        profiles.size > 1 -> Screen.Profiles
        else -> Screen.Home
    }

    // ---------------- Profiles ----------------
    fun selectProfile(id: String) {
        prefs.profileId = id; profileId = id
        favourites = prefs.favourites; recentChannels = prefs.recentChannels; resumes = prefs.resumes
        showContinueRow = prefs.showContinueRow
        spotlight = null
        stack.clear(); stack.add(Screen.Home)
    }
    fun addProfile(name: String) {
        val clean = name.trim().ifBlank { return }.take(20)
        val p = Profile("p" + System.currentTimeMillis().toString(36), clean, profiles.size % 6)
        profiles = profiles + p; prefs.profiles = profiles
    }
    fun renameProfile(id: String, name: String) {
        val clean = name.trim().ifBlank { return }.take(20)
        profiles = profiles.map { if (it.id == id) it.copy(name = clean) else it }; prefs.profiles = profiles
    }
    fun recolourProfile(id: String) {
        profiles = profiles.map { if (it.id == id) it.copy(colour = (it.colour + 1) % 6) else it }; prefs.profiles = profiles
    }
    fun deleteProfile(id: String) {
        if (profiles.size <= 1) return
        profiles = profiles.filter { it.id != id }; prefs.profiles = profiles
        if (profileId == id) { prefs.profileId = profiles.first().id; profileId = profiles.first().id; selectProfile(profileId) }
    }

    // ---------------- Carry on watching ----------------
    fun removeResume(key: String) {
        resumes = resumes.filter { it.key != key }; prefs.resumes = resumes
    }
    fun changeShowContinue(v: Boolean) { showContinueRow = v; prefs.showContinueRow = v }

    // ---------------- Search ----------------
    fun openSearch() {
        go(Screen.Search)
        val acc = account ?: return
        if (searchLoading || (allMovies != null && allSeries != null)) return
        searchLoading = true
        viewModelScope.launch {
            val m = runCatching { Xtream.movies(acc, null) }.getOrDefault(emptyList())
            allMovies = m
            val sr = runCatching { Xtream.series(acc, null) }.getOrDefault(emptyList())
            allSeries = sr
            searchLoading = false
        }
    }
    private fun matches(name: String, q: String): Boolean {
        val n = name.lowercase()
        return q.lowercase().split(' ').filter { it.isNotBlank() }.all { n.contains(it) }
    }
    val searchChannels: List<Channel> get() = query.trim().let { q -> if (q.length < 2) emptyList() else channels.filter { matches(it.name, q) }.take(40) }
    val searchMovies: List<Movie> get() = query.trim().let { q -> if (q.length < 2) emptyList() else allMovies.orEmpty().filter { matches(it.name, q) }.take(40) }
    val searchSeries: List<Series> get() = query.trim().let { q -> if (q.length < 2) emptyList() else allSeries.orEmpty().filter { matches(it.name, q) }.take(40) }
    val searchReady: Boolean get() = allMovies != null && allSeries != null

    // ---------------- Account ----------------
    fun login(serverIn: String, username: String, password: String) {
        var server = serverIn.trim()
        if (server.isBlank() || username.isBlank() || password.isBlank()) { error = "Fill in all three boxes."; return }
        if (!server.startsWith("http://") && !server.startsWith("https://")) server = "http://$server"
        val acc = Account(server, username.trim(), password)
        viewModelScope.launch {
            loading = true; error = null
            try {
                val info = Xtream.login(acc)
                if (!info.active) throw XtreamException("This account is ${info.status.lowercase()}.")
                userInfo = info; prefs.maxConnections = info.maxConnections; info.timezone?.let { prefs.serverTz = it }
                prefs.account = acc; account = acc
                loadLive(acc)
                stack.clear(); stack.add(afterSignIn())
            } catch (e: Exception) { error = friendly(e) } finally { loading = false }
        }
    }

    fun refresh(resumeChannel: Int = -1) {
        val acc = account ?: return
        viewModelScope.launch {
            loading = true; error = null
            try {
                runCatching { Xtream.login(acc) }.getOrNull()?.let { userInfo = it; prefs.maxConnections = it.maxConnections; it.timezone?.let { z -> prefs.serverTz = z } }
                loadLive(acc)
                if (resumeChannel > 0 && screen == Screen.Home) byId[resumeChannel]?.let { playChannel(it) }
            } catch (e: Exception) { error = friendly(e) } finally { loading = false }
        }
    }

    /** Settings › Refresh now: fetch every list fresh from the provider. */
    fun refreshEverything() {
        Xtream.clearCache()
        movies.clear(); seriesLists.clear(); vodCategories = emptyList(); seriesCategories = emptyList()
        allMovies = null; allSeries = null; library = emptyList()
        refresh()
        toast = "Fetching fresh channels, films and series…"
    }

    fun signOut() {
        Xtream.clearCache()
        prefs.account = null; account = null
        allChannels = emptyList(); allCategories = emptyList(); byCategory = emptyMap(); byId = emptyMap()
        movies.clear(); seriesLists.clear(); vodCategories = emptyList(); seriesCategories = emptyList()
        allMovies = null; allSeries = null
        epg.clear(); epgFetchedAt.clear()
        stack.clear(); stack.add(Screen.Login)
    }

    private suspend fun loadLive(acc: Account) = coroutineScope {
        val cats = async { Xtream.liveCategories(acc) }
        val streams = async { Xtream.liveStreams(acc) }
        val full = streams.await().map { c -> val (q, r) = Names.quality(c.name); c.copy(name = Names.channel(c.name), quality = q, qrank = r) }
        // Same channel in the same group in several qualities: keep the best, remember the others as fall-backs.
        variants = full.groupBy { "${it.categoryId}|${it.name.lowercase()}" }.mapValues { (_, v) -> v.sortedWith(compareByDescending<Channel> { it.qrank }.thenBy { it.num }) }
        val list = full.filter { c -> variants["${c.categoryId}|${c.name.lowercase()}"]?.firstOrNull()?.streamId == c.streamId }
        allChannels = list
        byCategory = list.groupBy { it.categoryId }
        byId = full.associateBy { it.streamId }
        rawCategories = cats.await().filter { byCategory[it.id].orEmpty().isNotEmpty() }
        applyGroupNames()
        if (!prefs.tidyApplied) {
            hiddenCategories = Tidy.suggestedHidden(allCategories); prefs.hiddenCategories = hiddenCategories
            prefs.tidyApplied = true
        }
    }

    // ---------------- Home rows with artwork ----------------
    fun loadHomeExtras() {
        val acc = account ?: return
        if (homeSeries.isNotEmpty() && homeFilms.isNotEmpty()) return
        viewModelScope.launch {
            runCatching {
                if (seriesCategories.isEmpty()) seriesCategories = Tidy.sort(Xtream.seriesCategories(acc).map { it.copy(name = Names.group(it.name)) }, homeFirst)
                seriesCategories.firstOrNull()?.let { c -> homeSeriesTitle = c.name; homeSeries = (seriesLists[c.id] ?: Xtream.series(acc, c.id).also { seriesLists[c.id] = it }).take(30) }
            }
            runCatching {
                if (vodCategories.isEmpty()) vodCategories = Tidy.sort(Xtream.vodCategories(acc).map { it.copy(name = Names.group(it.name)) }, homeFirst)
                vodCategories.firstOrNull()?.let { c -> homeFilmsTitle = c.name; homeFilms = (movies[c.id] ?: Xtream.movies(acc, c.id).also { movies[c.id] = it }).take(30) }
            }
            // Artwork for the OTB screensaver: wide series backdrops first, then posters.
            val art = homeSeries.mapNotNull { s -> (s.backdrop ?: s.cover)?.let { s.name to it } } + homeFilms.mapNotNull { m -> m.poster?.let { m.name to it } }
            if (art.isNotEmpty()) prefs.dreamArt = art
        }
    }

    // ---------------- Software update ----------------
    fun checkUpdate(announce: Boolean = false) {
        viewModelScope.launch {
            update = runCatching { Updater.check(getApplication<Application>()) }.getOrNull()
            updateChecked = true
            if (announce && update != null) toast = "A new version of OTB is ready. Open your profile menu to update."
        }
    }
    fun installUpdate() {
        val u = update ?: return
        if (updateProgress != null) return
        viewModelScope.launch {
            try {
                updateProgress = 0f
                val f = Updater.download(getApplication<Application>(), u) { p -> updateProgress = p }
                updateProgress = null
                if (!Updater.install(getApplication<Application>(), f)) toast = "Allow OTB to install apps, then press Update again."
            } catch (e: Exception) { updateProgress = null; toast = "Update didn't download: ${e.message}" }
        }
    }

    // ---------------- Tidy list ----------------
    private var rawCategories: List<Category> = emptyList()
    var groupNames by mutableStateOf(prefs.groupNames); private set
    private fun applyGroupNames() {
        allCategories = rawCategories.map { c -> c.copy(name = groupNames[c.id] ?: Names.group(c.name)) }
    }
    fun renameGroup(id: String, name: String) {
        val clean = name.trim()
        groupNames = if (clean.isBlank()) groupNames - id else groupNames + (id to clean.take(30))
        prefs.groupNames = groupNames
        applyGroupNames()
    }
    /** Hide every group that isn't Irish or UK in one go. */
    fun onlyIrishAndUk() {
        hiddenCategories = allCategories.filter { Tidy.rank(it.name) == 2 }.map { it.id }.toSet()
        prefs.hiddenCategories = hiddenCategories
        toast = "Showing Irish and UK groups only. Switch any others back on below."
    }
    val categoriesAll: List<Category> get() = Tidy.sort(allCategories, homeFirst)
    val categories: List<Category> get() = categoriesAll.filter { it.id !in hiddenCategories }
    private fun isDead(c: Channel) = (deadCounts[c.streamId] ?: 0) >= Tidy.DEAD_AFTER
    val deadChannels: List<Channel> get() = allChannels.filter(::isDead)
    val channels: List<Channel> get() = categories.flatMap { byCategory[it.id].orEmpty() }.filterNot(::isDead)

    fun toggleCategory(id: String) {
        hiddenCategories = if (id in hiddenCategories) hiddenCategories - id else hiddenCategories + id
        prefs.hiddenCategories = hiddenCategories
    }
    fun changeHomeFirst(v: Boolean) { homeFirst = v; prefs.homeFirst = v }
    fun restoreDead() { deadCounts = emptyMap(); prefs.deadCounts = deadCounts }
    fun showAllCategories() { hiddenCategories = emptySet(); prefs.hiddenCategories = hiddenCategories }

    fun channelFailed(c: Channel) {
        deadCounts = deadCounts + (c.streamId to ((deadCounts[c.streamId] ?: 0) + 1)); prefs.deadCounts = deadCounts
    }
    fun channelWorked(c: Channel) {
        if (deadCounts.containsKey(c.streamId)) { deadCounts = deadCounts - c.streamId; prefs.deadCounts = deadCounts }
    }

    fun channelsIn(categoryId: String): List<Channel> = when (categoryId) {
        ALL_ID -> channels
        FAVOURITES_ID -> favouriteChannels
        else -> byCategory[categoryId].orEmpty().filterNot(::isDead)
    }
    fun categoryName(id: String?): String = when (id) {
        null -> ""
        FAVOURITES_ID -> "My channels"
        ALL_ID -> "All channels"
        else -> allCategories.firstOrNull { it.id == id }?.name ?: ""
    }
    fun channel(id: Int): Channel? = byId[id]
    val favouriteChannels: List<Channel> get() = favourites.mapNotNull { byId[it] }.sortedBy { it.num }
    val recentChannelList: List<Channel> get() = recentChannels.mapNotNull { byId[it] }

    fun toggleFavourite(c: Channel) {
        favourites = if (c.streamId in favourites) favourites - c.streamId else favourites + c.streamId
        prefs.favourites = favourites
    }

    // ---------------- Guide ----------------
    private val epgLimit = mutableMapOf<Int, Int>()
    fun loadEpg(c: Channel, limit: Int = 6) {
        val acc = account ?: return
        val now = System.currentTimeMillis()
        if ((epgFetchedAt[c.streamId] ?: 0L) > now - 10 * 60_000 && (epgLimit[c.streamId] ?: 0) >= limit) return
        epgFetchedAt[c.streamId] = now; epgLimit[c.streamId] = limit
        viewModelScope.launch { runCatching { Xtream.shortEpg(acc, c.streamId, limit) }.onSuccess { epg[c.streamId] = it } }
    }
    fun nowNext(c: Channel?): Pair<Programme?, Programme?> {
        if (c == null) return null to null
        val list = epg[c.streamId].orEmpty()
        val now = System.currentTimeMillis() / 1000
        val i = list.indexOfFirst { now in it.start until it.end }
        return if (i >= 0) list[i] to list.getOrNull(i + 1) else null to list.firstOrNull { it.start > now }
    }

    // ---------------- Films & series ----------------
    fun openFilms() {
        go(Screen.Films)
        val acc = account ?: return
        if (vodCategories.isEmpty()) viewModelScope.launch {
            runCatching { Xtream.vodCategories(acc) }.onSuccess { list ->
                vodCategories = Tidy.sort(list.map { it.copy(name = Names.group(it.name)) }, homeFirst)
                if (filmCategory == null) filmCategory = DISCOVER_ID
            }.onFailure { error = friendly(it) }
        }
    }
    fun selectFilmCategory(id: String) {
        filmCategory = id
        val acc = account ?: return
        if (movies[id] == null) viewModelScope.launch {
            if (id == ALL_ID) {
                val shown = vodCategories.map { it.id }.toSet()
                runCatching { allMovies ?: Xtream.movies(acc, null).also { allMovies = it } }.onSuccess { l -> movies[id] = l.filter { it.categoryId in shown } }
            } else runCatching { Xtream.movies(acc, id) }.onSuccess { movies[id] = it }
        }
    }
    fun openSeriesList() {
        go(Screen.Series)
        val acc = account ?: return
        if (seriesCategories.isEmpty()) viewModelScope.launch {
            runCatching { Xtream.seriesCategories(acc) }.onSuccess { list ->
                seriesCategories = Tidy.sort(list.map { it.copy(name = Names.group(it.name)) }, homeFirst)
                if (seriesCategory == null) seriesCategories.firstOrNull()?.let { selectSeriesCategory(it.id) }
            }.onFailure { error = friendly(it) }
        }
    }
    fun selectSeriesCategory(id: String) {
        seriesCategory = id
        val acc = account ?: return
        if (seriesLists[id] == null) viewModelScope.launch {
            if (id == ALL_ID) {
                val shown = seriesCategories.map { it.id }.toSet()
                runCatching { allSeries ?: Xtream.series(acc, null).also { allSeries = it } }.onSuccess { l -> seriesLists[id] = l.filter { it.categoryId in shown } }
            } else runCatching { Xtream.series(acc, id) }.onSuccess { seriesLists[id] = it }
        }
    }
    fun openSeries(s: Series) {
        val acc = account ?: return
        seriesInfo = SeriesInfo(s, emptyMap())
        go(Screen.SeriesDetail)
        viewModelScope.launch {
            runCatching { Xtream.seriesInfo(acc, s) }.onSuccess { seriesInfo = it }.onFailure { error = friendly(it) }
        }
    }
    fun openSeriesById(seriesId: Int, name: String, cover: String?) = openSeries(Series(seriesId, name, cover, null, null))

    // ---------------- Playing ----------------
    fun playChannel(c: Channel, list: List<Channel>? = null) {
        zapList = list?.takeIf { it.isNotEmpty() } ?: byCategory[c.categoryId].orEmpty().ifEmpty { channels }
        tune(c)
        go(Screen.Player)
    }
    private fun livePlayable(c: Channel): Playable? {
        val acc = account ?: return null
        return Playable("live:${c.streamId}", "live", c.name, categoryName(c.categoryId), c.icon,
            acc.liveUrl(c.streamId, if (prefs.preferHls) "m3u8" else "ts"), c.streamId.toString(), channel = c)
    }
    private fun tune(c: Channel) {
        playing = livePlayable(c)
        loadEpg(c)
    }
    /** Only channels you actually stayed on for a minute count as "recent". */
    fun markWatched(c: Channel) {
        recentChannels = (listOf(c.streamId) + recentChannels.filter { it != c.streamId }).take(20)
        prefs.recentChannels = recentChannels
    }
    fun zap(step: Int) {
        val list = zapList.ifEmpty { channels }
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.streamId == playing?.channel?.streamId }
        tune(list[((if (idx < 0) 0 else idx + step) % list.size + list.size) % list.size])
    }
    fun switchChannel(c: Channel) = tune(c)
    fun liveUrlFor(c: Channel, hls: Boolean): String = account?.liveUrl(c.streamId, if (hls) "m3u8" else "ts") ?: ""

    // ---- Catch-up (pause, rewind, start over, past programmes) on channels the provider archives
    val serverZone: java.util.TimeZone get() = prefs.serverTz?.let { java.util.TimeZone.getTimeZone(it) } ?: java.util.TimeZone.getDefault()
    fun catchupUrl(c: Channel, fromSec: Long, minutes: Int): String = account?.timeshiftUrl(c.streamId, fromSec, minutes, serverZone) ?: ""
    val archive = mutableStateMapOf<Int, List<Programme>>()
    fun loadArchive(c: Channel) {
        val acc = account ?: return
        if (c.archiveDays <= 0) return
        viewModelScope.launch { runCatching { Xtream.archiveEpg(acc, c.streamId) }.onSuccess { archive[c.streamId] = it } }
    }
    /** Ask the player to jump to a moment in a catch-up channel's past (epoch seconds), and how long to keep going. */
    var catchupRequest by mutableStateOf<Pair<Long, Int>?>(null)
    fun watchFromStart(c: Channel, p: Programme) {
        val minutes = (((System.currentTimeMillis() / 1000) - p.start) / 60 + 5).toInt()
        if (playing?.channel?.streamId != c.streamId || screen != Screen.Player) playChannel(c)
        catchupRequest = p.start to minutes.coerceAtMost(((p.end - p.start) / 60 + 240).toInt())
    }

    // ---- Film details, ratings and trailers
    var filmInfo by mutableStateOf<MovieInfo?>(null); private set
    fun openFilm(m: Movie) {
        filmGroup = library.firstOrNull { g -> g.versions.any { it.streamId == m.streamId } }
        openFilmOnly(m)
    }
    private fun openFilmOnly(m: Movie) {
        film = m; filmInfo = null
        go(Screen.FilmDetail)
        val acc = account ?: return
        viewModelScope.launch { filmInfo = runCatching { Xtream.vodInfo(acc, m.streamId) }.getOrNull() ?: MovieInfo(null, null, null, null, null, null, null, null) }
    }
    val scores = mutableStateMapOf<String, Scores>()
    var omdbKey by mutableStateOf(prefs.omdbKey); private set
    fun changeOmdbKey(v: String) { prefs.omdbKey = v; omdbKey = prefs.omdbKey; scores.clear() }
    fun loadScores(name: String, year: String?, series: Boolean) {
        val key = omdbKey ?: return
        val id = (if (series) "s:" else "m:") + name.lowercase() + "|" + (year ?: "")
        if (scores.containsKey(id)) return
        val today = System.currentTimeMillis() / 86_400_000
        prefs.scores(id)?.split('|')?.takeIf { it.size == 4 && today - (it[3].toLongOrNull() ?: 0) < 14 }?.let { p ->
            scores[id] = Scores(p[0].ifBlank { null }, p[1].ifBlank { null }, p[2].ifBlank { null }); return
        }
        scores[id] = Scores(null, null, null)
        viewModelScope.launch {
            try {
                val s = Ratings.lookup(key, name, year, series) ?: return@launch
                scores[id] = s
                prefs.setScores(id, listOf(s.imdb ?: "", s.rotten ?: "", s.meta ?: "", today.toString()).joinToString("|"))
            } catch (e: XtreamException) { toast = e.message }
              catch (_: Exception) { }
        }
    }
    fun scoresFor(name: String, year: String?, series: Boolean): Scores? = scores[(if (series) "s:" else "m:") + name.lowercase() + "|" + (year ?: "")]
    fun playTrailer(context: android.content.Context, youtube: String) {
        val id = youtube.substringAfter("v=").substringAfterLast('/').substringBefore('&')
        val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("vnd.youtube:$id"))
        val web = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$id"))
        runCatching { context.startActivity(app) }.recoverCatching { context.startActivity(web) }
            .onFailure { toast = "Install the YouTube app to watch trailers." }
    }
    fun introEnd(item: Playable): Int? = item.ref.substringBefore('|').let { prefs.introEnd(it) }
    fun learnIntro(item: Playable, secs: Int) { prefs.setIntroEnd(item.ref.substringBefore('|'), secs) }

    fun playMovie(m: Movie) {
        val acc = account ?: return
        val key = "movie:${m.streamId}"
        val pos = resumes.firstOrNull { it.key == key }?.takeIf { !it.finished }?.positionMs ?: 0
        playing = Playable(key, "movie", m.name, "Film", m.poster, acc.movieUrl(m.streamId, m.ext), "${m.streamId}|${m.ext}", pos)
        go(Screen.Player)
    }

    private fun episodePlayable(info: SeriesInfo, e: Episode, withNext: Boolean = true): Playable? {
        val acc = account ?: return null
        val key = "ep:${e.id}"
        val pos = resumes.firstOrNull { it.key == key }?.takeIf { !it.finished }?.positionMs ?: 0
        val ordered = info.seasons.toSortedMap().values.flatten()
        val nextEp = ordered.getOrNull(ordered.indexOfFirst { it.id == e.id } + 1)
        return Playable(
            key, "episode", info.series.name,
            "S${e.season} · E${e.number}" + (if (e.title.isNotBlank() && !e.title.contains(info.series.name)) " · ${e.title}" else ""),
            info.series.cover ?: e.image, acc.episodeUrl(e.id, e.ext),
            "${info.series.seriesId}|${e.id}|${e.ext}|${e.season}|${e.number}", pos,
            next = if (withNext && nextEp != null) episodePlayable(info, nextEp, withNext = false) else null,
        )
    }
    fun playEpisode(info: SeriesInfo, e: Episode) {
        playing = episodePlayable(info, e) ?: return
        go(Screen.Player)
    }
    /** When an episode ends, carry straight on with the next one (and line up the one after). */
    fun playNext() {
        val n = playing?.next ?: return
        val info = seriesInfo
        val ep = info?.seasons?.values?.flatten()?.firstOrNull { "ep:${it.id}" == n.key }
        playing = if (info != null && ep != null) episodePlayable(info, ep) else n
    }

    fun playRecording(r: Recording) {
        val key = "rec:${r.id}"
        val pos = resumes.firstOrNull { it.key == key }?.takeIf { !it.finished }?.positionMs ?: 0
        playing = Playable(key, "recording", r.title, "Recorded · ${r.channel}", null, File(r.path).toURI().toString(), r.path, pos)
        go(Screen.Player)
    }

    fun playResume(r: Resume) {
        val acc = account ?: return
        when (r.kind) {
            "movie" -> {
                val (id, ext) = r.ref.split('|').let { it[0] to it.getOrElse(1) { "mp4" } }
                playing = Playable(r.key, "movie", r.title, r.subtitle, r.image, acc.movieUrl(id.toInt(), ext), r.ref, r.positionMs)
                go(Screen.Player)
            }
            "episode" -> {
                val p = r.ref.split('|')
                val seriesId = p[0].toIntOrNull() ?: return
                playing = Playable(r.key, "episode", r.title, r.subtitle, r.image, acc.episodeUrl(p[1], p.getOrElse(2) { "mp4" }), r.ref, r.positionMs)
                go(Screen.Player)
                // Load the series in the background so "next episode" works.
                viewModelScope.launch {
                    runCatching { Xtream.seriesInfo(acc, Series(seriesId, r.title, r.image, null, null)) }.onSuccess { info ->
                        seriesInfo = info
                        val ep = info.seasons.values.flatten().firstOrNull { it.id == p[1] }
                        val cur = playing
                        if (ep != null && cur?.key == r.key) playing = cur.copy(next = episodePlayable(info, ep)?.next)
                    }
                }
            }
            "recording" -> recordings.firstOrNull { "rec:${it.id}" == r.key }?.let { playRecording(it) }
        }
    }

    fun savePosition(p: Playable, positionMs: Long, durationMs: Long) {
        if (p.kind == "live" || durationMs <= 0) return
        val r = Resume(p.key, p.kind, p.title, p.subtitle, p.image, p.ref, positionMs, durationMs, System.currentTimeMillis())
        resumes = (listOf(r) + resumes.filter { it.key != p.key })
        prefs.resumes = resumes
    }
    val continueWatching: List<Resume> get() = resumes.filter { !it.finished }

    // ---------------- Recording ----------------
    fun refreshRecordings() { recordings = prefs.recordings; rules = prefs.seriesRules }

    /** Record what's on now on this channel, until the programme ends (or for an hour if there's no guide). */
    fun recordNow(c: Channel) {
        val now = System.currentTimeMillis() / 1000
        val (cur, _) = nowNext(c)
        val title = cur?.title?.ifBlank { null } ?: c.name
        val end = (cur?.end ?: (now + 3600)) + 120
        Scheduler.add(getApplication<Application>(), title, c.name, c.streamId, now, end)
        refreshRecordings()
        toast = "Recording “$title”" +
            if (maxConnections <= 1) ". Your plan allows 1 screen, so stay on this channel while it records." else ""
    }

    fun recordProgramme(c: Channel, p: Programme) {
        val now = System.currentTimeMillis() / 1000
        Scheduler.add(getApplication<Application>(), p.title, c.name, c.streamId, maxOf(now, p.start - 60), p.end + 120)
        refreshRecordings()
        toast = if (p.start > now) "“${p.title}” will record at ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(p.start * 1000))}" else "Recording “${p.title}”"
    }

    fun recordSeries(c: Channel, title: String) {
        val rule = SeriesRule(UUID.randomUUID().toString().take(8), c.streamId, c.name, title)
        prefs.seriesRules = prefs.seriesRules + rule
        refreshRecordings()
        toast = "Every “$title” on ${c.name} will record"
        viewModelScope.launch { SeriesWorker.check(getApplication<Application>(), listOf(rule)); refreshRecordings() }
    }

    fun deleteRecording(r: Recording) {
        Scheduler.cancel(getApplication<Application>(), r)
        runCatching { File(r.path).delete() }
        prefs.recordings = prefs.recordings.filter { it.id != r.id }
        resumes = resumes.filter { it.key != "rec:${r.id}" }; prefs.resumes = resumes
        refreshRecordings()
    }
    fun stopRecording(r: Recording) {
        Scheduler.cancel(getApplication<Application>(), r)
        prefs.updateRecording(r.id) { it.copy(status = "done", end = System.currentTimeMillis() / 1000) }
        refreshRecordings()
    }
    fun deleteRule(rule: SeriesRule) {
        prefs.seriesRules = prefs.seriesRules.filter { it.id != rule.id }
        prefs.recordings.filter { it.ruleId == rule.id && it.status == "scheduled" }.forEach { Scheduler.cancel(getApplication<Application>(), it) }
        prefs.recordings = prefs.recordings.filterNot { it.ruleId == rule.id && it.status == "scheduled" }
        refreshRecordings()
    }

    // ---------------- Multiview ----------------
    fun openMultiview(start: Channel? = null) {
        val n = maxConnections.coerceIn(1, 4)
        multiview.clear()
        val picks = (listOfNotNull(start) + favouriteChannels + recentChannelList + channels).distinctBy { it.streamId }.take(n)
        multiview.addAll(picks)
        go(Screen.Multiview)
    }
    fun swapMultiview(index: Int, c: Channel) { if (index in multiview.indices) multiview[index] = c }

    private fun friendly(e: Throwable): String = when (e) {
        is XtreamException -> e.message ?: "Something went wrong."
        is java.net.UnknownHostException -> "Couldn't find that server. Check the address."
        is java.net.SocketTimeoutException -> "The server took too long to answer. Try again."
        is IOException -> "Couldn't reach the server: ${e.message ?: "network error"}"
        else -> e.message ?: "Something went wrong."
    }
}
