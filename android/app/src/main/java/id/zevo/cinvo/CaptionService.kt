package id.zevo.cinvo

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch


internal class CaptionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val messenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        if (message.what != START) return@Handler false
        val receiver = message.replyTo ?: return@Handler true
        val data = message.data
        val url = data.getString("url").orEmpty()
        val language = SpeechLanguage.entries.firstOrNull { it.name == data.getString("language") }
        if (language == null || !url.startsWith("https://")) { send(receiver, ERROR); return@Handler true }
        val previous = job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            var stage = "speech_model"
            try {
                send(receiver, PREPARING)
                val modelDir = OfflineSpeechModel.prepare(applicationContext, language)
                val translator = LocalCaptionTranslator(if (language == SpeechLanguage.CHINESE) "zh" else "en")
                try {
                    stage = "translation_model"
                    translator.prepare(wifiOnly = false)
                    send(receiver, PROCESSING)
                    stage = "speech_recognition"
                    transcribeEpisodeAudio(url, modelDir) { speech ->
                        stage = "translation_inference"
                        val text = translator.translate(speech.text).trim()
                        if (text.isBlank()) Diagnostics.send(applicationContext, "android_caption_translation_empty_result", mapOf("phase" to "translation_output", "source_language" to language.name))
                        if (text.isNotBlank() && text.length <= 1000) send(receiver, CUE, Bundle().apply {
                            putLong("start", speech.startMs); putLong("end", speech.endMs); putString("text", text)
                        })
                        stage = "speech_recognition"
                    }
                    send(receiver, DONE)
                } finally { translator.close() }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) {
                  val event = when (stage) {
                      "speech_model" -> "android_caption_speech_model_failure"
                      "translation_model" -> "android_caption_translation_model_failure"
                      "translation_inference" -> "android_caption_translation_inference_failure"
                      else -> "android_caption_speech_recognition_failure"
                  }
                  Diagnostics.send(applicationContext, event, mapOf("phase" to stage, "source_language" to language.name))
                  send(receiver, ERROR)
              }
        }
        true
    })
    override fun onCreate() {
        super.onCreate()

        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(applicationContext)
    }
    override fun onBind(intent: Intent?): IBinder = messenger.binder
    override fun onUnbind(intent: Intent?): Boolean { job?.cancel(); return super.onUnbind(intent) }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    private fun send(receiver: Messenger, type: Int, data: Bundle = Bundle()) {
        try { receiver.send(Message.obtain(null, type).apply { this.data = data }) } catch (_: RemoteException) { job?.cancel() }
    }
    companion object {
        const val START = 1; const val PREPARING = 2; const val PROCESSING = 3
        const val CUE = 4; const val DONE = 5; const val ERROR = 6
    }
}
