package id.zevo.cinvo

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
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

    @Test fun auditShortmaxAndFlickreelsOpenEpisodes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val flick = "https://cinvo.zevo.biz.id/api/v1/providers/flickreels/playback?path=%2Fid%2Fplaylist%2Fcinta-terkhianati%2F2560%2Fepisode-1&episode=10"
        val connection = URL(flick).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 20000
        val body = try { if(connection.responseCode == 200) JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) else null } finally { connection.disconnect() }
        val flickUrl = body?.takeIf { it.optString("provider") == "flickreels" && it.optString("originalId") == "2560" && it.optInt("number") == 10 }?.optString("url")
        val shortUrl = "https://cinvo.zevo.biz.id/api/v1/providers/shortmax/proxy-v1.m3u8?path=%2Fid%2Fdrama%2Fdubbingrahasia-di-balik-jantung-62116&episode=5"
        val cases = listOf("ShortMax" to shortUrl, "FlickReels" to flickUrl)
        for((name, url) in cases) {
            if(url.isNullOrBlank()) { android.util.Log.i("CinvoProbe", "$name endpoint unavailable");continue }
            val uri=Uri.parse(url)
            assertTrue("Unexpected host", uri.scheme=="https" && uri.host in listOf("cinvo.zevo.biz.id","zshipricf.farsunpteltd.net"))
            val finished=CountDownLatch(1);var state="timeout";lateinit var player:ExoPlayer
            instrumentation.runOnMainSync {
                player=ExoPlayer.Builder(instrumentation.targetContext).build()
                player.addListener(object:Player.Listener {
                    override fun onIsPlayingChanged(isPlaying:Boolean) { if(isPlaying){state="playing";finished.countDown()} }
                    override fun onPlayerError(error:PlaybackException) { state="error:"+error.errorCodeName;finished.countDown() }
                })
                player.setMediaItem(MediaItem.Builder().setUri(uri).setMimeType(MimeTypes.APPLICATION_M3U8).build());player.prepare();player.playWhenReady=true
            }
            try {
                finished.await(25,TimeUnit.SECONDS)
                if(state=="playing")Thread.sleep(2200)
                var position=0L
                instrumentation.runOnMainSync { position=player.currentPosition }
                android.util.Log.i("CinvoProbe", "$name state=$state positionMs=$position")
            } finally { instrumentation.runOnMainSync { player.release() } }
        }
    }

    @Test fun flickreelsMultipleSeriesAndEpisodesAdvance() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val titles=listOf(
            "1859" to "/id/playlist/sekata-dalam-diam/1859/episode-1",
            "533" to "/id/playlist/menikah-lagi-dengan-ketua-direksi-dubbing/533/episode-1",
            "5672" to "/id/playlist/nenek-muda-kebangkitan-keluarga-4/5672/episode-1"
        )
        val failed=mutableListOf<String>()
        for((id,path) in titles) for(number in listOf(1,2)) {
            var outcome="api-unavailable";var position=0L
            try {
                val params=Uri.Builder().appendQueryParameter("path",path).appendQueryParameter("episode",number.toString()).build().encodedQuery
                val c=URL("https://cinvo.zevo.biz.id/api/v1/providers/flickreels/playback?$params").openConnection() as HttpURLConnection
                c.connectTimeout=15000;c.readTimeout=20000
                val json=try { if(c.responseCode==200) JSONObject(c.inputStream.bufferedReader().use { it.readText() }) else null } finally { c.disconnect() }
                val uri=json?.optString("url")?.let(Uri::parse)
                if(json?.optString("provider")=="flickreels" && json.optString("originalId")==id && json.optInt("number")==number && uri?.scheme=="https" && uri.host=="zshipricf.farsunpteltd.net") {
                    val latch=CountDownLatch(1);var state="timeout";lateinit var player:ExoPlayer
                    instrumentation.runOnMainSync {
                        player=ExoPlayer.Builder(instrumentation.targetContext).build()
                        player.addListener(object:Player.Listener {
                            override fun onIsPlayingChanged(isPlaying:Boolean) { if(isPlaying){state="playing";latch.countDown()} }
                            override fun onPlayerError(error:PlaybackException) { state=error.errorCodeName;latch.countDown() }
                        })
                        player.setMediaItem(MediaItem.Builder().setUri(uri).setMimeType(MimeTypes.APPLICATION_M3U8).build());player.prepare();player.playWhenReady=true
                    }
                    try {
                        latch.await(20,TimeUnit.SECONDS);if(state=="playing")Thread.sleep(1600)
                        instrumentation.runOnMainSync { position=player.currentPosition }
                        outcome=if(state=="playing" && position>700) "playing" else state
                    } finally { instrumentation.runOnMainSync { player.release() } }
                }
            } catch (e: Exception) { outcome=e.javaClass.simpleName }
            android.util.Log.i("CinvoCoverage", "series=$id episode=$number outcome=$outcome positionMs=$position")
            if(outcome!="playing")failed.add("$id:$number:$outcome")
        }
        assertTrue("Some open episodes did not play: ${failed.joinToString()}",failed.isEmpty())
    }

}
