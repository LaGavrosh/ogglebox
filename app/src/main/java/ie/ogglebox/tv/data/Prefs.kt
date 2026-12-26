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

/** Someone in the house. Each profile has its own Carry on watching, favourites and recent channels. */
data class Profile(val id: String, val name: String, val colour: Int) {
    fun toJson() = JSONObject().put("id", id).put("name", name).put("colour", colour)
    companion object { fun from(o: JSONObject) = Profile(o.optString("id"), o.optString("name"), o.optInt("colour")) }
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

    // ---- Profiles ----
    var profiles: List<Profile>
        get() = list("profiles", Profile::from)
        set(v) = putList("profiles", v.map { it.toJson() })

    var profileId: String
        get() = sp.getString("profile", null) ?: ensureProfile()
        set(v) = sp.edit().putString("profile", v).apply()

    /** First run after the update: make one profile and move the existing history into it. */
    @Synchronized
    private fun ensureProfile(): String {
        val existing = profiles
        if (existing.isNotEmpty()) return existing.first().id.also { sp.edit().putString("profile", it).apply() }
        val p = Profile("p1", "Me", 0)
        profiles = listOf(p)
        sp.edit().apply {
            sp.getString("favourites", null)?.let { putString("favourites_p1", it) }
            sp.getString("recentChannels", null)?.let { putString("recentChannels_p1", it) }
            sp.getString("resumes", null)?.let { putString("resumes_p1", it) }
            putString("profile", "p1")
        }.apply()
        return "p1"
    }
    private fun pk(key: String) = "${key}_$profileId"

    var showContinueRow: Boolean
        get() = sp.getBoolean(pk("showContinue"), true)
        set(v) = sp.edit().putBoolean(pk("showContinue"), v).apply()

    private fun ints(key: String) = sp.getString(key, "")!!.split(',').mapNotNull { it.toIntOrNull() }
    private fun putInts(key: String, v: Collection<Int>) = sp.edit().putString(key, v.joinToString(",")).apply()
    private fun strings(key: String): Set<String> = sp.getStringSet(key, null)?.toSet() ?: emptySet()

    /** My List, per profile, newest first. */
    var myList: List<Saved>
        get() = runCatching { org.json.JSONArray(sp.getString(pk("myList"), "[]")).let { a -> (0 until a.length()).map { Saved.from(a.getJSONObject(it)) } } }.getOrDefault(emptyList())
        set(v) = sp.edit().putString(pk("myList"), org.json.JSONArray().apply { v.forEach { put(it.json()) } }.toString()).apply()

    var tmdbKey: String?
        get() = sp.getString("tmdbKey", null)?.takeIf { it.isNotBlank() }
        set(v) = sp.edit().putString("tmdbKey", v?.trim()).apply()

    var favourites: Set<Int>
        get() = ints(pk("favourites")).toSet()
        set(v) = putInts(pk("favourites"), v)

    var recentChannels: List<Int>
        get() = ints(pk("recentChannels"))
        set(v) = putInts(pk("recentChannels"), v)

    /** Send Dolby/surround untouched to an amplifier (volume then can't be changed by the Shield). */
    var surround: Boolean
        get() = sp.getBoolean("surround", false)
        set(v) = sp.edit().putBoolean("surround", v).apply()

