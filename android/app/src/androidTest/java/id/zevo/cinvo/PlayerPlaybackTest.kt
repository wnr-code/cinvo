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
}
