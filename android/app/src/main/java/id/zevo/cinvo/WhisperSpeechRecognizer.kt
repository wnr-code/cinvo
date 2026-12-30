package id.zevo.cinvo

import java.io.File
import kotlin.math.sqrt

internal interface SpeechRecognizer : AutoCloseable {
    fun accept(pcm: ShortArray): List<SpeechResult>
    fun finish(): List<SpeechResult>
}

internal class WhisperSpeechRecognizer(model: File, private val sampleRate: Int, private val selectedLanguage: String = "auto") : SpeechRecognizer {
    private var ptr = WhisperNative.open(model.absolutePath).also { check(it != 0L) }
    private val window = FloatArray(16000 * 8)
    private var used = 0
    private var inputSamples = 0L
    private var outputSamples = 0L
    private var windowStart = 0L
    private var identified = selectedLanguage
    override fun accept(pcm: ShortArray): List<SpeechResult> {
        val output = mutableListOf<SpeechResult>()
        for (value in pcm) {
            while (outputSamples * sampleRate / 16000 <= inputSamples) {
                window[used++] = value / 32768f
                outputSamples++
                if (used == window.size) output.addAll(flush())
            }
            inputSamples++
        }
        return output
    }
    override fun finish(): List<SpeechResult> = flush()
    private fun flush(): List<SpeechResult> {
        val size = used
        if (size == 0) return emptyList()
        val startMs = windowStart * 1000 / 16000
        windowStart += size; used = 0
        if (size < 8000) return emptyList()
        val audio = window.copyOf(size)
        if (sqrt(audio.sumOf { (it * it).toDouble() } / size) < 0.003) return emptyList()
        val result = WhisperNative.transcribe(ptr, audio, identified) ?: error("whisper_inference_failed")
        val language = result.firstOrNull().orEmpty()
        if (identified == "auto" && language.isNotBlank()) identified = language
        return (1 until result.size step 3).mapNotNull { i ->
            if (i + 2 >= result.size) return@mapNotNull null
            val from = result[i].toLongOrNull() ?: return@mapNotNull null
            val to = result[i + 1].toLongOrNull() ?: return@mapNotNull null
            val text = result[i + 2].trim()
            if (from < 0 || to <= from || to > size * 1000L / 16000 + 500 || text.isBlank() || text.length > 1000) null
            else SpeechResult(startMs + from, startMs + to, text, language)
        }
    }
    override fun close() { if (ptr != 0L) { WhisperNative.close(ptr); ptr = 0 } }
}
