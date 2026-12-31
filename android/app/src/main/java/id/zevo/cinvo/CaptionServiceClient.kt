package id.zevo.cinvo

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

internal sealed interface CaptionEvent {
    data object Preparing : CaptionEvent
    data object Processing : CaptionEvent
    data object TranslationModel : CaptionEvent
    data class Progress(val current:Long,val total:Long) : CaptionEvent
    data class LanguageDetected(val language: String) : CaptionEvent
    data class Cue(val value: GeneratedCaption) : CaptionEvent
    data object Done : CaptionEvent
    data class Error(val reason: String = "service") : CaptionEvent
}

internal fun captionsFromService(context: Context, url: String, language: SpeechLanguage, targetLanguage: String = "id", spokenLanguage: String = "auto") = callbackFlow {
    val receiver = Messenger(Handler(Looper.getMainLooper()) { message ->
        when (message.what) {
            CaptionService.PREPARING -> trySend(CaptionEvent.Preparing)
            CaptionService.PROCESSING -> trySend(CaptionEvent.Processing)
            CaptionService.LANGUAGE_DETECTED -> trySend(CaptionEvent.LanguageDetected(message.data.getString("language").orEmpty()))
            CaptionService.TRANSLATION_MODEL -> trySend(CaptionEvent.TranslationModel)
            CaptionService.PROGRESS -> trySend(CaptionEvent.Progress(message.data.getLong("current"),message.data.getLong("total")))
            CaptionService.CUE -> trySend(CaptionEvent.Cue(GeneratedCaption(message.data.getLong("start"),message.data.getLong("end"),message.data.getString("text").orEmpty())))
            CaptionService.DONE -> { trySend(CaptionEvent.Done); close() }
            CaptionService.ERROR -> { trySend(CaptionEvent.Error(message.data.getString("reason") ?: "service")); close() }
        }
        true
    })
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) { trySend(CaptionEvent.Error()); close(); return }
            try {
                Messenger(binder).send(Message.obtain(null, CaptionService.START).apply {
                    replyTo = receiver
                    data = Bundle().apply { putString("url", url); putString("language", language.name); putString("targetLanguage", targetLanguage); putString("spokenLanguage", spokenLanguage) }
                })
            } catch (_: Exception) { trySend(CaptionEvent.Error()); close() }
        }
        override fun onServiceDisconnected(name: ComponentName?) { trySend(CaptionEvent.Error()); close() }
        override fun onBindingDied(name: ComponentName?) { trySend(CaptionEvent.Error()); close() }
        override fun onNullBinding(name: ComponentName?) { trySend(CaptionEvent.Error()); close() }
    }
    val intent=Intent(context, CaptionService::class.java)


    try { context.startService(intent) } catch (_: Exception) { }
    val bound = try { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) } catch (_: Exception) { false }
    if (!bound) { try { context.stopService(intent) } catch (_: Exception) { };trySend(CaptionEvent.Error()); close() }
    awaitClose { if (bound) try { context.unbindService(connection) } catch (_: IllegalArgumentException) { } }
}

internal fun removeSpeechModel(context: Context, language: SpeechLanguage) = callbackFlow {
    val receiver = Messenger(Handler(Looper.getMainLooper()) { message ->
        when (message.what) {
            CaptionService.DONE -> { trySend(true); close() }
            CaptionService.ERROR -> { trySend(false); close() }
        }
        true
    })
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) { trySend(false); close(); return }
            try { Messenger(binder).send(Message.obtain(null, CaptionService.REMOVE_MODEL).apply {
                replyTo = receiver; data = Bundle().apply { putString("language", language.name) }
            }) } catch (_: Exception) { trySend(false); close() }
        }
        override fun onServiceDisconnected(name: ComponentName?) { trySend(false); close() }
        override fun onBindingDied(name: ComponentName?) { trySend(false); close() }
        override fun onNullBinding(name: ComponentName?) { trySend(false); close() }
    }
    val intent = Intent(context, CaptionService::class.java)
    val bound = try { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) } catch (_: Exception) { false }
    if (!bound) { trySend(false); close() }
    awaitClose { if (bound) try { context.unbindService(connection) } catch (_: IllegalArgumentException) { } }
}
