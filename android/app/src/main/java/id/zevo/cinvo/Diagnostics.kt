package id.zevo.cinvo

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors


internal object Diagnostics {
    private val executor = Executors.newSingleThreadExecutor()
    private val allowed = setOf("android_crash", "android_video_failure", "android_shortmax_video_failure", "android_netshort_video_failure", "android_flickreels_video_failure", "android_reelshort_video_failure", "android_reelshort_client_fetch_failure", "android_moboreels_video_failure", "android_sereal_video_failure", "android_image_failure", "android_caption_speech_model_failure", "android_caption_speech_recognition_failure", "android_caption_translation_model_failure", "android_caption_translation_inference_failure", "android_caption_translation_empty_result", "android_subtitle_track_failure")
    @Volatile private var installed = false
    @Volatile private var appContext: Context? = null

    @Synchronized fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences("cinvo_diagnostics", Context.MODE_PRIVATE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val frames = throwable.stackTrace.take(8).joinToString(";") { frame ->
                    frame.className.substringAfterLast('.') + "." + frame.methodName + ":" + frame.lineNumber
                }.take(900)
                prefs.edit().putBoolean("pending_crash", true)
                    .putString("pending_crash_type", throwable.javaClass.simpleName.take(80))
                    .putString("pending_crash_stack", frames).commit()
            } catch (_: Exception) { }
            previous?.uncaughtException(thread, throwable)
        }
        if (prefs.getBoolean("pending_crash", false)) send(app, "android_crash", mapOf(
            "crash_type" to prefs.getString("pending_crash_type", "unknown").orEmpty(),
            "stack_trace" to prefs.getString("pending_crash_stack", "").orEmpty()
        ))
    }

    fun reelshortClientFetchFailure() {
        appContext?.let { send(it, "android_reelshort_client_fetch_failure") }
    }

    fun videoFailure(context: Context, provider: String, errorCode: String = "", phase: String = "player") {
        val event = when(provider) {
            "shortmax" -> "android_shortmax_video_failure"
            "netshort" -> "android_netshort_video_failure"
            "flickreels" -> "android_flickreels_video_failure"
            "reelshort" -> "android_reelshort_video_failure"
            "moboreels" -> "android_moboreels_video_failure"
            "sereal" -> "android_sereal_video_failure"
            else -> "android_video_failure"
        }
        send(context, event, mapOf("provider" to provider, "error_code" to errorCode, "phase" to phase))
    }

    fun send(context: Context, event: String, details: Map<String, String> = emptyMap()) {
        if (event !in allowed) return
        val app = context.applicationContext
        val version = try { app.packageManager.getPackageInfo(app.packageName, 0).versionName.orEmpty() } catch (_: Exception) { "unknown" }
        val diagnostic = JSONObject()
            .put("app_version", version.take(40))
            .put("android_api", Build.VERSION.SDK_INT.toString())
            .put("manufacturer", Build.MANUFACTURER.take(60))
            .put("device_model", Build.MODEL.take(80))
        details.forEach { (key, value) ->
            if (key in setOf("provider", "phase", "error_code", "http_status", "playback_state", "track_count", "subtitle_count", "source_language", "network_type", "crash_type", "stack_trace")) diagnostic.put(key, value.take(120))
        }
        val payload = JSONObject().put("event", event).put("diagnostic", diagnostic)
        executor.execute {
            val prefs = app.getSharedPreferences("cinvo_diagnostics", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - prefs.getLong("last_$event", 0L) < 5 * 60 * 1000L) return@execute
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("https://cinvo.zevo.biz.id/api/v1/client-report").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 5000; readTimeout = 5000; instanceFollowRedirects = false; doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                if (status == 202 || status == 429) {
                    val edit = prefs.edit().putLong("last_$event", now)
                    if (event == "android_crash") edit.remove("pending_crash").remove("pending_crash_type").remove("pending_crash_stack")
                    edit.apply()
                }
            } catch (_: Exception) {                                                    }
            finally { connection?.disconnect() }
        }
    }
}
