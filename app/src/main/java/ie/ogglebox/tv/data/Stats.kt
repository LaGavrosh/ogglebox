package ie.ogglebox.tv.data

import ie.ogglebox.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Once a day, says an anonymous "hello" to the OTB counter: this box's random id and the app version.
 * The counter works out the country itself. Nothing about the viewer, their logins or what they watch is sent.
 * Off in Settings › Privacy.
 */
object Stats {
    suspend fun hello(prefs: Prefs, version: String) = withContext(Dispatchers.IO) {
        val url = BuildConfig.STATS_URL
        if (url.isBlank() || !prefs.shareStats) return@withContext
        val today = System.currentTimeMillis() / 86_400_000
        if (prefs.lastPingDay == today) return@withContext
        val body = JSONObject().put("id", prefs.installId).put("v", version).toString().toRequestBody("application/json".toMediaType())
        runCatching {
            Xtream.http.newCall(Request.Builder().url("$url/ping").post(body).build()).execute().use { r ->
                if (r.isSuccessful) prefs.lastPingDay = today
            }
        }
    }
}
