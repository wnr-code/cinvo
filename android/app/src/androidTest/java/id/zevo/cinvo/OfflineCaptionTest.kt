package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OfflineCaptionTest {
    private class FirstUtterance : RuntimeException()
    private fun fetchJson(url: String): org.json.JSONObject {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout=20000; conn.readTimeout=25000
        return try { check(conn.responseCode == 200); org.json.JSONObject(conn.inputStream.bufferedReader().use { it.readText() }) } finally { conn.disconnect() }
    }
    private fun runLive(provider: String, path: String, speechLanguage: SpeechLanguage, source: String) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val query = android.net.Uri.Builder().appendQueryParameter("path", path).appendQueryParameter("episode", "1").build().encodedQuery
        val result = fetchJson("https://cinvo.zevo.biz.id/api/v1/providers/$provider/playback?$query")
        assertEquals(provider, result.getString("provider")); assertEquals(1, result.getInt("number"))
        val uri = result.getString("url")
        val model = OfflineSpeechModel.prepare(context, speechLanguage)
        val translator = LocalCaptionTranslator(source)
        try {
            translator.prepare(wifiOnly = false)
            val frame = java.util.concurrent.CountDownLatch(1)
            val fatal = java.util.concurrent.atomic.AtomicReference<androidx.media3.common.PlaybackException?>(null)

            val reader = android.media.ImageReader.newInstance(720, 1280, android.graphics.ImageFormat.YUV_420_888, 3)
            reader.setOnImageAvailableListener({ sourceReader -> sourceReader.acquireLatestImage()?.close() }, android.os.Handler(android.os.Looper.getMainLooper()))
            lateinit var player: androidx.media3.exoplayer.ExoPlayer
            instrumentation.runOnMainSync {
                player = androidx.media3.exoplayer.ExoPlayer.Builder(context).build()
                player.addListener(object: androidx.media3.common.Player.Listener {
                    override fun onRenderedFirstFrame() { frame.countDown() }
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) { fatal.set(error) }
                })
                player.setVideoSurface(reader.surface)
                player.setMediaItem(androidx.media3.common.MediaItem.fromUri(uri)); player.prepare(); player.playWhenReady=true
            }
            try {
                val caption = async(kotlinx.coroutines.Dispatchers.IO) {
                    var text = ""; var cue: SpeechResult? = null
                    try { transcribeEpisodeAudio(uri, model) { speech ->
                        val translation = translator.translate(speech.text)
                        if (translation.isNotBlank()) { text = translation; cue = speech; throw FirstUtterance() }
                    } } catch (_: FirstUtterance) { }
                    cue to text
                }
                assertTrue("No rendered frame", frame.await(30, java.util.concurrent.TimeUnit.SECONDS))
                Thread.sleep(30000)
                var pos=0L; var width=0; var height=0
                instrumentation.runOnMainSync { pos=player.currentPosition; width=player.videoSize.width; height=player.videoSize.height }
                assertNull("Playback failed while translating",fatal.get())
                assertTrue("Playback did not advance for 30 seconds: $pos",pos >= 2000)
                assertTrue("No video dimensions",width > 0 && height > 0)
                val output = kotlinx.coroutines.withTimeout(600000) { caption.await() }
                assertNotNull("No speech detected",output.first)
                assertTrue("No translated text",output.second.isNotBlank())
            } finally { instrumentation.runOnMainSync { player.release(); reader.close() } }
        } finally { translator.close() }
    }
    @Test fun moboreelsPlaybackAndMandarinSpeechTranslation() = runLive("moboreels", "/drama/menantu-terkuat-keluarga-milyarder-23129414", SpeechLanguage.CHINESE, "zh")
    @Test fun serealPlaybackAndEnglishSpeechTranslation() = runLive("sereal", "/reel-shorts/256817544709808128/1/", SpeechLanguage.ENGLISH, "en")

    @Test fun translatesToAnotherTargetAndKeepsSameLanguageText() = runBlocking {
        val japanese = LocalCaptionTranslator("en", "ja")
        try {
            japanese.prepare(wifiOnly = false)
            val result = japanese.translate("Good morning")
            assertTrue(result.isNotBlank())
            assertNotEquals("Good morning", result)
        } finally { japanese.close() }
        val same = LocalCaptionTranslator("en", "en")
        try {
            same.prepare(wifiOnly = false)
            assertEquals("Good morning", same.translate("Good morning"))
        } finally { same.close() }
    }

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
