package id.zevo.cinvo

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await


internal class LocalCaptionTranslator(sourceLanguage: String) : AutoCloseable {
    private val client = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(sourceLanguage)
            .setTargetLanguage("id")
            .build()
    )


    suspend fun prepare(wifiOnly: Boolean) {
        val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        client.downloadModelIfNeeded(conditions).await()
    }


    suspend fun translate(text: String): String {
        require(text.isNotBlank() && text.length <= 1000)
        return client.translate(text).await()
    }

    override fun close() = client.close()
}


internal class GeneratedCaptionTranslator(
    private val timeline: CaptionTimeline,
    private val translate: suspend (String) -> String
) {
    suspend fun accept(session: Long, startMs: Long, endMs: Long, text: String): Boolean {
        if (startMs < 0 || endMs <= startMs || text.isBlank() || text.length > 1000) return false
        val result = translate(text).trim()
        return timeline.add(session, GeneratedCaption(startMs, endMs, result))
    }
}
