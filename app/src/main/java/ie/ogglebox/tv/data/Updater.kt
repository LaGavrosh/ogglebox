package ie.ogglebox.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/** A newer build of OggleBox waiting on GitHub. */
data class Update(val build: Int, val url: String, val sizeBytes: Long)

/** Checks GitHub for a newer OggleBox, downloads it and hands it to Android's installer. */
object Updater {
    private const val LATEST = "https://api.github.com/repos/LaGavrosh/ogglebox/releases/latest"

    fun installedBuild(context: Context): Int = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode
    } catch (e: Exception) { 0 }

    suspend fun check(context: Context): Update? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(LATEST).header("User-Agent", Xtream.USER_AGENT).header("Accept", "application/vnd.github+json").build()
        val json = Xtream.http.newCall(req).execute().use { r -> if (!r.isSuccessful) return@withContext null; JSONObject(r.body?.string() ?: return@withContext null) }
        val build = json.optString("tag_name").removePrefix("build-").toIntOrNull() ?: return@withContext null
        val assets = json.optJSONArray("assets") ?: return@withContext null
        val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return@withContext null
        if (build <= installedBuild(context)) null else Update(build, apk.optString("browser_download_url"), apk.optLong("size"))
    }

    suspend fun download(context: Context, u: Update, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, "ogglebox-${u.build}.apk")
        val req = Request.Builder().url(u.url).header("User-Agent", Xtream.USER_AGENT).build()
        Xtream.http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("Download failed (${r.code})")
            val body = r.body ?: throw java.io.IOException("Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: u.sizeBytes
            body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        }
        file
    }

    /** True if Android was asked to show the installer; false if OggleBox first needs permission to install apps. */
    fun install(context: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }
}
