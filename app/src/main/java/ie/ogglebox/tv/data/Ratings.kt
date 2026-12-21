package ie.ogglebox.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject

/** Scores from IMDb, Rotten Tomatoes and Metacritic, as OMDb passes them on. Any can be missing. */
data class Scores(val imdb: String?, val rotten: String?, val meta: String?) {
    val empty get() = imdb == null && rotten == null && meta == null
}

/** Looks films and series up on OMDb (www.omdbapi.com) with the viewer's own free key. */
object Ratings {
    /** IPTV names often carry junk: "EN - The Matrix (1999) [4K]". Returns a clean title and the year, if any. */
    fun clean(name: String): Pair<String, String?> {
        val year = Regex("""\b(19[2-9]\d|20[0-4]\d)\b""").findAll(name).lastOrNull()?.value
        var t = name
            .replace(Regex("""^\s*(\|[^|]{1,6}\||\[[^\]]{1,6}]|[A-Z]{2,4}\s*[-:|])\s*"""), "")
            .replace(Regex("""[\[(][^\])]*[\])]"""), " ")
            .replace(Regex("""\b(19[2-9]\d|20[0-4]\d)\b"""), " ")
            .replace(Regex("""\b(4K|UHD|FHD|HD|SD|HEVC|x265|H265|MULTI|SUB|DUB)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+[-–|:]\s*$"""), "")
        t = t.replace(Regex("""\s+"""), " ").trim().trim('-', '–', '|', ':').trim()
        return t to year
    }

    suspend fun lookup(key: String, name: String, year: String?, series: Boolean): Scores? = withContext(Dispatchers.IO) {
        val (title, y) = clean(name)
        if (title.isBlank()) return@withContext null
        fun call(withYear: Boolean): JSONObject? {
            val b = "https://www.omdbapi.com/".toHttpUrl().newBuilder()
                .addQueryParameter("apikey", key).addQueryParameter("t", title)
                .addQueryParameter("type", if (series) "series" else "movie")
            if (withYear) (year ?: y)?.let { b.addQueryParameter("y", it) }
            val req = Request.Builder().url(b.build()).header("User-Agent", Xtream.USER_AGENT).build()
            return Xtream.http.newCall(req).execute().use { r ->
                if (r.code == 401) throw XtreamException("Your OMDb key isn't working. Check it in Settings › Ratings.")
                r.body?.string()?.let { runCatching { JSONObject(it) }.getOrNull() }
            }
        }
        val json = call(true)?.takeIf { it.optString("Response") == "True" }
            ?: (if (year != null || y != null) call(false)?.takeIf { it.optString("Response") == "True" } else null)
            ?: return@withContext Scores(null, null, null)
        var imdb = json.optString("imdbRating").takeIf { it.isNotBlank() && it != "N/A" }
        var rt: String? = null; var mc: String? = null
        json.optJSONArray("Ratings")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val v = o.optString("Value")
                when (o.optString("Source")) {
                    "Internet Movie Database" -> imdb = imdb ?: v.substringBefore('/')
                    "Rotten Tomatoes" -> rt = v
                    "Metacritic" -> mc = v.substringBefore('/')
                }
            }
        }
        Scores(imdb, rt, mc)
    }
}