    /** A random number for this box, made up on first run: lets the counter tell boxes apart without knowing whose. */
    val installId: String
        get() = sp.getString("installId", null) ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString("installId", it).apply() }
    var shareStats: Boolean
        get() = sp.getBoolean("shareStats", true)
        set(v) = sp.edit().putBoolean("shareStats", v).apply()
    var lastPingDay: Long
        get() = sp.getLong("lastPingDay", 0L)
        set(v) = sp.edit().putLong("lastPingDay", v).apply()

    /** Sound: 0 Original, 1 Smart (levelled), 2 Night. */
    var soundMode: Int
        get() = sp.getInt("soundMode", 1)
        set(v) = sp.edit().putInt("soundMode", v).apply()
    /** The loudness every programme is steered to, in LUFS. */
    var targetLufs: Int
        get() = sp.getInt("targetLufs", -18)
        set(v) = sp.edit().putInt("targetLufs", v).apply()
    var speaker: Int
        get() = sp.getInt("speaker", 0)
        set(v) = sp.edit().putInt("speaker", v).apply()
    /** Auto night mode: 0 off, otherwise an index into the night-hours choices. */
    var autoNight: Int
        get() = sp.getInt("autoNight", 0)
        set(v) = sp.edit().putInt("autoNight", v).apply()
    var lipSyncMs: Int
        get() = sp.getInt("lipSyncMs", 0)
        set(v) = sp.edit().putInt("lipSyncMs", v).apply()
    /** Remembered loudness per channel / film: "key=lufs" lines. */
    var soundMemory: Map<String, Float>
        get() = sp.getString("soundMemory", "").orEmpty().lines().mapNotNull { l -> l.split('=').takeIf { it.size == 2 }?.let { k -> k[1].toFloatOrNull()?.let { k[0] to it } } }.toMap()
        set(v) = sp.edit().putString("soundMemory", v.entries.take(400).joinToString("\n") { "${it.key}=${"%.1f".format(java.util.Locale.US, it.value)}" }).apply()
    var clearDialogue: Boolean
        get() = sp.getBoolean("clearDialogue", true)
        set(v) = sp.edit().putBoolean("clearDialogue", v).apply()

    /** The viewer's own OMDb key, for IMDb / Rotten Tomatoes / Metacritic scores. */
    var omdbKey: String?
        get() = sp.getString("omdbKey", null)?.takeIf { it.isNotBlank() }
        set(v) = sp.edit().putString("omdbKey", v?.trim()).apply()

    /** The server's time zone, needed to ask for catch-up at the right time. */
    var serverTz: String?
        get() = sp.getString("serverTz", null)
        set(v) = sp.edit().putString("serverTz", v).apply()

    /** Where each series' intro ends (seconds), learnt from the first Skip intro. */
    fun introEnd(seriesId: String): Int? = sp.getInt("intro.$seriesId", -1).takeIf { it > 0 }
    fun setIntroEnd(seriesId: String, secs: Int) = sp.edit().putInt("intro.$seriesId", secs).apply()

    /** Cached scores: "imdb|rotten|meta|epochDay" per title. */
    fun scores(key: String): String? = sp.getString("score.$key", null)
    fun setScores(key: String, v: String) = sp.edit().putString("score.$key", v).apply()

    /** Artwork for the screensaver: "title\u0001url" lines. */
    var dreamArt: List<Pair<String, String>>
        get() = sp.getString("dreamArt", "").orEmpty().lines().mapNotNull { l -> l.split('\u0001').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        set(v) = sp.edit().putString("dreamArt", v.take(60).joinToString("\n") { "${it.first.replace('\n', ' ')}\u0001${it.second}" }).apply()

    /** When the app was last put in the background, and the live channel that was on (or -1). */
    var leftAt: Long
        get() = sp.getLong("leftAt", 0L)
        set(v) = sp.edit().putLong("leftAt", v).apply()
    var leftChannel: Int
        get() = sp.getInt("leftChannel", -1)
        set(v) = sp.edit().putInt("leftChannel", v).apply()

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

    /** Your own names for channel groups (group id -> name). */
    var groupNames: Map<String, String>
        get() = try {
            val o = JSONObject(sp.getString("groupNames", "{}")!!)
            o.keys().asSequence().associateWith { o.optString(it) }
        } catch (e: Exception) { emptyMap() }
        set(v) = sp.edit().putString("groupNames", JSONObject(v as Map<*, *>).toString()).apply()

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
        get() = list(pk("resumes"), Resume::from)
        set(v) = putList(pk("resumes"), v.sortedByDescending { it.updatedAt }.take(60).map { it.toJson() })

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
