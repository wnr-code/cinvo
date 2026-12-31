package id.zevo.cinvo

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL

@RunWith(AndroidJUnit4::class)
class ReportedCaptionPlaybackTest {
    private fun checkEpisode(provider: String, path: String, number: Int) = runBlocking {
        val query=Uri.Builder().appendQueryParameter("path",path).appendQueryParameter("episode",number.toString()).build().encodedQuery
        val connection=URL("https://cinvo.zevo.biz.id/api/v1/providers/$provider/playback?$query").openConnection() as HttpURLConnection
        connection.connectTimeout=20000;connection.readTimeout=30000
        val url=try { assertEquals(200,connection.responseCode);JSONObject(connection.inputStream.bufferedReader().use{it.readText()}).getString("url") } finally { connection.disconnect() }
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val outcome=withTimeout(720000) {
            captionsFromService(context,url,SpeechLanguage.AUTO,"id","auto").first { it is CaptionEvent.Cue || it is CaptionEvent.Error || it is CaptionEvent.Done }
        }
        assertTrue("Caption outcome for $provider episode $number: $outcome",outcome is CaptionEvent.Cue)
        assertTrue((outcome as CaptionEvent.Cue).value.text.isNotBlank())
    }
    @Test fun moboreelsReportedQueenEpisodeThree() = checkEpisode("moboreels","/drama/tawanan-cinta-sang-ratu-senjata-70797414",3)
    @Test fun moboreelsReportedSupermarketEpisodeThree() = checkEpisode("moboreels","/drama/supermarket-mia-terhubung-ke-masa-lalu-229279414",3)
    @Test fun serealReportedNannyEpisodeOne() = checkEpisode("sereal","/reel-shorts/448121561816498176/1/",1)
}
