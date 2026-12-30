package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OfflineCaptionTest {
    @Test fun decodesAndTranscribesActualSpeechThenTranslatesOnDevice() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val input = File(context.cacheDir, "speech-fixture.wav")
        instrumentation.context.assets.open("speech-fixture.wav").use { src -> input.outputStream().use { dst -> src.copyTo(dst) } }
        try {
            val model = OfflineSpeechModel.prepare(context, SpeechLanguage.ENGLISH)
            val utterances = mutableListOf<SpeechResult>()
            transcribeEpisodeAudio(input.absolutePath, model) { utterances.add(it) }
            assertTrue("Recognizer did not detect fixture speech", utterances.any { it.text.contains("one") })
            assertTrue("Invalid timestamps", utterances.all { it.startMs >= 0 && it.endMs > it.startMs && it.endMs < 9000 })
            val translator = LocalCaptionTranslator("en")
            try {
                translator.prepare(wifiOnly = false)
                val translated = translator.translate("Good morning")
                assertTrue("Translation is empty", translated.isNotBlank())
                assertNotEquals("No translation", "Good morning", translated)
            } finally { translator.close() }
        } finally { input.delete() }
    }
}
