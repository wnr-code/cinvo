package id.zevo.cinvo

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

// Synthetic fixture is packaged in androidTest only, never the release app.
@RunWith(AndroidJUnit4::class)
class PlayerPlaybackTest {
    @Test fun nativePlayerActuallyAdvances() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val file = File(target.cacheDir, "cinvo-test-fixture.mp4")
        instrumentation.context.assets.open("player-fixture.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
        val started = CountDownLatch(1)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(target).build()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) started.countDown() }
            })
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player.prepare()
            player.playWhenReady = true
        }
        try {
            assertTrue("Player never started", started.await(20, TimeUnit.SECONDS))
            Thread.sleep(700)
            var position = 0L
            instrumentation.runOnMainSync { position = player.currentPosition }
            assertTrue("Player did not advance", position > 100L)
        } finally {
            instrumentation.runOnMainSync { player.release() }
            file.delete()
        }
    }
    @Test fun liveNetshortEpisodeAdvancesInNativePlayer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val endpoint = "https://cinvo.zevo.biz.id/api/v1/providers/netshort/playback?path=%2Fepisode%2Fno-thanks-next-2120798873333207041&episode=2"
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 20000
        val json = try { assertTrue("NetShort playback API unavailable", connection.responseCode == 200); JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) } finally { connection.disconnect() }
        assertTrue("Incorrect episode", json.optString("provider") == "netshort" && json.optInt("number") == 2 && json.optString("originalId") == "2120798873333207041")
        val uri = Uri.parse(json.getString("url"))
        assertTrue("Untrusted media host", uri.scheme == "https" && uri.host == "cfcdn.netshort.com")
        val started = CountDownLatch(1)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = ExoPlayer.Builder(instrumentation.targetContext).build()
            player.addListener(object : Player.Listener { override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) started.countDown() } })
            player.setMediaItem(MediaItem.fromUri(uri)); player.prepare(); player.playWhenReady = true
        }
        try {
            assertTrue("Live episode never started", started.await(30, TimeUnit.SECONDS))
            Thread.sleep(2500)
            var position = 0L
            instrumentation.runOnMainSync { position = player.currentPosition }
            assertTrue("Live episode did not advance: $position", position > 1000L)
        } finally { instrumentation.runOnMainSync { player.release() } }
    }

}
