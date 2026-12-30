package id.zevo.cinvo

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

/** Only text is processed here. Model download happens solely when prepare() is called. */
internal class LocalCaptionTranslator(sourceLanguage: String) : AutoCloseable {
    private val client = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(sourceLanguage)
            .setTargetLanguage("id")
            .build()
    )

    /** Downloads language models via ML Kit if absent; call only after the user's consent. */
    suspend fun prepare(wifiOnly: Boolean) {
        val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        client.downloadModelIfNeeded(conditions).await()
    }

    /** Translation is performed locally. A missing model is reported as an error, not downloaded here. */
    suspend fun translate(text: String): String {
        require(text.isNotBlank() && text.length <= 1000)
        return client.translate(text).await()
    }

    override fun close() = client.close()
}

/** Inference is injected so session safety can be tested without a model or network. */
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
