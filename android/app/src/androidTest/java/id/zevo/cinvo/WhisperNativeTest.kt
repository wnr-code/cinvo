package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class WhisperNativeTest {
    @Test fun nativeEngineLoadsAndRejectsMissingModel() {
        assertEquals(0L, WhisperNative.open("/does-not-exist/ggml-tiny.bin"))
    }
    @Test fun tinyDetectsLanguageAndTranscribesOnDevice() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val audio = File(context.cacheDir, "whisper-fixture.wav")
        instrumentation.context.assets.open("speech-fixture.wav").use { src -> audio.outputStream().use { src.copyTo(it) } }
        try {
            val model = withTimeout(300000) { OfflineSpeechModel.prepare(context, SpeechLanguage.AUTO) }
            val results = mutableListOf<SpeechResult>()
            withTimeout(600000) { transcribeEpisodeAudio(audio.absolutePath, model, SpeechLanguage.AUTO) { results.add(it) } }
            assertTrue("No speech: $results", results.isNotEmpty())
            assertTrue("Language not detected as English: $results", results.any { it.language == "en" })
            val normalized = results.joinToString("") { it.text }.filter(Char::isDigit)
            assertTrue("Unexpected transcription: $results", normalized.contains("10001") || results.any { it.text.contains("one", ignoreCase = true) })
        } finally { audio.delete() }
    }
}
