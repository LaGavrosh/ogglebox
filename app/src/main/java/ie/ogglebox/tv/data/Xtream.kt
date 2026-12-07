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
}

data class UserInfo(val active: Boolean, val status: String, val expires: Long?, val maxConnections: Int)
data class Category(val id: String, val name: String)

data class Channel(
    val streamId: Int, val num: Int, val name: String, val icon: String?, val categoryId: String?,
    val quality: String? = null, val qrank: Int = 2,
)

data class Movie(val streamId: Int, val name: String, val poster: String?, val categoryId: String?, val ext: String, val rating: String?)

data class Series(val seriesId: Int, val name: String, val cover: String?, val categoryId: String?, val plot: String?, val backdrop: String? = null, val year: String? = null, val rating: String? = null)

data class Episode(
    val id: String, val season: Int, val number: Int, val title: String, val ext: String,
    val image: String?, val plot: String?, val durationSecs: Int?,
)

data class SeriesInfo(val series: Series, val seasons: Map<Int, List<Episode>>)

/** Times are epoch seconds. */
data class Programme(val title: String, val description: String, val start: Long, val end: Long) {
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

    const val USER_AGENT = "OggleBox/1.0 (Android TV)"

    private suspend fun get(acc: Account, params: String): String = withContext(Dispatchers.IO) {
        val url = "${acc.base}/player_api.php?username=${enc(acc.username)}&password=${enc(acc.password)}$params"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw XtreamException("The server replied with error ${r.code}.")
            r.body?.string() ?: throw XtreamException("The server sent an empty reply.")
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
                Channel(id, o.optString("num").toIntOrNull() ?: (i + 1), o.optString("name").trim(), o.url("stream_icon"), o.str("category_id"))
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
                Movie(id, o.optString("name").trim(), o.url("stream_icon"), o.str("category_id"),
                    o.str("container_extension") ?: "mp4", o.str("rating"))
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
                    (o.str("releaseDate") ?: o.str("release_date"))?.take(4), o.str("rating")?.takeIf { it != "0" })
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
