package id.zevo.cinvo

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import java.util.concurrent.TimeUnit



internal object Diagnostics {
    internal val allowed = setOf("android_crash", "android_caption_failure", "android_video_failure", "android_shortmax_video_failure", "android_netshort_video_failure", "android_flickreels_video_failure", "android_reelshort_video_failure", "android_reelshort_client_fetch_failure", "android_moboreels_video_failure", "android_sereal_video_failure", "android_image_failure", "android_caption_speech_model_failure", "android_caption_speech_recognition_failure", "android_caption_translation_model_failure", "android_caption_translation_inference_failure", "android_caption_translation_empty_result", "android_subtitle_track_failure", "android_wetv_video_failure")
    internal val stages = setOf("source", "player", "first_frame", "web_page", "quality", "login")
    @Volatile private var installed = false
    @Volatile private var appContext: Context? = null
    private val lock = Any()

    @Synchronized fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences("cinvo_diagnostics", Context.MODE_PRIVATE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try { prefs.edit().putBoolean("pending_crash", true).putString("pending_crash_version",currentReportVersion()).commit() } catch (_: Exception) { }
            previous?.uncaughtException(thread, throwable)
        }
        if (prefs.getBoolean("pending_crash", false)) send(app, "android_crash", reportVersion=prefs.getString("pending_crash_version",null) ?: "0.0-unknown")
        else if (pending(app).isNotEmpty()) schedule(app)
    }
    fun reelshortClientFetchFailure() { appContext?.let { send(it, "android_reelshort_client_fetch_failure") } }
    fun videoFailure(context: Context, provider: String, errorCode: String = "", phase: String = "player") {
        val event = when(provider) {
            "shortmax" -> "android_shortmax_video_failure"
            "netshort" -> "android_netshort_video_failure"
            "flickreels" -> "android_flickreels_video_failure"
            "reelshort" -> "android_reelshort_video_failure"
            "moboreels" -> "android_moboreels_video_failure"
            "sereal" -> "android_sereal_video_failure"
            "wetv" -> "android_wetv_video_failure"
            else -> "android_video_failure"
        }
        val stage=when(phase) { "load_playback" -> "source"; "player_error" -> "player"; "frame_watchdog" -> "first_frame"; "web_page" -> "web_page"; "quality" -> "quality"; "login" -> "login"; else -> "player" }
        send(context, event, mapOf("stage" to stage))
    }
    internal fun reportVersion(version:String, debug:Boolean):String {
        val base=version.takeIf { it.matches(Regex("^[0-9]{1,4}(?:\\.[0-9]{1,4}){1,3}(?:[-+][A-Za-z0-9.-]{1,12})?$")) } ?: return "0.0-unknown"
        return base + (if(base.contains('-') || base.contains('+')) "." else "-") + if(debug) "debug" else "release"
    }
    private fun currentReportVersion() = reportVersion(BuildConfig.VERSION_NAME,BuildConfig.DEBUG)
    fun send(context: Context, event: String, details: Map<String, String> = emptyMap(), reportVersion:String = currentReportVersion()) {
        if (event !in allowed) return
        val stage=details["stage"]?.takeIf { event.contains("video_failure") && it in stages }
        val entry=if(stage==null) event else "$event|$stage"
        val app=context.applicationContext
        val shouldSchedule = synchronized(lock) {
            val prefs=app.getSharedPreferences("cinvo_diagnostics",Context.MODE_PRIVATE)
            val events=prefs.getStringSet("pending",emptySet()).orEmpty().toMutableSet()
            val recentlyDelivered=System.currentTimeMillis()-prefs.getLong("last_$entry",0L)<60*60*1000L
            if (entry in events) false
            else if (recentlyDelivered) { if(event=="android_crash") prefs.edit().remove("pending_crash").commit(); false }
            else { events.add(entry);prefs.edit().putStringSet("pending",events).putString("version_$entry",reportVersion).commit();true }
        }
        if(shouldSchedule) schedule(app)
    }
    internal fun reportPayload(event:String,stage:String?,version:String):ByteArray {
        val payload=JSONObject().put("event",event).put("version",version)
        if(stage!=null) payload.put("stage",stage)
        return payload.toString().toByteArray(Charsets.UTF_8)
    }
    internal fun pending(context:Context):Set<String> = synchronized(lock) {
        context.getSharedPreferences("cinvo_diagnostics",Context.MODE_PRIVATE).getStringSet("pending",emptySet()).orEmpty().filter{ entry -> val parts=entry.split('|');parts.size<=2 && parts[0] in allowed && (parts.size==1 || (parts[0].contains("video_failure") && parts[1] in stages)) }.toSet()
    }
    internal fun pendingVersion(context:Context,entry:String):String = synchronized(lock) {
        context.getSharedPreferences("cinvo_diagnostics",Context.MODE_PRIVATE).getString("version_$entry",null) ?: "0.0-unknown"
    }
    internal fun delivered(context:Context,event:String) = synchronized(lock) {
        val prefs=context.getSharedPreferences("cinvo_diagnostics",Context.MODE_PRIVATE)
        val events=prefs.getStringSet("pending",emptySet()).orEmpty().toMutableSet();events.remove(event)
        val edit=prefs.edit().putStringSet("pending",events).putLong("last_$event",System.currentTimeMillis()).remove("version_$event")
        if(event=="android_crash")edit.remove("pending_crash").remove("pending_crash_version")
        edit.commit();Unit
    }
    private fun schedule(context:Context) {
        val request=OneTimeWorkRequestBuilder<ReportRetryWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
        try { WorkManager.getInstance(context).enqueueUniqueWork("cinvo-categorized-reports",ExistingWorkPolicy.APPEND_OR_REPLACE,request) } catch (_:Exception) {                                                         }
    }
}


class ReportRetryWorker(context:Context,params:WorkerParameters):Worker(context,params) {
    override fun doWork(): Result {
        var retry=false
        for(entry in Diagnostics.pending(applicationContext)) {
            val parts=entry.split('|')
            val event=parts[0]
            val stage=parts.getOrNull(1)
            if(isStopped) return Result.retry()
            var connection:HttpURLConnection?=null
            try {
                connection=(URL("https://cinvo.zevo.biz.id/api/v1/client-report").openConnection() as HttpURLConnection).apply {
                    requestMethod="POST";connectTimeout=5000;readTimeout=20000;instanceFollowRedirects=false;doOutput=true
                    setRequestProperty("Content-Type","application/json")
                }
                connection.outputStream.use { it.write(Diagnostics.reportPayload(event,stage,Diagnostics.pendingVersion(applicationContext,entry))) }
                if(connection.responseCode==202 || connection.responseCode==429) Diagnostics.delivered(applicationContext,entry) else retry=true
            } catch (_:Exception) { retry=true } finally { connection?.disconnect() }
        }
        return if(retry || Diagnostics.pending(applicationContext).isNotEmpty()) Result.retry() else Result.success()
    }
}
