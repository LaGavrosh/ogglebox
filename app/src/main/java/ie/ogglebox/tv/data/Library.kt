package ie.ogglebox.tv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One film, however many copies the provider has of it (4K, HD, other languages). The best copy is first. */
data class FilmGroup(val key: String, val title: String, val year: String?, val versions: List<Movie>) {
    val best: Movie get() = versions.first()
    val poster: String? get() = versions.firstNotNullOfOrNull { it.poster }
    val providerRating: Float? get() = versions.firstNotNullOfOrNull { it.rating?.toFloatOrNull()?.takeIf { r -> r > 0 } }
    val added: Long get() = versions.maxOf { it.added }
}

object Library {
    private val LANG = Regex("""^\s*(?:\|([A-Za-z]{2,3})\||\[([A-Za-z]{2,3})]|([A-Z]{2,3})\s*[-:|])""")
    private val ENGLISH = setOf("EN", "ENG", "UK", "IE", "IRL", "US", "USA", "GB")

    /** The language tag a provider puts on a title ("FR - Amélie" → "FR"), if any. */
    fun language(name: String): String? = LANG.find(name)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.uppercase()
    fun english(name: String) = language(name)?.let { it in ENGLISH } ?: true

    fun key(title: String, year: String?) = title.lowercase().replace(Regex("[^a-z0-9]"), "") + "|" + (year ?: "")

    fun group(movies: List<Movie>): List<FilmGroup> =
        movies.groupBy { m -> val (t, y) = Ratings.clean(m.name); key(t, m.year ?: y) }
            .map { (k, vs) ->
                val sorted = vs.sortedWith(compareByDescending<Movie> { english(it.name) }.thenByDescending { Names.quality(it.name).second })
                val (t, y) = Ratings.clean(sorted.first().name)
                FilmGroup(k, t.ifBlank { sorted.first().name }, sorted.first().year ?: y, sorted)
            }

    /** "4K", "HD · FR"… for the version buttons on a film's page. */
    fun versionLabel(m: Movie): String =
        listOfNotNull(Names.quality(m.name).first, language(m.name)?.takeIf { it !in ENGLISH }).joinToString(" · ").ifBlank { "Standard" }
}

/** What TMDB knows about a title. id 0 means "looked, not found". */
data class TmdbHit(
    val id: Int, val title: String, val year: String?, val genres: List<Int>, val vote: Float, val votes: Int,
    val lang: String?, val popularity: Float, val backdrop: String?, val tv: Boolean = false,
)

/** TMDB (themoviedb.org), with the viewer's own free key: genres, scores, trending, "more like this", people. */
object Tmdb {
    val GENRES = linkedMapOf(
        35 to "Comedy", 53 to "Thriller", 28 to "Action", 27 to "Horror", 10751 to "Family", 878 to "Sci-fi", 10749 to "Romance",
        80 to "Crime", 18 to "Drama", 12 to "Adventure", 16 to "Animation", 99 to "Documentary", 14 to "Fantasy", 9648 to "Mystery",
        36 to "History", 10402 to "Music", 10752 to "War", 37 to "Western",
    )
    /** TV genres use different numbers for a few; map them onto the film ones. */
    private val TV_GENRES = mapOf(10759 to 28, 10765 to 878, 10768 to 10752, 10762 to 10751)

    private fun get(key: String, path: String, vararg params: Pair<String, String>): JSONObject? {
        val b = "https://api.themoviedb.org/3$path".toHttpUrl().newBuilder().addQueryParameter("api_key", key).addQueryParameter("language", "en-GB")
        params.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return Xtream.http.newCall(Request.Builder().url(b.build()).build()).execute().use { r ->
            if (r.code == 401) throw XtreamException("Your TMDB key isn't working. Check it in Settings › Films.")
            if (r.code == 429) { Thread.sleep(1500); return null }
            r.body?.string()?.let { runCatching { JSONObject(it) }.getOrNull() }
        }
    }

    private fun hit(o: JSONObject, tv: Boolean = o.optString("media_type") == "tv"): TmdbHit {
        val g = o.optJSONArray("genre_ids") ?: JSONArray()
        return TmdbHit(
            id = o.optInt("id"),
            title = o.optString(if (tv) "name" else "title"),
            year = o.optString(if (tv) "first_air_date" else "release_date").take(4).takeIf { it.length == 4 },
            genres = (0 until g.length()).map { g.optInt(it).let { x -> TV_GENRES[x] ?: x } },
            vote = o.optDouble("vote_average", 0.0).toFloat(),
            votes = o.optInt("vote_count"),
            lang = o.optString("original_language").takeIf { it.isNotBlank() },
            popularity = o.optDouble("popularity", 0.0).toFloat(),
            backdrop = o.optString("backdrop_path").takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/w780$it" },
            tv = tv,
        )
    }

