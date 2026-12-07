package ie.ogglebox.tv.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Something you can pick back up: a film, an episode or a recording. */
data class Resume(
    val key: String,
    val kind: String, // "movie" | "episode" | "recording"
    val title: String,
    val subtitle: String,
    val image: String?,
    val ref: String, // movie: "id|ext"  episode: "seriesId|episodeId|ext|season|number"  recording: file path
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val progress: Float get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    val finished: Boolean get() = durationMs > 0 && positionMs > durationMs * 0.95
    fun toJson() = JSONObject().put("key", key).put("kind", kind).put("title", title).put("subtitle", subtitle)
        .put("image", image ?: "").put("ref", ref).put("pos", positionMs).put("dur", durationMs).put("at", updatedAt)
    companion object {
        fun from(o: JSONObject) = Resume(
            o.optString("key"), o.optString("kind"), o.optString("title"), o.optString("subtitle"),
            o.optString("image").ifBlank { null }, o.optString("ref"), o.optLong("pos"), o.optLong("dur"), o.optLong("at"),
        )
    }
}

data class Recording(
    val id: String,
    val title: String,
    val channel: String,
    val streamId: Int,
    val start: Long, // epoch seconds
    val end: Long,
    val path: String,
    val status: String, // "scheduled" | "recording" | "done" | "failed"
    val ruleId: String? = null,
) {
    fun toJson() = JSONObject().put("id", id).put("title", title).put("channel", channel).put("streamId", streamId)
        .put("start", start).put("end", end).put("path", path).put("status", status).put("ruleId", ruleId ?: "")
    companion object {
        fun from(o: JSONObject) = Recording(
            o.optString("id"), o.optString("title"), o.optString("channel"), o.optInt("streamId"),
            o.optLong("start"), o.optLong("end"), o.optString("path"), o.optString("status"),
            o.optString("ruleId").ifBlank { null },
        )
    }
}

/** "Record every episode of X on channel Y." */
data class SeriesRule(val id: String, val streamId: Int, val channel: String, val match: String) {
    fun toJson() = JSONObject().put("id", id).put("streamId", streamId).put("channel", channel).put("match", match)
    companion object {
        fun from(o: JSONObject) = SeriesRule(o.optString("id"), o.optInt("streamId"), o.optString("channel"), o.optString("match"))
    }
}

/** Everything OggleBox keeps on the Shield. Logins never leave the device. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("ogglebox", Context.MODE_PRIVATE)

    var account: Account?
        get() {
            val s = sp.getString("server", null) ?: return null
            val u = sp.getString("username", null) ?: return null
            val p = sp.getString("password", null) ?: return null
            return Account(s, u, p)
        }
        set(v) {
            sp.edit().apply {
                if (v == null) { remove("server"); remove("username"); remove("password") }
                else { putString("server", v.server); putString("username", v.username); putString("password", v.password) }
            }.apply()
        }

    var maxConnections: Int
        get() = sp.getInt("maxConnections", 1)
        set(v) = sp.edit().putInt("maxConnections", v).apply()

    private fun ints(key: String) = sp.getString(key, "")!!.split(',').mapNotNull { it.toIntOrNull() }
    private fun putInts(key: String, v: Collection<Int>) = sp.edit().putString(key, v.joinToString(",")).apply()
    private fun strings(key: String): Set<String> = sp.getStringSet(key, null)?.toSet() ?: emptySet()

    var favourites: Set<Int>
        get() = ints("favourites").toSet()
        set(v) = putInts("favourites", v)

    var recentChannels: List<Int>
        get() = ints("recentChannels")
        set(v) = putInts("recentChannels", v)

    var preferHls: Boolean
        get() = sp.getBoolean("preferHls", false)
        set(v) = sp.edit().putBoolean("preferHls", v).apply()

    // ---- Tidy channel list ----
    var hiddenCategories: Set<String>
        get() = strings("hiddenCategories")
        set(v) = sp.edit().putStringSet("hiddenCategories", v).apply()

    var tidyApplied: Boolean
        get() = sp.getBoolean("tidyApplied", false)
        set(v) = sp.edit().putBoolean("tidyApplied", v).apply()

    var homeFirst: Boolean
        get() = sp.getBoolean("homeFirst", true)
        set(v) = sp.edit().putBoolean("homeFirst", v).apply()

    /** How many times in a row each channel failed to play. Three strikes and it's tucked away. */
    var deadCounts: Map<Int, Int>
        get() = sp.getString("deadCounts", "")!!.split(',').mapNotNull {
            val kv = it.split(':'); val k = kv.getOrNull(0)?.toIntOrNull(); val v = kv.getOrNull(1)?.toIntOrNull()
            if (k != null && v != null) k to v else null
        }.toMap()
        set(v) = sp.edit().putString("deadCounts", v.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()

    // ---- Lists stored as JSON ----
    private fun <T> list(key: String, read: (JSONObject) -> T): List<T> {
        val a = try { JSONArray(sp.getString(key, "[]")) } catch (e: Exception) { JSONArray() }
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(read) }
    }
    private fun putList(key: String, items: List<JSONObject>) {
        val a = JSONArray(); items.forEach { a.put(it) }
        sp.edit().putString(key, a.toString()).apply()
    }

    var resumes: List<Resume>
        get() = list("resumes", Resume::from)
        set(v) = putList("resumes", v.sortedByDescending { it.updatedAt }.take(60).map { it.toJson() })

    var recordings: List<Recording>
        get() = list("recordings", Recording::from)
        set(v) = putList("recordings", v.map { it.toJson() })

    var seriesRules: List<SeriesRule>
        get() = list("seriesRules", SeriesRule::from)
        set(v) = putList("seriesRules", v.map { it.toJson() })

    @Synchronized
    fun updateRecording(id: String, change: (Recording) -> Recording?) {
        recordings = recordings.mapNotNull { if (it.id == id) change(it) else it }
    }

    @Synchronized
    fun addRecording(r: Recording) {
        recordings = recordings.filter { it.id != r.id } + r
    }
}
