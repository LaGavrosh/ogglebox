package ie.ogglebox.tv.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class Account(val server: String, val username: String, val password: String) {
    val base: String get() = server.trim().trimEnd('/')
    private val u get() = enc(username)
    private val p get() = enc(password)
    fun liveUrl(streamId: Int, ext: String) = "$base/live/$u/$p/$streamId.$ext"
    fun movieUrl(streamId: Int, ext: String) = "$base/movie/$u/$p/$streamId.$ext"
    fun episodeUrl(episodeId: String, ext: String) = "$base/series/$u/$p/$episodeId.$ext"
    /** Catch-up: the channel as it was from [startSec] (epoch seconds), for [minutes]. Times go in the server's time zone. */
    fun timeshiftUrl(streamId: Int, startSec: Long, minutes: Int, zone: java.util.TimeZone): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.US).apply { timeZone = zone }
        return "$base/timeshift/$u/$p/${minutes.coerceAtLeast(1)}/${f.format(java.util.Date(startSec * 1000))}/$streamId.ts"
    }
}

data class UserInfo(val active: Boolean, val status: String, val expires: Long?, val maxConnections: Int, val timezone: String? = null)
data class Category(val id: String, val name: String)

data class Channel(
    val streamId: Int, val num: Int, val name: String, val icon: String?, val categoryId: String?,
    val quality: String? = null, val qrank: Int = 2,
    /** Days of catch-up the provider keeps for this channel (0 = none). */
    val archiveDays: Int = 0,
) {
    /** The little tag on a channel tile: its quality, plus ↺ when you can rewind it. */
    val badge: String? get() = listOfNotNull(quality, if (archiveDays > 0) "↺" else null).joinToString(" ").ifBlank { null }
}

data class Movie(val streamId: Int, val name: String, val poster: String?, val categoryId: String?, val ext: String, val rating: String?, val year: String? = null, val added: Long = 0)

data class Series(
    val seriesId: Int, val name: String, val cover: String?, val categoryId: String?, val plot: String?, val backdrop: String? = null,
    val year: String? = null, val rating: String? = null, val genre: String? = null, val trailer: String? = null, val added: Long = 0,
)

/** A film's details page. */
data class MovieInfo(val plot: String?, val year: String?, val genre: String?, val runtime: String?, val backdrop: String?, val trailer: String?, val director: String?, val cast: String?)

data class Episode(
    val id: String, val season: Int, val number: Int, val title: String, val ext: String,
    val image: String?, val plot: String?, val durationSecs: Int?,
)

data class SeriesInfo(val series: Series, val seasons: Map<Int, List<Episode>>)

