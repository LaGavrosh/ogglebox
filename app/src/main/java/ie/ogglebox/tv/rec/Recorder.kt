package ie.ogglebox.tv.rec

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ie.ogglebox.tv.R
import ie.ogglebox.tv.data.Prefs
import ie.ogglebox.tv.data.Recording
import ie.ogglebox.tv.data.SeriesRule
import ie.ogglebox.tv.data.Xtream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

const val REC_CHANNEL = "recordings"

/** Where recordings go: the drive with the most free space (a USB stick or drive if one is plugged in). */
object Storage {
    fun dir(context: Context): File {
        val dirs = context.getExternalFilesDirs(null).filterNotNull().ifEmpty { listOf(context.filesDir) }
        val best = dirs.maxByOrNull { it.usableSpace } ?: context.filesDir
        return File(best, "recordings").apply { mkdirs() }
    }
    fun freeGb(context: Context): Double = dir(context).usableSpace / 1_073_741_824.0
}

object Scheduler {
    private fun pending(context: Context, id: String): PendingIntent {
        val i = Intent(context, RecordAlarmReceiver::class.java).putExtra("id", id)
        return PendingIntent.getBroadcast(context, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Record something now, or later. Returns the new recording. */
    fun add(context: Context, title: String, channel: String, streamId: Int, start: Long, end: Long, ruleId: String? = null): Recording {
        val prefs = Prefs(context)
        val id = UUID.randomUUID().toString().take(12)
        val safe = title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "Recording" }.take(60)
        val file = File(Storage.dir(context), "$safe - $id.ts")
        val r = Recording(id, title, channel, streamId, start, end, file.absolutePath, "scheduled", ruleId)
        prefs.addRecording(r)
        arm(context, r)
        return r
    }

    fun arm(context: Context, r: Recording) {
        val now = System.currentTimeMillis() / 1000
        if (r.start <= now + 5) {
            start(context, r.id)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = (r.start - 30) * 1000
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, r.id))
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, r.id))
        }
    }

    fun cancel(context: Context, r: Recording) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(context, r.id))
        if (r.status == "recording") {
            context.startService(Intent(context, RecordingService::class.java).setAction(RecordingService.STOP).putExtra("id", r.id))
        }
    }

    fun start(context: Context, id: String) {
        ContextCompat.startForegroundService(
            context, Intent(context, RecordingService::class.java).setAction(RecordingService.START).putExtra("id", id),
        )
    }

    fun rearmAll(context: Context) {
        val now = System.currentTimeMillis() / 1000
        Prefs(context).recordings.filter { it.status == "scheduled" && it.end > now }.forEach { arm(context, it) }
    }
}

class RecordAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        Scheduler.start(context, id)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Scheduler.rearmAll(context)
            SeriesWorker.enqueue(context)
        }
    }
}

/** Saves a live channel to a file until the programme ends. Keeps going if the stream drops. */
class RecordingService : Service() {
    companion object {
        const val START = "ie.ogglebox.tv.REC_START"
        const val STOP = "ie.ogglebox.tv.REC_STOP"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        val id = intent?.getStringExtra("id")
        when (intent?.action) {
            START -> if (id != null && id !in jobs) begin(id)
            STOP -> if (id != null) { jobs.remove(id)?.cancel(); Prefs(this).updateRecording(id) { it.copy(status = "done", end = System.currentTimeMillis() / 1000) } }
        }
        stopIfIdle()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val n: Notification = NotificationCompat.Builder(this, REC_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("OggleBox is recording")
            .setContentText(if (jobs.size > 1) "${jobs.size} recordings" else "Recording in progress")
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(this, 42, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        if (wake == null) {
            wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ogglebox:rec").apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
            @Suppress("DEPRECATION")
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ogglebox:rec").apply { setReferenceCounted(false); acquire() }
        }
    }

    private fun begin(id: String) {
        val prefs = Prefs(this)
        val rec = prefs.recordings.firstOrNull { it.id == id } ?: return
        val acc = prefs.account ?: return
        prefs.updateRecording(id) { it.copy(status = "recording") }
        jobs[id] = scope.launch {
            val file = File(rec.path).apply { parentFile?.mkdirs() }
            val url = acc.liveUrl(rec.streamId, "ts")
            var wrote = 0L
            try {
                FileOutputStream(file, true).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (isActive && System.currentTimeMillis() / 1000 < rec.end) {
                        try {
                            val req = Request.Builder().url(url).header("User-Agent", Xtream.USER_AGENT).build()
                            Xtream.http.newCall(req).execute().use { resp ->
                                val body = resp.body ?: throw java.io.IOException("empty")
                                val input = body.byteStream()
                                while (isActive && System.currentTimeMillis() / 1000 < rec.end) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    wrote += n
                                }
                            }
                        } catch (e: Exception) {
                            if (!isActive) break
                            delay(3000) // stream dropped: reconnect and keep going
                        }
                    }
                }
                prefs.updateRecording(id) { it.copy(status = if (wrote > 0) "done" else "failed") }
            } catch (e: Exception) {
                prefs.updateRecording(id) { it.copy(status = if (wrote > 0) "done" else "failed") }
            } finally {
                jobs.remove(id)
                stopIfIdle()
            }
        }
    }

    private fun stopIfIdle() {
        if (jobs.isEmpty()) {
            wake?.release(); wake = null
            wifi?.release(); wifi = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        jobs.values.forEach { it.cancel() }
        wake?.release(); wifi?.release()
        super.onDestroy()
    }
}

/** Every 15 minutes: look through the guide for new episodes matching your series recordings. */
class SeriesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        fun enqueue(context: Context) {
            val req = PeriodicWorkRequestBuilder<SeriesWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("series-rec", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        suspend fun check(context: Context, rules: List<SeriesRule>) {
            val prefs = Prefs(context)
            val acc = prefs.account ?: return
            val now = System.currentTimeMillis() / 1000
            for (rule in rules) {
                val guide = runCatching { Xtream.shortEpg(acc, rule.streamId, 20) }.getOrDefault(emptyList())
                guide.filter { it.title.contains(rule.match, ignoreCase = true) && it.end > now && it.start < now + 36 * 3600 }
                    .forEach { p ->
                        val existing = prefs.recordings.any { it.streamId == rule.streamId && it.start == p.start }
                        if (!existing) Scheduler.add(context, p.title, rule.channel, rule.streamId, p.start - 60, p.end + 120, rule.id)
                    }
            }
        }
    }

    override suspend fun doWork(): Result {
        check(applicationContext, Prefs(applicationContext).seriesRules)
        return Result.success()
    }
}

fun createRecordingChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= 26) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(REC_CHANNEL, "Recordings", NotificationManager.IMPORTANCE_LOW))
    }
}