    private fun list(j: JSONObject?, tv: Boolean? = null): List<TmdbHit> {
        val a = j?.optJSONArray("results") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .filter { tv == null || it.optString("media_type").let { t -> t.isBlank() || t == (if (tv) "tv" else "movie") } }
            .map { if (tv != null) hit(it, tv) else hit(it) }
    }

    suspend fun search(key: String, title: String, year: String?, tv: Boolean = false): TmdbHit? = withContext(Dispatchers.IO) {
        val path = if (tv) "/search/tv" else "/search/movie"
        val yearParam = if (tv) "first_air_date_year" else "year"
        val withYear = year?.let { list(get(key, path, "query" to title, yearParam to it), tv) }.orEmpty()
        val found = withYear.ifEmpty { list(get(key, path, "query" to title), tv) }
        val norm = Library.key(title, null)
        found.firstOrNull { Library.key(it.title, null) == norm } ?: found.firstOrNull()
    }

    suspend fun trending(key: String, tv: Boolean = false): List<TmdbHit> = withContext(Dispatchers.IO) {
        (1..3).flatMap { p -> list(get(key, if (tv) "/trending/tv/week" else "/trending/movie/week", "page" to "$p"), tv) }
    }

    suspend fun moreLike(key: String, id: Int, tv: Boolean = false): List<TmdbHit> = withContext(Dispatchers.IO) {
        (1..2).flatMap { p -> list(get(key, "/${if (tv) "tv" else "movie"}/$id/recommendations", "page" to "$p"), tv) }
    }

    /** The best-known person matching [name], and everything they've been in or directed. */
    suspend fun person(key: String, name: String): Pair<String, List<TmdbHit>>? = withContext(Dispatchers.IO) {
        val p = get(key, "/search/person", "query" to name)?.optJSONArray("results")?.optJSONObject(0) ?: return@withContext null
        if (p.optDouble("popularity", 0.0) < 1.0) return@withContext null
        val credits = get(key, "/person/${p.optInt("id")}/combined_credits") ?: return@withContext null
        val cast = credits.optJSONArray("cast") ?: JSONArray()
        val crew = credits.optJSONArray("crew") ?: JSONArray()
        val all = (0 until cast.length()).mapNotNull { cast.optJSONObject(it) } +
            (0 until crew.length()).mapNotNull { crew.optJSONObject(it) }.filter { it.optString("job") == "Director" || it.optString("job") == "Creator" }
        p.optString("name") to all.map { hit(it) }.distinctBy { (if (it.tv) "t" else "m") + it.id }.sortedByDescending { it.popularity }
    }
}

/** TMDB matches for the whole film library, saved on the box so each film is only looked up once. */
class TmdbCache(context: Context) {
    private val file = File(context.filesDir, "tmdb_films.tsv")
    private val map = HashMap<String, TmdbHit>()
    @Volatile var loaded = false; private set

    fun load() {
        if (loaded) return
        synchronized(map) {
            if (file.exists()) file.forEachLine { l ->
                val p = l.split('\t')
                if (p.size >= 9) map[p[0]] = TmdbHit(p[1].toIntOrNull() ?: 0, "", p[2].ifBlank { null }, p[3].split(',').mapNotNull { it.toIntOrNull() },
                    p[4].toFloatOrNull() ?: 0f, p[5].toIntOrNull() ?: 0, p[6].ifBlank { null }, p[7].toFloatOrNull() ?: 0f, p[8].ifBlank { null })
            }
            loaded = true
        }
    }
    fun has(key: String) = synchronized(map) { map.containsKey(key) }
    operator fun get(key: String): TmdbHit? = synchronized(map) { map[key] }?.takeIf { it.id != 0 }
    val size: Int get() = synchronized(map) { map.count { it.value.id != 0 } }
    fun put(key: String, h: TmdbHit?) {
        val v = h ?: TmdbHit(0, "", null, emptyList(), 0f, 0, null, 0f, null)
        synchronized(map) {
            map[key] = v
            file.appendText(listOf(key, v.id, v.year ?: "", v.genres.joinToString(","), v.vote, v.votes, v.lang ?: "", v.popularity, v.backdrop ?: "").joinToString("\t") + "\n")
        }
    }
    fun clear() = synchronized(map) { map.clear(); file.delete() }
}

/** Something saved to My List. kind: "m" film, "s" series. */
data class Saved(val kind: String, val id: Int, val name: String, val image: String?, val ext: String? = null, val category: String? = null) {
    val key get() = "$kind:$id"
    fun json() = JSONObject().put("k", kind).put("id", id).put("n", name).put("i", image ?: "").put("e", ext ?: "").put("c", category ?: "")
    companion object {
        fun from(o: JSONObject) = Saved(o.optString("k"), o.optInt("id"), o.optString("n"), o.optString("i").ifBlank { null }, o.optString("e").ifBlank { null }, o.optString("c").ifBlank { null })
    }
}