/** Times are epoch seconds. */
data class Programme(val title: String, val description: String, val start: Long, val end: Long, val archived: Boolean = false) {
    fun progress(nowSec: Long): Float =
        if (end <= start) 0f else ((nowSec - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

class XtreamException(message: String) : Exception(message)

internal fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

/** Client for the Xtream Codes player API that most IPTV services use. */
object Xtream {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    const val USER_AGENT = "OTB/1.0 (Android TV)"

    /** Where channel, film and series lists are kept on the box between visits. */
    @Volatile var cacheDir: java.io.File? = null
    /** Lists are fetched from the provider at most once a day; anything else comes from the box. */
    private const val LIST_MAX_AGE = 24L * 60 * 60 * 1000
    private val CACHEABLE = Regex("action=(get_live_categories|get_live_streams|get_vod_categories|get_vod_streams|get_series_categories|get_series|get_series_info|get_vod_info)(&|$)")

    private fun cacheFile(acc: Account, params: String): java.io.File? {
        val dir = cacheDir ?: return null
        if (!CACHEABLE.containsMatchIn(params)) return null
        val h = java.security.MessageDigest.getInstance("SHA-1").digest("${acc.base}|${acc.username}|$params".toByteArray()).joinToString("") { "%02x".format(it) }
        return java.io.File(dir, "$h.json")
    }

    /** Forget every saved list, so the next look fetches fresh ones. */
    fun clearCache() { cacheDir?.listFiles()?.forEach { it.delete() } }

    private suspend fun get(acc: Account, params: String): String = withContext(Dispatchers.IO) {
        val file = cacheFile(acc, params)
        if (file != null && file.exists() && System.currentTimeMillis() - file.lastModified() < LIST_MAX_AGE) {
            runCatching { file.readText() }.getOrNull()?.takeIf { it.length > 2 }?.let { return@withContext it }
        }
        val url = "${acc.base}/player_api.php?username=${enc(acc.username)}&password=${enc(acc.password)}$params"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        try {
            val body = http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw XtreamException("The server replied with error ${r.code}.")
                r.body?.string() ?: throw XtreamException("The server sent an empty reply.")
            }
            if (file != null && body.length > 2) runCatching { val tmp = java.io.File(file.path + ".tmp"); tmp.writeText(body); tmp.renameTo(file) }
            body
        } catch (e: Exception) {
            // Provider down? Yesterday's list is better than nothing.
            file?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() } ?: throw e
        }
    }

    private fun arr(text: String): JSONArray = try { JSONArray(text) } catch (e: Exception) { JSONArray() }
    private fun JSONObject.str(k: String): String? = optString(k).takeIf { it.isNotBlank() && it != "null" }
    private fun JSONObject.url(k: String): String? = optString(k).takeIf { it.startsWith("http") }

    suspend fun login(acc: Account): UserInfo {
        val json = try { JSONObject(get(acc, "")) } catch (e: XtreamException) { throw e } catch (e: Exception) {
            throw XtreamException("That address doesn't look like an IPTV server.")
        }
        val u = json.optJSONObject("user_info") ?: throw XtreamException("That address doesn't look like an IPTV server.")
        if (u.optInt("auth", 0) != 1) throw XtreamException("Wrong username or password.")
        val status = u.optString("status", "Active")
        return UserInfo(
            active = status.equals("Active", ignoreCase = true),
            status = status,
            expires = u.optString("exp_date").toLongOrNull(),
            maxConnections = u.optString("max_connections").toIntOrNull() ?: 1,
            timezone = json.optJSONObject("server_info")?.str("timezone"),
        )
    }

    private fun categories(text: String): List<Category> {
        val a = arr(text)
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Category(o.optString("category_id"), o.optString("category_name").trim())
        }.distinctBy { it.id }
    }

    suspend fun liveCategories(acc: Account) = categories(get(acc, "&action=get_live_categories"))
    suspend fun vodCategories(acc: Account) = categories(get(acc, "&action=get_vod_categories"))
    suspend fun seriesCategories(acc: Account) = categories(get(acc, "&action=get_series_categories"))

