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

/** Speech inference runs in :caption so a native recognizer failure cannot kill the player process. */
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
            try {
                send(receiver, PREPARING)
                val modelDir = OfflineSpeechModel.prepare(applicationContext, language)
                val translator = LocalCaptionTranslator(if (language == SpeechLanguage.CHINESE) "zh" else "en")
                try {
                    translator.prepare(wifiOnly = false)
                    send(receiver, PROCESSING)
                    transcribeEpisodeAudio(url, modelDir) { speech ->
                        val text = translator.translate(speech.text).trim()
                        if (text.isNotBlank() && text.length <= 1000) send(receiver, CUE, Bundle().apply {
                            putLong("start", speech.startMs); putLong("end", speech.endMs); putString("text", text)
                        })
                    }
                    send(receiver, DONE)
                } finally { translator.close() }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { send(receiver, ERROR) }
        }
        true
    })
    override fun onCreate() {
        super.onCreate()
        // ML Kit's automatic initializer runs only in the main app process.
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
