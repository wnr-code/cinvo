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
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch


internal class CaptionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var bound = false
    @Volatile private var downloadReceiver: Messenger? = null
    private val downloads = mutableMapOf<SpeechLanguage, Deferred<java.io.File>>()
    private val messenger = Messenger(Handler(Looper.getMainLooper()) { message ->
        if (message.what != START && message.what != REMOVE_MODEL) return@Handler false
        val receiver = message.replyTo ?: return@Handler true
        val data = message.data
        if (message.what == REMOVE_MODEL) {
            val model = SpeechLanguage.entries.firstOrNull { it.name == data.getString("language") }
            if (model == null) { send(receiver, ERROR); return@Handler true }
            val previous = job
            previous?.cancel()
            val download = downloads.remove(model)
            download?.cancel()
            job = scope.launch {
                try {
                    previous?.join(); download?.join()
                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                        val root = java.io.File(applicationContext.filesDir, "speech-models")
                        listOf(model.archive, model.archive + ".partial", model.archive + ".partial.zip", model.archive + ".sha256").forEach { name ->
                            val file = java.io.File(root, name)
                            check(!file.exists() || file.deleteRecursively())
                        }
                    }
                    send(receiver, DONE)
                } catch (cancelled: CancellationException) { throw cancelled }
                  catch (_: Exception) { send(receiver, ERROR) }
            }
            return@Handler true
        }
        val url = data.getString("url").orEmpty()
        val language = SpeechLanguage.entries.firstOrNull { it.name == data.getString("language") }
        val targetLanguage = data.getString("targetLanguage").orEmpty()
        val spokenLanguage = data.getString("spokenLanguage") ?: "auto"
        val supported = com.google.mlkit.nl.translate.TranslateLanguage.getAllLanguages()
        if (language == null || targetLanguage !in supported || (spokenLanguage != "auto" && spokenLanguage !in supported) || !url.startsWith("https://")) { send(receiver, ERROR); return@Handler true }
        downloadReceiver = receiver
        val previous = job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            var stage = "speech_model"
            try {
                send(receiver, PREPARING)
                val modelDir = modelDownload(language).await()
                stage = "audio"
                var translator: LocalCaptionTranslator? = null
                var activeSource = ""
                try {
                    send(receiver, PROCESSING)
                    transcribeEpisodeAudio(url, modelDir, language, spokenLanguage) { speech ->
                        val source = when (language) {
                            SpeechLanguage.CHINESE -> "zh"
                            SpeechLanguage.ENGLISH -> "en"
                            SpeechLanguage.AUTO -> speech.language.orEmpty()
                        }
                        if (source !in supported) { stage = "unsupported_language"; error("unsupported_language") }
                        if (source != activeSource) {
                            translator?.close(); translator = null
                            send(receiver, TRANSLATION_MODEL)
                            stage = "translation_model"
                            val fresh = LocalCaptionTranslator(source, targetLanguage)
                            translator = fresh
                            fresh.prepare(wifiOnly = false)
                            activeSource = source
                            stage = "audio"
                            send(receiver, LANGUAGE_DETECTED, Bundle().apply { putString("language", source) })
                        }
                        stage = "translation"
                        val text = translator!!.translate(speech.text).trim()
                        stage = "audio"
                        if (text.isNotBlank() && text.length <= 1000) send(receiver, CUE, Bundle().apply {
                            putLong("start", speech.startMs); putLong("end", speech.endMs); putString("text", text)
                        })
                    }
                    send(receiver, DONE)
                } finally { translator?.close() }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) {
                  val event = when (stage) {
                      "speech_model" -> "android_caption_speech_model_failure"
                      "translation_model" -> "android_caption_translation_model_failure"
                      "translation" -> "android_caption_translation_inference_failure"
                      else -> "android_caption_speech_recognition_failure"
                  }
                  Diagnostics.send(applicationContext, event)
                  send(receiver, ERROR, Bundle().apply { putString("reason", stage) })
              }
        }
        true
    })
    override fun onCreate() {
        super.onCreate()

        com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(applicationContext)
    }
    private fun modelDownload(language: SpeechLanguage): Deferred<java.io.File> {
        downloads[language]?.let { if (!it.isCancelled) return it }
        val download = scope.async(Dispatchers.IO) {
            OfflineSpeechModel.prepare(applicationContext, language) { current,total ->
                downloadReceiver?.let { target -> send(target, PROGRESS, Bundle().apply { putLong("current",current);putLong("total",total) }) }
            }
        }
        downloads[language] = download
        download.invokeOnCompletion {
            Handler(Looper.getMainLooper()).post {
                if (download.isCancelled) downloads.remove(language,download)
                if (!bound && downloads.values.none { it.isActive }) stopSelf()
            }
        }
        return download
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int = START_NOT_STICKY
    override fun onBind(intent: Intent?): IBinder { bound=true;return messenger.binder }
    override fun onUnbind(intent: Intent?): Boolean {
        bound=false;downloadReceiver=null;job?.cancel()
        if(downloads.values.none { it.isActive }) stopSelf()
        return false
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    private fun send(receiver: Messenger, type: Int, data: Bundle = Bundle()) {
        try { receiver.send(Message.obtain(null, type).apply { this.data = data }) } catch (_: RemoteException) { job?.cancel() }
    }
    companion object {
        const val START = 1; const val PREPARING = 2; const val PROCESSING = 3
        const val CUE = 4; const val DONE = 5; const val ERROR = 6; const val PROGRESS = 7; const val TRANSLATION_MODEL = 8; const val REMOVE_MODEL = 9; const val LANGUAGE_DETECTED = 10
    }
}