    suspend fun liveStreams(acc: Account): List<Channel> {
        val text = get(acc, "&action=get_live_streams")
        return withContext(Dispatchers.Default) {
            val a = arr(text)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("stream_id").toIntOrNull() ?: return@mapNotNull null
                Channel(id, o.optString("num").toIntOrNull() ?: (i + 1), o.optString("name").trim(), o.url("stream_icon"), o.str("category_id"),
                    archiveDays = if (o.optString("tv_archive") == "1") (o.optString("tv_archive_duration").toIntOrNull() ?: 1).coerceAtLeast(1) else 0)
            }.distinctBy { it.streamId }
        }
    }

    /** Films in one group, or every film when [categoryId] is null (used for search). */
    suspend fun movies(acc: Account, categoryId: String?): List<Movie> {
        val text = get(acc, "&action=get_vod_streams" + (categoryId?.let { "&category_id=${enc(it)}" } ?: ""))
        return withContext(Dispatchers.Default) {
            val a = arr(text)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("stream_id").toIntOrNull() ?: return@mapNotNull null
                val name = o.optString("name").trim()
                Movie(id, name, o.url("stream_icon"), o.str("category_id"),
                    o.str("container_extension") ?: "mp4", o.str("rating")?.takeIf { it != "0" && it != "0.0" },
                    year = (o.str("year") ?: o.str("release_date") ?: o.str("releasedate"))?.take(4)?.takeIf { it.all(Char::isDigit) } ?: Ratings.clean(name).second,
                    added = o.optString("added").toLongOrNull() ?: 0)
            }.distinctBy { it.streamId }
        }
    }

    suspend fun series(acc: Account, categoryId: String?): List<Series> {
        val text = get(acc, "&action=get_series" + (categoryId?.let { "&category_id=${enc(it)}" } ?: ""))
        return withContext(Dispatchers.Default) {
            val a = arr(text)
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("series_id").toIntOrNull() ?: return@mapNotNull null
                Series(id, o.optString("name").trim(), o.url("cover"), o.str("category_id"), o.str("plot"),
                    o.optJSONArray("backdrop_path")?.optString(0)?.takeIf { it.startsWith("http") },
                    (o.str("releaseDate") ?: o.str("release_date"))?.take(4)?.takeIf { it.all(Char::isDigit) }, o.str("rating")?.takeIf { it != "0" && it != "0.0" },
                    added = o.optString("last_modified").toLongOrNull() ?: 0)
            }.distinctBy { it.seriesId }
        }
    }

    suspend fun seriesInfo(acc: Account, s: Series): SeriesInfo {
        val json = try { JSONObject(get(acc, "&action=get_series_info&series_id=${s.seriesId}")) } catch (e: Exception) {
            throw XtreamException("Couldn't load that series.")
        }
        val info = json.optJSONObject("info")
        val series = s.copy(
            cover = info?.url("cover") ?: s.cover,
            plot = info?.str("plot") ?: s.plot,
            backdrop = info?.optJSONArray("backdrop_path")?.optString(0)?.takeIf { it.startsWith("http") } ?: s.backdrop,
            year = s.year ?: (info?.str("releaseDate") ?: info?.str("release_date"))?.take(4),
            genre = info?.str("genre"),
            trailer = info?.str("youtube_trailer"),
        )
        val seasons = sortedMapOf<Int, List<Episode>>()
        val eps = json.optJSONObject("episodes")
        if (eps != null) {
            val keys = eps.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val list = eps.optJSONArray(k) ?: continue
                val season = k.toIntOrNull() ?: continue
                seasons[season] = (0 until list.length()).mapNotNull { i ->
                    val o = list.optJSONObject(i) ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    val ei = o.optJSONObject("info")
                    Episode(
                        id = id, season = season,
                        number = o.optString("episode_num").toIntOrNull() ?: (i + 1),
                        title = o.optString("title").trim(),
                        ext = o.str("container_extension") ?: "mp4",
                        image = ei?.url("movie_image"),
                        plot = ei?.str("plot"),
                        durationSecs = ei?.optString("duration_secs")?.toIntOrNull(),
                    )
                }.sortedBy { it.number }
            }
        }
        return SeriesInfo(series, seasons)
    }

    suspend fun vodInfo(acc: Account, streamId: Int): MovieInfo? {
        val json = try { JSONObject(get(acc, "&action=get_vod_info&vod_id=$streamId")) } catch (e: Exception) { return null }
        val i = json.optJSONObject("info") ?: return null
        val backdrop = i.optJSONArray("backdrop_path")?.optString(0)?.takeIf { it.startsWith("http") } ?: i.url("backdrop")
        return MovieInfo(
            plot = i.str("plot") ?: i.str("description"),
            year = (i.str("releasedate") ?: i.str("release_date") ?: i.str("year"))?.take(4),
            genre = i.str("genre"),
            runtime = i.str("duration")?.let { d -> d.split(':').mapNotNull { it.toIntOrNull() }.let { p -> if (p.size >= 2) "${p[0]}h ${p[1]}m".removePrefix("0h ") else d } },
            backdrop = backdrop,
            trailer = i.str("youtube_trailer"),
            director = i.str("director"),
            cast = i.str("cast") ?: i.str("actors"),
        )
    }

    /** The full guide for a catch-up channel, past programmes included (those still kept are marked archived). */
    suspend fun archiveEpg(acc: Account, streamId: Int): List<Programme> {
        val json = try { JSONObject(get(acc, "&action=get_simple_data_table&stream_id=$streamId")) } catch (e: Exception) { return emptyList() }
        val a = json.optJSONArray("epg_listings") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val start = o.optString("start_timestamp").toLongOrNull() ?: return@mapNotNull null
            val end = o.optString("stop_timestamp").toLongOrNull() ?: return@mapNotNull null
            Programme(b64(o.optString("title")), b64(o.optString("description")), start, end, o.optString("has_archive") == "1")
        }.distinctBy { it.start }.sortedBy { it.start }
    }

    suspend fun shortEpg(acc: Account, streamId: Int, limit: Int = 4): List<Programme> {
        val json = try { JSONObject(get(acc, "&action=get_short_epg&stream_id=$streamId&limit=$limit")) } catch (e: Exception) {
            return emptyList()
        }
        val a = json.optJSONArray("epg_listings") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val start = o.optString("start_timestamp").toLongOrNull() ?: return@mapNotNull null
            val end = o.optString("stop_timestamp").toLongOrNull() ?: return@mapNotNull null
            Programme(b64(o.optString("title")), b64(o.optString("description")), start, end)
        }.sortedBy { it.start }
    }

    private fun b64(s: String): String = try {
        String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8).trim()
    } catch (e: Exception) { s }
}
