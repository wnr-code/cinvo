package id.zevo.cinvo

import android.graphics.ImageFormat
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class WhisperPlaybackTest {
    private class FirstSpeech : RuntimeException()
    @Test fun videoRendersWhileWhisperAndTranslationRun() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val model = withTimeout(300000) { OfflineSpeechModel.prepare(context, SpeechLanguage.AUTO) }
        val query = android.net.Uri.Builder().appendQueryParameter("path", "/reel-shorts/256817544709808128/1/").appendQueryParameter("episode", "1").build().encodedQuery
        val conn = URL("https://cinvo.zevo.biz.id/api/v1/providers/sereal/playback?$query").openConnection() as HttpURLConnection
        conn.connectTimeout=20000;conn.readTimeout=25000
        val url = try { check(conn.responseCode==200); JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getString("url") } finally { conn.disconnect() }
        val frame = CountDownLatch(1)
        val frames = AtomicInteger()
        val failure = AtomicReference<PlaybackException?>()
        val reader = ImageReader.newInstance(720,1280,ImageFormat.YUV_420_888,3)
        reader.setOnImageAvailableListener({ source -> source.acquireLatestImage()?.let { frames.incrementAndGet();it.close() } },Handler(Looper.getMainLooper()))
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(context).build()
            player.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { frame.countDown() }
                override fun onPlayerError(error: PlaybackException) { failure.set(error) }
            })
            player.setVideoSurface(reader.surface);player.setMediaItem(MediaItem.fromUri(url));player.prepare();player.playWhenReady=true
        }
        try {
            val translation = async(Dispatchers.IO) {
                var output = ""
                try { transcribeEpisodeAudio(url,model,SpeechLanguage.AUTO) { speech ->
                    val source = speech.language.orEmpty()
                    if (source in com.google.mlkit.nl.translate.TranslateLanguage.getAllLanguages()) {
                        val translator = LocalCaptionTranslator(source,"id")
                        try { translator.prepare(wifiOnly=false);output=translator.translate(speech.text) } finally { translator.close() }
                        throw FirstSpeech()
                    }
                } } catch (_: FirstSpeech) { }
                output
            }
            assertTrue("No first video frame",frame.await(45,TimeUnit.SECONDS))
            Thread.sleep(30000)
            var position=0L;var width=0;var height=0
            instrumentation.runOnMainSync { position=player.currentPosition;width=player.videoSize.width;height=player.videoSize.height }
            assertNull("Playback failed during Whisper",failure.get())
            assertTrue("Video did not advance: $position",position >= 2000)
            assertTrue("No video dimensions",width>0 && height>0)
            assertTrue("Too few video frames: ${frames.get()}",frames.get()>=10)
            assertTrue("No translated speech",withTimeout(600000) { translation.await() }.isNotBlank())
        } finally { instrumentation.runOnMainSync { player.release();reader.close() } }
    }
}
