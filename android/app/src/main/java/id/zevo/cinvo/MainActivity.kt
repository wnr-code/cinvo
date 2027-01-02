package id.zevo.cinvo

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.widget.Toast
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.C
import kotlinx.coroutines.CancellationException
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.ScriptHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import androidx.compose.animation.Crossfade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL


private class QrDownloadBridge(private val save: (ByteArray) -> Unit) {
    @JavascriptInterface fun savePng(encoded: String) {
        if(encoded.length > 12_000_000 || encoded.length < 100) return
        val bytes = try { Base64.decode(encoded, Base64.DEFAULT) } catch (_: IllegalArgumentException) { return }
        val signature = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        if(bytes.size > 8_000_000 || bytes.size < 24 || !bytes.copyOfRange(0,8).contentEquals(signature)) return
        Handler(Looper.getMainLooper()).post { save(bytes) }
    }
}

private object ThirdPartyAdBlocker {
    private val blockedDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adservice.google.co.id",
        "adnxs.com",
        "adsrvr.org",
        "adform.net",
        "adcolony.com",
        "applovin.com",
        "ironsrc.com",
        "unityads.unity3d.com",
        "vungle.com",
        "liftoff.io",
        "pangle.io",
        "pangleglobal.com",
        "inmobi.com",
        "startapp.com",
        "chartboost.com",
        "mintegral.com",
        "tapjoy.com",
        "mobvista.com",
        "yandex.ru"
    )

    fun shouldBlock(host: String?): Boolean {
        val normalized = host?.lowercase()?.trim('.') ?: return false
        return blockedDomains.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", 204, "No Content", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0)))
}

private val Background = Color(0xFF0D0B13)
private val Panel = Color(0xFF1B1724)
private val Muted = Color(0xFFADA5BA)
private val Pink = Color(0xFFF04BCD)
private val Cyan = Color(0xFF5CE2EC)
private val Purple = Color(0xFF9864F4)
private data class SourceTitle(val provider: String, val sourceId: String, val title: String, val sourceUrl: String, val playbackUrl: String?, val coverUrl: String?, val subtitles: List<SourceSubtitle> = emptyList(), val category: String? = null) {
    val key: String get() = "$provider:$sourceId"
}
private data class SourceSubtitle(val url: String, val language: String)
private data class Episode(val id: String, val number: Int, val locked: Boolean?, val officialUrl: String? = null, val access: String? = null)
private data class ReelSession(val detail: SeriesDetail, val initialPage: Int, val discussionSource: SourceTitle = detail.source)
private data class SeriesDetail(val source: SourceTitle, val title: String, val synopsis: String, val episodes: List<Episode>, val localized: Boolean, val episodesComplete:Boolean = true)
private sealed interface DetailState {
    data object Loading : DetailState
    data object Unavailable : DetailState
    data class Ready(val value: SeriesDetail) : DetailState
}
private suspend fun readApi(provider: String, endpoint: String, sourcePath: String, episode: Int? = null): JSONObject? = withContext(Dispatchers.IO) {
    if (provider !in listOf("netshort", "shortmax", "flickreels", "reelshort", "moboreels", "sereal", "wetv") || endpoint !in listOf("detail", "playback", "poster") || (endpoint == "poster" && provider != "flickreels")) return@withContext null
    val query = Uri.Builder().appendQueryParameter("path", sourcePath).apply { if (episode != null) appendQueryParameter("episode", episode.toString()) }.build().encodedQuery
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("https://cinvo.zevo.biz.id/api/v1/providers/$provider/$endpoint?$query").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false; setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode != 200) return@withContext null
        val text = connection.inputStream.bufferedReader().use { r ->
            val b = CharArray(4096); val out = StringBuilder()
            while (true) { val n = r.read(b); if (n < 0) break; out.append(b, 0, n); if (out.length > 1000000) return@withContext null }
            out.toString()
        }
        JSONObject(text)
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null } finally { connection?.disconnect() }
}
private object ReelshortClient {
    private const val MAX_HTML = 2_000_000

    fun fetchPage(target: String): String? {
        var next = target
        for (hop in 0..3) {
            val connection = (URL(next).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"); setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"); setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7"); setRequestProperty("Referer", "https://www.reelshort.com/")
            }
            try {
                val status = connection.responseCode
                if (status in 301..308) {
                    val location = connection.getHeaderField("Location") ?: return null
                    val dest = URL(URL(next), location)
                    if (dest.protocol != "https" || dest.host != "www.reelshort.com" || dest.userInfo != null) return null
                    next = dest.toString()
                } else if (status == 200) {
                    return connection.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(8192); val output = StringBuilder()
                        while (true) { val n = reader.read(buffer); if (n < 0) break; output.append(buffer, 0, n); if (output.length > MAX_HTML) return null }
                        output.toString()
                    }
                } else return null
            } catch (_: Exception) { return null } finally { connection.disconnect() }
        }
        return null
    }

    fun parse(kind: String, path: String, html: String): JSONObject? {
        val payload = JSONObject().put("kind", kind).put("path", path).put("html", html).toString()
        val connection = (URL("https://cinvo.zevo.biz.id/api/v1/providers/reelshort/parse").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false; doOutput = true
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("Accept", "application/json")
        }
        return try {
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode != 200) null else JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (_: Exception) { null } finally { connection.disconnect() }
    }
}


private suspend fun reelshortClientDetail(path: String): JSONObject? = withContext(Dispatchers.IO) {
    val html = ReelshortClient.fetchPage("https://www.reelshort.com" + path)
    if (html == null) { Diagnostics.reelshortClientFetchFailure(); return@withContext null }
    val parsed = ReelshortClient.parse("book", path, html) ?: return@withContext null
    if (parsed.optString("error").isNotEmpty()) null else parsed
}


private suspend fun reelshortClientCatalog(language: AppLanguage): JSONArray? = withContext(Dispatchers.IO) {
    val path = if (language == AppLanguage.ID) "/id/" else "/"
    val html = ReelshortClient.fetchPage("https://www.reelshort.com" + path)
    if (html == null) { Diagnostics.reelshortClientFetchFailure(); return@withContext null }
    val parsed = ReelshortClient.parse("home", path, html) ?: return@withContext null
    if (parsed.optString("error").isNotEmpty()) null else parsed.optJSONArray("items")
}
private suspend fun loadDetail(title: SourceTitle, preferIndonesian: Boolean): DetailState {
    val sourcePath = Uri.parse(title.sourceUrl).path ?: return DetailState.Unavailable
    var json = readApi(title.provider, "detail", sourcePath)


    if (json == null && title.provider == "reelshort") json = reelshortClientDetail(sourcePath)
    if (json == null) return DetailState.Unavailable
    if (json.optString("provider") != title.provider || json.optString("originalId") != title.sourceId) return DetailState.Unavailable
    var source = title
    var localized = preferIndonesian && title.provider == "netshort" && sourcePath.startsWith("/id/episode/")
    if (preferIndonesian && title.provider == "netshort") {

        val path = json.optString("indonesianPath")
        val match = Regex("^/id/episode/[a-z0-9-]{1,200}-([0-9]{1,30})$").matchEntire(path)
        if (match != null && path != sourcePath) {
            val alternate = readApi("netshort", "detail", path)
            val alternateId = match.groupValues[1]
            if (alternate != null && alternate.optString("provider") == "netshort" && alternate.optString("originalId") == alternateId && alternate.optJSONArray("episodes")?.length()?.let { it > 0 } == true) {
                json = alternate
                source = title.copy(sourceId = alternateId, title = alternate.optString("title", title.title), sourceUrl = "https://netshort.com$path")
                localized = true
            }
        } else if (path == sourcePath && path.startsWith("/id/episode/")) localized = true
    }
    if (title.provider == "moboreels") {

        val lang = if (preferIndonesian) "id" else "en"
        val alternatePath = json.optJSONObject("languagePaths")?.optString(lang).orEmpty()
        val match = Regex("^/(?:id/)?drama/[a-z0-9-]{1,150}-([0-9]{6,21})/?$", RegexOption.IGNORE_CASE).matchEntire(alternatePath)
        val currentPath = Uri.parse(title.sourceUrl).path.orEmpty()
        if (match != null && alternatePath != currentPath) {
            val alternateId = match.groupValues[1]
            val alternate = readApi("moboreels", "detail", alternatePath)
            val declaredBack = alternate?.optJSONObject("languagePaths")
            val relationMatches = declaredBack != null && listOf("id", "en").any { declaredBack.optString(it) == currentPath }
            if (relationMatches && alternate?.optString("provider") == "moboreels" && alternate.optString("originalId") == alternateId && alternate.optJSONArray("episodes")?.length()?.let { it > 0 } == true) {
                json = alternate
                source = title.copy(sourceId = alternateId, title = alternate.optString("title", title.title), sourceUrl = "https://www.moboreels.com$alternatePath")
            }
        }
        localized = preferIndonesian && json.optJSONObject("languagePaths")?.optString("id") == Uri.parse(source.sourceUrl).path
    }
    val arr = json.optJSONArray("episodes") ?: return DetailState.Unavailable
    val seen = mutableSetOf<Int>()
    val episodes = (0 until minOf(arr.length(), 2000)).mapNotNull { i ->
        val e = arr.optJSONObject(i) ?: return@mapNotNull null
        val n = e.optInt("number", 0); val rawId = if(e.isNull("originalId")) null else e.optString("originalId")
        val id = episodeIdentity(title.provider, rawId, n) ?: return@mapNotNull null
        if (!seen.add(n)) return@mapNotNull null
        val locked = if (e.isNull("locked")) null else (e.opt("locked") as? Boolean)
        Episode(id, n, locked, e.optString("url").takeIf { candidate ->
            val uri = Uri.parse(candidate)
            title.provider == "wetv" && uri.scheme == "https" && uri.host == "wetv.vip" &&
                uri.userInfo == null && uri.port == -1 &&
                (uri.path.orEmpty().startsWith("/id/fullplay/") || uri.path.orEmpty().startsWith("/fullplay/") || uri.path.orEmpty().startsWith("/id/play/") || uri.path.orEmpty().startsWith("/en/play/") || uri.path.orEmpty().startsWith("/play/"))
        },e.optString("access").takeIf { title.provider=="wetv" && it in setOf("free","vip","rent") })
    }
    if (episodes.isEmpty()) return DetailState.Unavailable
    return DetailState.Ready(SeriesDetail(source, json.optString("title", title.title), json.optString("synopsis", ""), episodes, localized, arr.length()<=2000 && json.optBoolean("episodesComplete",true)))
}
private suspend fun loadPlayback(title: SourceTitle, episode: Episode): SourceTitle? {
    if (episode.locked != false) return null
    val sourcePath = Uri.parse(title.sourceUrl).path ?: return null
    if (title.provider == "shortmax") {
        val query = Uri.Builder().appendQueryParameter("path", sourcePath).appendQueryParameter("episode", episode.number.toString()).build().encodedQuery
        return title.copy(title = "${title.title} · Episode ${episode.number}", playbackUrl = "https://cinvo.zevo.biz.id/api/v1/providers/shortmax/proxy-v1.m3u8?$query", subtitles = emptyList())
    }
    if (title.provider == "reelshort") {
        val json = readApi("reelshort", "playback", sourcePath, episode.number) ?: return null
        if (json.optString("provider") != "reelshort" || json.optString("originalId") != title.sourceId || json.optString("episodeId") != episode.id || json.optInt("number") != episode.number) return null
        val format = json.optString("format")
        if (format != "hls" && format != "mp4") return null
        val url = json.optString("url"); val uri = Uri.parse(url)
        if (uri.scheme != "https" || uri.host != "v-mps.crazymaplestudios.com" || uri.userInfo != null || uri.port != -1 || uri.fragment != null) return null
        val mediaPath = uri.path.orEmpty()
        if (format == "hls" && !mediaPath.endsWith(".m3u8")) return null
        if (format == "mp4" && !mediaPath.endsWith(".mp4")) return null
        return title.copy(title = "${title.title} · Episode ${episode.number}", playbackUrl = url, subtitles = emptyList())
    }
    if (title.provider == "moboreels") {
        val json = readApi("moboreels", "playback", sourcePath, episode.number) ?: return null
        if (json.optString("provider") != "moboreels" || json.optString("originalId") != title.sourceId || json.optString("episodeId") != episode.id || json.optInt("number") != episode.number) return null
        if (json.optString("format") != "mp4") return null
        val url = json.optString("url"); val uri = Uri.parse(url)
        if (uri.scheme != "https" || uri.host != "cinvo.zevo.biz.id" || uri.userInfo != null || uri.port != -1 || uri.fragment != null) return null
        if (uri.path != "/api/v1/providers/moboreels/media") return null
        return title.copy(title = "${title.title} · Episode ${episode.number}", playbackUrl = url, subtitles = emptyList())
    }
    if (title.provider == "sereal") {
        val json = readApi("sereal", "playback", sourcePath, episode.number) ?: return null
        if (json.optString("provider") != "sereal" || json.optString("originalId") != title.sourceId || json.optString("episodeId") != episode.id || json.optInt("number") != episode.number) return null
        if (json.optString("format") != "mp4") return null
        val url = json.optString("url"); val uri = Uri.parse(url)
        if (uri.scheme != "https" || uri.host != "new-media-video-sg.serealplus.com" || uri.userInfo != null || uri.port != -1 || uri.fragment != null) return null
        if (!uri.path.orEmpty().endsWith(".mp4")) return null
        return title.copy(title = "${title.title} · Episode ${episode.number}", playbackUrl = url, subtitles = emptyList())
    }
    if (title.provider !in listOf("netshort", "flickreels")) return null
    val json = readApi(title.provider, "playback", sourcePath, episode.number) ?: return null
    if (json.optString("provider") != title.provider || json.optString("originalId") != title.sourceId || json.optString("episodeId") != episode.id || json.optInt("number") != episode.number) return null
    val url = json.optString("url"); val uri = Uri.parse(url)
    val validHost = if (title.provider == "netshort") "cfcdn.netshort.com" else "zshipricf.farsunpteltd.net"
    if (uri.scheme != "https" || uri.host != validHost || uri.userInfo != null || uri.port != -1 || uri.fragment != null) return null
    if (title.provider == "flickreels" && !uri.path.orEmpty().endsWith(".m3u8")) return null
    val subs = json.optJSONArray("subtitles")
    val subtitles = if (subs == null || title.provider != "netshort") emptyList() else (0 until minOf(subs.length(), 40)).mapNotNull { i ->
        val sub = subs.optJSONObject(i) ?: return@mapNotNull null; val link = sub.optString("url"); val language = sub.optString("language")
        val u = Uri.parse(link)
        if (u.scheme == "https" && u.host == "cfcdn.netshort.com" && u.userInfo == null && u.port == -1 && language.matches(Regex("[a-z]{2,3}(-[A-Z]{2})?"))) SourceSubtitle(link, language) else null
    }
    return title.copy(title = "${title.title} · Episode ${episode.number}", playbackUrl = url, subtitles = subtitles)
}
private sealed interface CatalogState {
    data object Loading : CatalogState
    data class Ready(val titles: List<SourceTitle>, val hasNextPage:Boolean = false, val cachedSource:Boolean = false) : CatalogState
    data object Unavailable : CatalogState
}
private suspend fun loadProviderCatalog(provider: String, language: AppLanguage, wetvChannel: String = "collection", wetvAccess: String = "free", wetvPage: Int? = null, providerTrending:Boolean = false, allowDeviceFallback:Boolean = true): CatalogState = withContext(Dispatchers.IO) {
    val route = when(provider) { "netshort", "shortmax", "flickreels", "reelshort", "moboreels", "sereal", "wetv" -> provider; else -> return@withContext CatalogState.Unavailable }
    var connection: HttpURLConnection? = null
    try {
        val lang=if(language==AppLanguage.ID) "id" else "en"
        val explore=provider=="wetv" && wetvChannel in setOf("all","series","variety","movies","anime","documentary","children") && wetvAccess in setOf("all","free","vip")
        val endpoint=if(providerTrending && provider in listOf("netshort","moboreels","flickreels","sereal")) "trending?lang=$lang" else if(explore && wetvPage!=null) "explore-page?channel=$wetvChannel&access=$wetvAccess&lang=$lang&offset=$wetvPage" else if(explore) "explore?channel=$wetvChannel&access=$wetvAccess&lang=$lang" else "catalog?release=2&lang=$lang"
        connection = (URL("https://cinvo.zevo.biz.id/api/v1/providers/$route/$endpoint").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false
            requestMethod = "GET"; setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode != 200) return@withContext CatalogState.Unavailable
        val payload = connection.inputStream.bufferedReader().use { reader ->
            val buffer = CharArray(4096); val output = StringBuilder()
            while (true) { val n = reader.read(buffer); if (n < 0) break; output.append(buffer, 0, n); if (output.length > 4_000_000) return@withContext CatalogState.Unavailable }
            output.toString()
        }
        val json = JSONObject(payload)
        if (json.optString("provider") != provider) return@withContext CatalogState.Unavailable
        var records = json.getJSONArray("items")
        var cachedSource=provider=="reelshort" && json.optString("catalogSource")=="snapshot"
        if (allowDeviceFallback && cachedSource && json.optString("fallbackReason") == "source_refused") {
            reelshortClientCatalog(language)?.let { live -> if(live.length()>0) { records=live;cachedSource=false } }
        }
        val titles = (0 until minOf(records.length(), 10000)).mapNotNull { index ->
            val item = records.getJSONObject(index)
            val source = item.optString("provider"); val id = item.optString("originalId")
            val title = item.optString("title"); val link = item.optString("sourceUrl")
            val uri = Uri.parse(link)
            val validSource = when (provider) {
                "netshort" -> id.matches(Regex("[0-9]+")) && uri.host == "netshort.com" && (uri.path.orEmpty().startsWith("/episode/") || uri.path.orEmpty().startsWith("/id/episode/"))
                "shortmax" -> id.matches(Regex("[0-9]+")) && uri.host == "www.shorttv.live" && (uri.path.orEmpty().startsWith("/drama/") || uri.path.orEmpty().startsWith("/id/drama/"))
                "reelshort" -> id.matches(Regex("[0-9a-f]{24}")) && uri.host == "www.reelshort.com" && (uri.path.orEmpty().startsWith("/movie/") || uri.path.orEmpty().startsWith("/id/movie/"))
                "flickreels" -> id.matches(Regex("[0-9]+")) && uri.host == "www.flickreels.net" && (uri.path.orEmpty().startsWith("/movie/") || uri.path.orEmpty().startsWith("/playlist/") || uri.path.orEmpty().startsWith("/id/playlist/"))
                "moboreels" -> id.matches(Regex("[0-9]{6,21}")) && uri.host == "www.moboreels.com" && (uri.path.orEmpty().startsWith("/drama/") || uri.path.orEmpty().startsWith("/id/drama/"))
                "sereal" -> id.matches(Regex("[0-9]{9,21}")) && uri.host == "www.sereal.com" && uri.path.orEmpty().startsWith("/reel-shorts/")
                "wetv" -> id.matches(Regex("[a-z0-9]{8,40}")) && uri.host == "wetv.vip" && (uri.path.orEmpty().startsWith("/id/fullplay/") || uri.path.orEmpty().startsWith("/fullplay/") || uri.path.orEmpty().startsWith("/id/play/") || uri.path.orEmpty().startsWith("/en/play/") || uri.path.orEmpty().startsWith("/play/"))
                else -> false
            }
            if (source != provider || !validSource || title.isBlank() || uri.scheme != "https") null
            else {



                val playback: String? = null
                val cover = item.optString("coverUrl").takeIf { candidate ->
                    val image = Uri.parse(candidate)
                    image.scheme == "https" && (image.host in listOf("awscover.netshort.com", "akamai-static.shorttv.live", "shortweb-banner.shorttv.live", "zshipubcf.farsunpteltd.com", "v-img.crazymaplestudios.com", "video-cdn3.cdreader.com", "static.serealshort.com", "puui.wetvinfo.com", "puui.qpic.cn", "vcover-vt-pic.wetvinfo.com", "vcover-vt-pic.puui.qpic.cn") || (provider=="reelshort" && image.host=="v-mps.crazymaplestudios.com" && image.path.orEmpty().matches(Regex("^/images/[^?#]+\\.(jpg|jpeg|png|webp)$",RegexOption.IGNORE_CASE)))) && image.userInfo == null && image.port == -1
                }
                SourceTitle(provider, id, title, link, playback, cover, category = item.optString("category").takeIf { provider == "wetv" && it in setOf("Drama", "Mini Series") })
            }
        }.distinctBy { it.key }
        if (titles.isEmpty() && !explore) CatalogState.Unavailable else CatalogState.Ready(titles,if(wetvPage!=null && explore) json.optBoolean("hasNextPage",false) else false,cachedSource)
    } catch (_: Exception) { CatalogState.Unavailable } finally { connection?.disconnect() }
}

private fun isSafePlaybackUrl(value: String): Boolean {
    val uri = Uri.parse(value)
    val host = uri.host.orEmpty()
    return uri.scheme == "https" && host.isNotEmpty() && !host.equals("localhost", true) &&
        !host.endsWith(".localhost", true) && !host.matches(Regex("[0-9.]+")) &&
        uri.userInfo == null && uri.fragment == null
}

private data class Platform(val id:String, val display:String, val ready:Boolean)
private val platforms = listOf(
    Platform("pinedrama","PineDrama",false), Platform("dramabox","DramaBox",false),
    Platform("reelshort","ReelShort",true), Platform("shortmax","ShortMax",true),
    Platform("netshort","NetShort",true), Platform("melolo","Melolo",false),
    Platform("freereels","FreeReels",false), Platform("flickreels","FlickReels",true),
    Platform("moboreels","MoboReels",true), Platform("sereal","Sereal+",true), Platform("wetv","WeTV",true)
)
@Composable private fun ProviderLogo(provider: String, size: androidx.compose.ui.unit.Dp = 30.dp) {
    val res=when(provider) {
        "netshort"->R.drawable.provider_netshort;"flickreels"->R.drawable.provider_flickreels
        "moboreels"->R.drawable.provider_moboreels;"sereal"->R.drawable.provider_sereal
        "shortmax"->R.drawable.provider_shortmax;"reelshort"->R.drawable.provider_reelshort
        "wetv"->R.drawable.wetv_logo
        "pinedrama"->R.drawable.provider_pinedrama;"dramabox"->R.drawable.provider_dramabox
        "melolo"->R.drawable.provider_melolo;"freereels"->R.drawable.provider_freereels
        else->null
    }
    if(res!=null) Image(painterResource(res),contentDescription="${provider} logo",modifier=Modifier.size(size).clip(RoundedCornerShape(7.dp)),contentScale=ContentScale.Fit)
}
internal fun cinvoProviderLocked(provider:String,signedIn:Boolean)=!signedIn && provider!="moboreels"
private enum class AppLanguage { ID, EN }
private fun tr(language: AppLanguage, id: String, en: String) = if (language == AppLanguage.ID) id else en

class MainActivity : ComponentActivity() {
    internal var pipMode by mutableStateOf(false)
        private set
    internal var pipAllowed = false
    internal var pipPlaying = false
    internal var pipAspect = 9f / 16f
    internal fun tryEnterDonorPip(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 26 || !pipAllowed || !pipPlaying) return false
        if (!canEnterDonorPip(android.os.Build.VERSION.SDK_INT,
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE),pipAllowed,pipPlaying)) return false
        return try {
            val width = (pipAspect.coerceIn(.42f, 2.38f) * 1000).toInt().coerceAtLeast(1)
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(width, 1000)).build()
            enterPictureInPictureMode(params)
        } catch (_: IllegalStateException) { false } catch (_: IllegalArgumentException) { false } catch (_: SecurityException) { false }
    }
    @Suppress("DEPRECATION")
    override fun onUserLeaveHint() { super.onUserLeaveHint(); tryEnterDonorPip() }
    override fun onPictureInPictureModeChanged(inPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig)
        pipMode = inPictureInPictureMode
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Diagnostics.install(applicationContext)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Background, surface = Panel)) { CinvoRoot() } }
    }
}

@Composable private fun CinvoRoot() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("cinvo_settings", 0) }
    var language by remember { mutableStateOf(if (preferences.getString("language", "id") == "en") AppLanguage.EN else AppLanguage.ID) }
    var splash by remember { mutableStateOf(true) }
    var splashPosters by remember { mutableStateOf(preferences.getStringSet("splash_posters", emptySet()).orEmpty().toList().take(24)) }
    LaunchedEffect(language) {
        supervisorScope {
            listOf("netshort", "flickreels", "moboreels", "sereal").forEach { provider ->
                launch {
                    val catalog = loadProviderCatalog(provider, language)
                    if (catalog is CatalogState.Ready) {
                        val found = catalog.titles.mapNotNull { it.coverUrl }
                        if (found.isNotEmpty()) {
                            splashPosters = (found + splashPosters).distinct().take(24)
                            preferences.edit().putStringSet("splash_posters", splashPosters.toSet()).apply()
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(2600); splash = false }
    if (splash) SplashScreen(splashPosters) else {
        Box {
            CinvoApp(language) {
                language = it
                preferences.edit().putString("language", if (it == AppLanguage.ID) "id" else "en").apply()
            }
            AppUpdatePrompt(language==AppLanguage.ID)
        }
    }
}

@Composable private fun SplashScreen(posters: List<String>) {
    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(activity) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val transition = rememberInfiniteTransition(label="cinematic-splash")
    val glow by transition.animateFloat(.72f,1f,infiniteRepeatable(tween(1100),RepeatMode.Reverse),label="splash-glow")
    val rollA by transition.animateFloat(0f,-220f,infiniteRepeatable(tween(5200,easing=LinearEasing),RepeatMode.Restart),label="film-roll-a")
    val rollB by transition.animateFloat(-220f,0f,infiniteRepeatable(tween(6800,easing=LinearEasing),RepeatMode.Restart),label="film-roll-b")
    val scale = remember { Animatable(.88f) }
    LaunchedEffect(Unit) { scale.animateTo(1f,tween(900,easing=FastOutSlowInEasing)) }
    val dramaPosters = listOf(R.drawable.splash_drama_1, R.drawable.splash_drama_2, R.drawable.splash_drama_3, R.drawable.splash_drama_4, R.drawable.splash_drama_5, R.drawable.splash_drama_6, R.drawable.splash_drama_7, R.drawable.splash_drama_8)
    val fallback = R.drawable.cinvo_poster_fallback
    val filmPosters = posters
    Box(Modifier.fillMaxSize().background(Color(0xFF080711))) {
        Row(
            Modifier.fillMaxSize().padding(horizontal=10.dp).alpha(.62f),
            horizontalArrangement=Arrangement.spacedBy(9.dp)
        ) {
            repeat(3) { lane ->
                val offset = if (lane % 2 == 0) rollA else rollB
                Column(
                    Modifier.weight(1f).fillMaxHeight().offset(y=offset.dp),
                    verticalArrangement=Arrangement.spacedBy(9.dp)
                ) {
                    repeat(4) { repeatIndex ->
                        val posterIndex = lane * 4 + repeatIndex
                        val poster = filmPosters.getOrNull(posterIndex % maxOf(1, filmPosters.size))
                        val localPoster = dramaPosters[posterIndex % dramaPosters.size]
                        Box(
                            Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(13.dp))
                                .background(Color(0xFF211B2B))
                        ) {
                            if (!poster.isNullOrBlank()) {
                                AsyncImage(
                                    model=poster, contentDescription=null,
                                    contentScale=ContentScale.Crop,
                                    modifier=Modifier.fillMaxSize(),
                                    placeholder=painterResource(localPoster),
                                    error=painterResource(localPoster)
                                )
                            } else {
                                Image(painterResource(localPoster),contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
                            }
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0x99080711)))))
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB8080711),Color(0xDD080711),Color(0xF5080711)))))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x553F2A69),Color.Transparent),radius=720f)))
        Column(
            horizontalAlignment=Alignment.CenterHorizontally,
            modifier=Modifier.align(Alignment.Center).scale(scale.value).alpha(glow)
        ) {
            Box(contentAlignment=Alignment.Center) {
                Box(Modifier.size(184.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Pink.copy(alpha=.22f),Color.Transparent))))
                Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(142.dp).clip(RoundedCornerShape(26.dp)),contentScale=ContentScale.Fit)
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("CIN",fontSize=40.sp,fontWeight=FontWeight.Black,letterSpacing=4.sp,color=Color.White)
                Text("VO",fontSize=40.sp,fontWeight=FontWeight.Black,letterSpacing=4.sp,color=Pink)
            }
            Spacer(Modifier.height(7.dp))
            Text("STORIES BEYOND LIMITS.",fontSize=10.sp,letterSpacing=2.5.sp,color=Cyan,fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp),
                horizontalArrangement=Arrangement.spacedBy(9.dp),
                verticalAlignment=Alignment.CenterVertically
            ) {
                listOf(
                    "WeTV" to "",
                    "NetShort" to "https://play-lh.googleusercontent.com/pcsb/AEecphZAe4EayqYMAhxoqQZJH2MGB7d1Jw8gaNdsWF8WNd7YXABtjV6qPIRzUu4AEzFFmZG9CB4TMTYNlnBEBeBPmUAEjIxQUa4E=w96-h96",
                    "ShortMax" to "https://play-lh.googleusercontent.com/qFAWc6vT4KKSCK_SAek_9Zr8Q1KQ7wHxLB_AT1pU6fqRFHvUPU7R1ZtlUqD0qdOF17M5jGI50qbJ4n7JQ2FOrto=w96-h96",
                    "FlickReels" to "https://play-lh.googleusercontent.com/CmQ5EeRcDO_gIzXMTCcgdleypz8fJtQFX2q4rE5P_cmP5cTzV58rFoZy9m0VJueR9uME098gvcW3GBw6wFS-=w96-h96",
                    "ReelShort" to "https://play-lh.googleusercontent.com/mzo4PnyNudAfdPmD7kPGoX0-OWqPgngejYRmiEkva1WCPvLfnA5n7CQWYJErwFGnGw-cg4zBXf8JOVVtrKM0HmI=w96-h96",
                    "MoboReels" to "https://play-lh.googleusercontent.com/ddOvSpN--bMJGQ7ZBPLneDDYR7AjSQNPXyYyvMW9rucIK2i-wYS3VKkJkAEEOWRH_ZLKnQb7PscTE_sKzy0H=w96-h96",
                    "Sereal+" to "https://play-lh.googleusercontent.com/KY2Nj9t9YPWHCca9L-bE7i9kS7B18A91zq1q4dgjKLbJO159r5kr2gyVrSBWmU7DCgf9cMcz__jsu9UicD0xrw=w96-h96",
                ).forEach { (name, logoUrl) ->
                    Column(
                        horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(4.dp),
                        modifier=Modifier.width(54.dp)
                    ) {
                        if(name=="WeTV") Image(painterResource(R.drawable.wetv_logo),contentDescription="WeTV official app logo",contentScale=ContentScale.Fit,modifier=Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)))
                        else AsyncImage(
                            model=logoUrl,
                            contentDescription="$name official app logo",
                            contentScale=ContentScale.Crop,
                            modifier=Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)),
                            placeholder=painterResource(fallback),
                            error=painterResource(fallback)
                        )
                        Text(name, color=Color.White.copy(alpha=.9f), fontSize=7.sp, fontWeight=FontWeight.Bold, maxLines=1)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                repeat(3) { index ->
                    val dotAlpha = if ((System.currentTimeMillis()/420L)%3L == index.toLong()) 1f else .28f
                    Box(Modifier.size(if(index==1) 7.dp else 5.dp).clip(CircleShape).background(Cyan.copy(alpha=dotAlpha)))
                }
            }
        }
        Text(
            "C I N V O   •   C I N E M A  E V E R Y W H E R E",
            modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=34.dp),
            fontSize=8.sp,letterSpacing=1.4.sp,color=Color(0xFFB8AFC8)
        )
    }
}

// Draft UI is deliberately hidden until backend, moderation and device tests are ready.
private const val DISCUSSION_UI_ENABLED = false
private const val PROFILE_EDITOR_UI_ENABLED = false
private const val DONATION_RANKING_UI_ENABLED = false
private data class DiscussionTarget(val provider:String,val key:String,val title:String)

@Composable private fun CinvoApp(language:AppLanguage, onLanguage:(AppLanguage)->Unit) {
    val homeContext=LocalContext.current
    val account=remember { CinvoAccount(homeContext.applicationContext) }
    val accountScope=rememberCoroutineScope()
    var loginPrompt by remember { mutableStateOf(false) }
    var unavailablePrompt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { account.restore() }
    LaunchedEffect(account.profile) { if(account.profile!=null) loginPrompt=false }
    LaunchedEffect(account.profile?.expiresAt) {
        account.profile?.expiresAt?.let { expiry -> val wait=(expiry*1000L-System.currentTimeMillis()).coerceAtLeast(0L);delay(wait);account.restore() }
    }
    val signedIn=account.profile!=null
    if(loginPrompt) AlertDialog(
        onDismissRequest={if(!account.busy)loginPrompt=false},
        title={Text(tr(language,"Buka lebih banyak cerita","Unlock more stories"))},
        text={Column {Text(tr(language,"Masuk ke CINVO dengan Google. Nama dan foto Google Anda dapat digunakan sebagai profil publik CINVO; foto dapat diubah atau dihapus. Login CINVO terpisah dari akun penyedia.","Sign in to CINVO with Google. Your Google name and photo may be used on your public CINVO profile; you can change or remove the photo. CINVO sign-in is separate from provider accounts."));if(account.error!=null && account.error!="cancelled") {Spacer(Modifier.height(8.dp));Text(tr(language,"Belum bisa masuk. Periksa koneksi dan coba lagi.","Could not sign in. Check your connection and retry."))};if(account.busy){Spacer(Modifier.height(8.dp));LinearProgressIndicator(Modifier.fillMaxWidth())}}},
        confirmButton={TextButton(enabled=!account.busy,onClick={accountScope.launch {account.signIn(homeContext)}}){Text(tr(language,"Masuk dengan Google","Sign in with Google"))}},
        dismissButton={TextButton(enabled=!account.busy,onClick={loginPrompt=false}){Text(tr(language,"Nanti","Later"))}}
    )
    if(unavailablePrompt) AlertDialog(onDismissRequest={unavailablePrompt=false},title={Text(tr(language,"Belum tersedia","Not available yet"))},text={Text(tr(language,"Platform ini masih dalam pengembangan dan belum dapat dibuka.","This platform is still being developed and cannot be opened yet."))},confirmButton={TextButton(onClick={unavailablePrompt=false}){Text(tr(language,"Tutup","Close"))}})
    var state by remember { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var provider by remember { mutableStateOf(platforms.first { it.id == "moboreels" }) }
    var pickerOpen by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showHome by remember { mutableStateOf(true) }
    var showLibrary by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var showDonationRanking by remember { mutableStateOf(false) }
    var showModeration by remember { mutableStateOf(false) }
    var moderatorAllowed by remember(account.sessionToken) { mutableStateOf(false) }
    LaunchedEffect(account.sessionToken) {
        moderatorAllowed=false
        account.sessionToken?.let { moderatorAllowed=LiveModerationTransport.isModerator(it) }
    }
    var rankingDonationOpen by remember { mutableStateOf(false) }
    var showWallet by remember { mutableStateOf(false) }
    var discussionOpen by remember { mutableStateOf(false) }
    var discussionTarget by remember { mutableStateOf<DiscussionTarget?>(null) }
    var discussionFromCommunity by remember { mutableStateOf(false) }
    var discussionWallet by remember { mutableStateOf(false) }
    var showArchive by remember { mutableStateOf(false) }
    var libraryReturnProfile by remember { mutableStateOf(false) }
    var libraryTab by remember { mutableStateOf("saved") }
    val homeScope = rememberCoroutineScope()
    var shortLoading by remember { mutableStateOf(false) }
    var wetvChannel by remember { mutableStateOf("collection") }
    var wetvAccess by remember { mutableStateOf("free") }
    LaunchedEffect(signedIn) {if(!signedIn && provider.id!="moboreels") {provider=platforms.first {it.id=="moboreels"};state=CatalogState.Loading;query=""} }
    LaunchedEffect(provider, reload, language, showHome, wetvChannel, wetvAccess, signedIn) { if(!showHome && provider.id!="wetv" && !cinvoProviderLocked(provider.id,signedIn)) { state = CatalogState.Loading; state = loadProviderCatalog(provider.id, language, wetvChannel, wetvAccess) } }
    var selected by remember { mutableStateOf<SourceTitle?>(null) }
    var episodeRange by remember(selected?.key) { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf<ReelSession?>(null) }
    var playingWeTV by remember { mutableStateOf<ReelSession?>(null) }
    var officialPage by remember { mutableStateOf<Pair<SourceTitle, String>?>(null) }
    // Keep the display awake only while a playback screen is open. Android removes
    // this window flag's effect when the window is no longer in the foreground.
    // Reset synchronously on session or playback change, before asynchronous
    // entitlement refresh, so one account cannot inherit another's benefit.
    var donorPipEligible by remember(account.sessionToken, playing != null) { mutableStateOf(false) }
    var donorEntitlementRefresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(account.sessionToken, account.profile, playing != null, donorEntitlementRefresh) {
        donorPipEligible = false
        val token = account.sessionToken
        if (playing != null && account.profile != null && token != null) {
            try { donorPipEligible = CinvoCommunityApi.donorEntitlement(token).optBoolean("eligible", false) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { donorPipEligible = false }
        }
    }
    val playbackOpen = playing != null || playingWeTV != null || officialPage != null
    val playbackWindow = (homeContext as? ComponentActivity)?.window
    KeepPlaybackScreenAwake(playbackWindow, playbackOpen)
    fun openProvider(source:String) {val target=platforms.first {it.id==source};if(!target.ready){unavailablePrompt=true;return};if(cinvoProviderLocked(source,signedIn)) {loginPrompt=true;return};provider=target;query="";state=CatalogState.Loading;showProfile=false;showHome=false}
    fun openTitle(title:SourceTitle) {if(cinvoProviderLocked(title.provider,signedIn))loginPrompt=true else selected=title}
    val navHome:()->Unit={showWallet=false;showProfile=false;showLibrary=false;showArchive=false;showHome=true;query=""}
    val navExplore:()->Unit={showWallet=false;showProfile=false;showLibrary=false;showArchive=false;showHome=false;query=""}
    val navLibrary:()->Unit={libraryTab="saved";libraryReturnProfile=false;showWallet=false;showProfile=false;showArchive=false;showLibrary=true;showHome=false}
    val navProfile:()->Unit={showWallet=false;showLibrary=false;showArchive=false;showProfile=true;showHome=false}
    val navShort:()->Unit={
        if(cinvoProviderLocked(provider.id,signedIn)) {loginPrompt=true} else if(!shortLoading) {shortLoading=true;homeScope.launch {
            try {
                val catalog=if(state is CatalogState.Ready && provider.id!="wetv") state else loadProviderCatalog(provider.id,language)
                val candidate=(catalog as? CatalogState.Ready)?.titles?.firstOrNull()
                if(candidate!=null) {
                    val detail=loadDetail(candidate,language==AppLanguage.ID)
                    if(detail is DetailState.Ready) {
                        val index=detail.value.episodes.indexOfFirst { it.locked==false }.let { if(it<0 && candidate.provider=="wetv") 0 else it }
                        if(index>=0) {if(candidate.provider=="wetv")playingWeTV=ReelSession(detail.value,index,candidate) else playing=ReelSession(detail.value,index,candidate)} else selected=candidate
                    } else selected=candidate
                }
            } finally {shortLoading=false}
        }}
    }
    BackHandler(enabled = officialPage != null) { officialPage = null }
    if (officialPage != null) {
        val page=officialPage!!
        ArchivedOfficialPlayer(page.first.provider,page.second,language,onPlaybackReady={GlobalTrending.record(homeContext,page.first.provider,page.first.sourceId)}) { officialPage = null }
        return
    }
    BackHandler(enabled = playingWeTV != null) { playingWeTV = null }
    if (playingWeTV != null) { WeTVSessionPlayer(playingWeTV!!,language,onEpisodeIndex={episodeRange=it/50}) { playingWeTV = null }; return }
    BackHandler(enabled = playing != null) { playing = null }
    if (playing != null) { ReelPlayer(playing!!,language,account,donorPipEligible,onLogin={loginPrompt=true},onDonorRefresh={donorEntitlementRefresh++},onEpisodeIndex={episodeRange=it/50}) { playing = null }; return }
    fun leaveDiscussion() {
        if(discussionWallet) discussionWallet=false
        else if(discussionFromCommunity) { discussionTarget=null;discussionFromCommunity=false }
        else discussionOpen=false
    }
    BackHandler(enabled = discussionOpen) { leaveDiscussion() }
    if(discussionOpen) {
        val target=discussionTarget
        if(discussionWallet) CinvoWalletRoute(language==AppLanguage.ID,account,onBack={discussionWallet=false},onLogin={loginPrompt=true})
        else CinvoDiscussionScreen(language==AppLanguage.ID,account,target?.provider,target?.key,target?.title,onBack={leaveDiscussion()},onLogin={loginPrompt=true},onTopUp={discussionWallet=true},onOpenThread={provider,key -> discussionTarget=DiscussionTarget(provider,key,provider.uppercase());discussionFromCommunity=true})
        return
    }
    BackHandler(enabled = selected != null) { selected = null }
    if (selected != null) { SeriesScreen(selected!!, language, selectedRange=episodeRange, onRangeChange={episodeRange=it}, onBack = { selected = null }, onDiscussion = { selected?.let { discussionTarget=DiscussionTarget(it.provider,it.sourceId,it.title);discussionFromCommunity=false;discussionOpen=true } }, onOfficial = { title, url -> officialPage = title to url }, onPlay = { detail, page -> episodeRange=page/50;if (detail.source.provider == "wetv") playingWeTV = ReelSession(detail,page,selected ?: detail.source) else playing = ReelSession(detail,page,selected ?: detail.source) }); return }
    BackHandler(enabled = showDonationRanking && !rankingDonationOpen) { showDonationRanking=false }
    if(showDonationRanking) {
        CinvoDonationRanking(language==AppLanguage.ID,onBack={showDonationRanking=false},onDonate={rankingDonationOpen=true})
        if(rankingDonationOpen) ProfileDonationDialog(language,account) { rankingDonationOpen=false }
        return
    }
    BackHandler(enabled = showModeration) { showModeration=false }
    if(showModeration) { CinvoModerationScreen(language==AppLanguage.ID,account.sessionToken,onBack={showModeration=false}); return }
    BackHandler(enabled = showProfileEditor) { showProfileEditor=false }
    if(showProfileEditor) { CinvoProfileRoute(language==AppLanguage.ID,account,onBack={showProfileEditor=false},onLogin={loginPrompt=true}); return }
    BackHandler(enabled = showArchive) { showArchive=false;showProfile=true }
    if(showArchive) { ArchiveScreen(language,onBack={showArchive=false;showProfile=true}); return }
    BackHandler(enabled = showWallet) { showWallet=false;showProfile=true }
    if(showWallet) { NavigationFrame(language,"profile",shortLoading,navHome,navExplore,navShort,navLibrary,navProfile) { CinvoWalletRoute(language==AppLanguage.ID,account,onBack={showWallet=false;showProfile=true},onLogin={loginPrompt=true}) }; return }
    BackHandler(enabled = showProfile) { showProfile=false;showHome=true }
    if(showProfile) { NavigationFrame(language,"profile",shortLoading,navHome,navExplore,navShort,navLibrary,navProfile) { GuestProfile(language,account=account,onLogin={loginPrompt=true},onLogout={clearCinvoDonationCookie();accountScope.launch {account.signOut()}},onBack=navHome,onLibrary={tab -> libraryTab=tab;libraryReturnProfile=true;showProfile=false;showLibrary=true},onArchive={showProfile=false;showArchive=true},onWallet={showProfile=false;showWallet=true},onCommunity={discussionTarget=null;discussionFromCommunity=false;discussionOpen=true},onEditProfile={showProfileEditor=true},onRanking={showDonationRanking=true},moderatorAllowed=moderatorAllowed,onModeration={showModeration=true},onProvider={source -> openProvider(source)}) }; return }
    BackHandler(enabled = showLibrary) { showLibrary=false;if(libraryReturnProfile)showProfile=true else showHome=true }
    if(showLibrary) { NavigationFrame(language,"library",shortLoading,navHome,navExplore,navShort,navLibrary,navProfile) { LibraryScreen(language,initialTab=libraryTab,onBack={showLibrary=false;if(libraryReturnProfile)showProfile=true else showHome=true},onOpen={ openTitle(it) }) }; return }
    if(showHome) {
        CinemaHome(language=language,signedIn=signedIn,onLanguage=onLanguage,onOpen={openTitle(it)},onLibrary={libraryTab="saved";libraryReturnProfile=false;showLibrary=true;showHome=false},onProfile={showProfile=true;showHome=false},onBrowse={source -> openProvider(source) },shortLoading=shortLoading,onShort={candidate ->
            if(cinvoProviderLocked(candidate.provider,signedIn)) {loginPrompt=true} else if(!shortLoading) { shortLoading=true;homeScope.launch {
                try { val detail=loadDetail(candidate,language==AppLanguage.ID)
                    if(detail is DetailState.Ready) { val page=detail.value.episodes.indexOfFirst { it.locked==false }; if(page>=0) {if(candidate.provider=="wetv")playingWeTV=ReelSession(detail.value,page,candidate) else playing=ReelSession(detail.value,page,candidate)} else selected=candidate }
                    else selected=candidate
                } finally { shortLoading=false }
            } }
        })
        return
    }
    BackHandler { showHome=true;query="" }
    if (pickerOpen) {
        AlertDialog(onDismissRequest={pickerOpen=false}, title={Text(tr(language,"Pilih platform","Choose platform"))},
            text={ Column(Modifier.verticalScroll(rememberScrollState()).testTag("platform-picker-list")) { platforms.forEach { platform ->
                TextButton(onClick={if(cinvoProviderLocked(platform.id,signedIn)){pickerOpen=false;loginPrompt=true}else {if(provider != platform){state=CatalogState.Loading;provider=platform;query=""};pickerOpen=false}},enabled=platform.ready,modifier=Modifier.fillMaxWidth()) {
                    if(platform.ready) { ProviderLogo(platform.id,28.dp);Spacer(Modifier.width(10.dp)) }
                    Text(platform.display,modifier=Modifier.weight(1f),color=if(platform.ready)Color.White else Muted)

                    if(!platform.ready) Text(tr(language,"Belum tersedia","Not available"),fontSize=10.sp,color=Muted)
                    else if(cinvoProviderLocked(platform.id,signedIn)) Text("🔒  "+tr(language,"Masuk","Sign in"),fontSize=10.sp,color=Muted)
                    else if(platform.id==provider.id) Text("✓",color=Cyan)
                }
            } } }, confirmButton={TextButton(onClick={pickerOpen=false}){Text(tr(language,"Tutup","Close"))}})
    }
    if(provider.id=="wetv") {
        NavigationFrame(language,"explore",shortLoading,navHome,navExplore,navShort,navLibrary,navProfile) { WeTVCatalogScreen(language,onBack=navHome,onPicker={pickerOpen=true},onLanguage={onLanguage(if(language==AppLanguage.ID) AppLanguage.EN else AppLanguage.ID)},onOpen={selected=it}) }
        return
    }
    var selectedCategory by remember(provider.id) { mutableStateOf("all") }
    val allTitles = (state as? CatalogState.Ready)?.titles.orEmpty()
    val categories = if(provider.id=="wetv" && wetvChannel=="collection") listOf("Mini Series","Drama").filter { category -> allTitles.any { it.category==category } } else emptyList()
    val titles = allTitles.filter { matchesQuery(query, it.title, it.provider) && (selectedCategory=="all" || it.category==selectedCategory) }
    NavigationFrame(language,"explore",shortLoading,navHome,navExplore,navShort,navLibrary,navProfile) {
    Surface(Modifier.fillMaxSize(),color=Background) {
        LazyColumn(modifier=Modifier.fillMaxSize().statusBarsPadding().testTag("catalog-list"),contentPadding=PaddingValues(bottom=36.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={showHome=true;query=""},contentPadding=PaddingValues(horizontal=4.dp)) { Text("‹",fontSize=24.sp,color=Color.White) }
                    Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Fit)
                    Spacer(Modifier.width(10.dp))
                    Column { Row { Text("CIN",fontSize=20.sp,fontWeight=FontWeight.Black);Text("VO",fontSize=20.sp,fontWeight=FontWeight.Black,color=Pink) };Text("STORIES BEYOND LIMITS.",fontSize=8.sp,color=Muted,letterSpacing=.5.sp) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={state=CatalogState.Loading;onLanguage(if(language==AppLanguage.ID)AppLanguage.EN else AppLanguage.ID)},contentPadding=PaddingValues(horizontal=8.dp)) {Text(if(language==AppLanguage.ID)"ID  /  EN" else "EN  /  ID",fontSize=11.sp,color=Cyan,fontWeight=FontWeight.Bold)}
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal=18.dp).height(198.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF202957),Color(0xFF55235C),Color(0xFF25172E))))) {
                    val featured = (state as? CatalogState.Ready)?.titles?.firstOrNull { it.coverUrl != null }
                    CinvoPosterImage(featured?.coverUrl,modifier=Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF318102A),Color(0xD8241735),Color(0x33241735)))))
                    Box(Modifier.align(Alignment.TopEnd).offset(x=34.dp,y=(-50).dp).size(180.dp).background(Brush.radialGradient(listOf(Pink.copy(alpha=.25f),Color.Transparent))))
                    Column(Modifier.align(Alignment.CenterStart).padding(20.dp)) {
                        Text("✦  CINVO ORIGINAL EXPERIENCE",color=Cyan,fontSize=9.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(10.dp));Text(tr(language,"Satu layar.\nBanyak cerita.","One screen.\nEndless stories."),fontSize=27.sp,lineHeight=31.sp,fontWeight=FontWeight.Black)
                        Spacer(Modifier.height(10.dp));Text(if(provider.id=="wetv") tr(language,"Drama dan cerita untuk setiap suasana.","Drama and stories for every mood.") else tr(language,"Drama pendek untuk setiap suasana.","Short dramas for every mood."),fontSize=12.sp,color=Color(0xFFDED4E5)); Spacer(Modifier.height(12.dp)); Text(tr(language,"✦  Jelajahi  ·  ","✦  Explore  ·  ")+provider.display,fontSize=10.sp,fontWeight=FontWeight.Bold,color=Cyan)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    platforms.filter { it.ready }.forEach { source ->
                        val active = provider.id == source.id
                        Row(Modifier.clip(RoundedCornerShape(50)).background(if(active) Pink.copy(alpha=.25f) else Panel).clickable { if(cinvoProviderLocked(source.id,signedIn))loginPrompt=true else if(provider != source){state=CatalogState.Loading;provider=source;query=""} }.semantics { contentDescription="Platform ${source.display}" }.padding(horizontal=8.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                            ProviderLogo(source.id,20.dp);Spacer(Modifier.width(6.dp))
                            Text(source.display+(if(cinvoProviderLocked(source.id,signedIn)) "  🔒" else ""),modifier=Modifier.clearAndSetSemantics { },color=if(active) Color.White else Muted,fontSize=10.sp,fontWeight=FontWeight.Bold,maxLines=1)
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.Bottom) {
                    Column {Text(tr(language,"PILIHAN UNTUKMU","CURATED FOR YOU"),color=Pink,fontSize=9.sp,fontWeight=FontWeight.Bold,letterSpacing=1.sp);Spacer(Modifier.height(5.dp));Text(tr(language,"Jelajahi cerita","Discover stories"),fontSize=22.sp,fontWeight=FontWeight.Black)}
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={pickerOpen=true},contentPadding=PaddingValues(horizontal=4.dp)) { Text(provider.display+(if(state is CatalogState.Ready) " · ${titles.size} ▾" else " ▾"),color=Cyan,fontSize=11.sp,fontWeight=FontWeight.Bold) }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp),singleLine=true,placeholder={Text(tr(language,"Cari judul...","Search titles..."),color=Muted,fontSize=13.sp)},leadingIcon={Text("⌕",color=Cyan,fontSize=22.sp)},shape=RoundedCornerShape(14.dp),colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Panel,focusedContainerColor=Panel,unfocusedBorderColor=Color.Transparent,focusedBorderColor=Purple))
                if(provider.id=="wetv") {
                    Spacer(Modifier.height(14.dp))
                    Text(tr(language,"Saluran WeTV","WeTV channels"),modifier=Modifier.padding(horizontal=20.dp),fontSize=12.sp,fontWeight=FontWeight.Bold,color=Color.White)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp).testTag("wetv-channels"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf("collection","all","series","variety","movies","anime","documentary","children").forEach { channel ->
                            val label=when(channel) { "collection" -> tr(language,"Koleksi CINVO","CINVO collection");"all" -> tr(language,"Semua","All");"series" -> tr(language,"Serial","TV Series");"variety" -> "Variety Show";"movies" -> tr(language,"Film","Movies");"anime" -> "Anime";"documentary" -> tr(language,"Dokumenter","Documentary");else -> tr(language,"Anak","Children") }
                            Text(label,modifier=Modifier.clip(RoundedCornerShape(50.dp)).background(if(wetvChannel==channel) Pink.copy(alpha=.25f) else Panel).clickable { if(wetvChannel!=channel){state=CatalogState.Loading;wetvChannel=channel;selectedCategory="all"} }.testTag("wetv-channel-$channel").padding(horizontal=15.dp,vertical=9.dp),fontSize=11.sp,color=if(wetvChannel==channel) Color.White else Muted,fontWeight=FontWeight.Bold)
                        }
                    }
                    if(wetvChannel!="collection") {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp).testTag("wetv-access-filters"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            listOf("all","free","vip").forEach { access ->
                                val label=when(access) { "all" -> tr(language,"Semua konten","All content");"free" -> tr(language,"Gratis","Free");else -> "VIP" }
                                Text(label,modifier=Modifier.clip(RoundedCornerShape(50.dp)).background(if(wetvAccess==access) Purple.copy(alpha=.4f) else Panel).clickable { if(wetvAccess!=access){state=CatalogState.Loading;wetvAccess=access} }.testTag("wetv-access-$access").padding(horizontal=15.dp,vertical=9.dp),fontSize=11.sp,color=Color.White)
                            }
                        }
                        Text(tr(language,"Halaman pertama WeTV; akses tiap episode dapat berbeda.","First page from WeTV; access may vary by episode."),modifier=Modifier.padding(start=20.dp,end=20.dp,top=8.dp),fontSize=10.sp,color=Muted)
                    }
                }
                if(categories.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(tr(language,"Kategori WeTV","WeTV categories"),modifier=Modifier.padding(horizontal=20.dp),fontSize=12.sp,fontWeight=FontWeight.Bold,color=Color.White)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp).testTag("wetv-categories"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        (listOf("all")+categories).forEach { category ->
                            val active=selectedCategory==category
                            val label=if(category=="all") tr(language,"Semua","All") else category
                            Text(label,modifier=Modifier.clip(RoundedCornerShape(50)).background(if(active) Pink.copy(alpha=.25f) else Panel).clickable { selectedCategory=category }.testTag("wetv-category-"+category).padding(horizontal=15.dp,vertical=9.dp),fontSize=11.sp,color=if(active) Color.White else Muted,fontWeight=FontWeight.Bold)
                        }
                    }
                }
                if((state as? CatalogState.Ready)?.cachedSource==true) Text(tr(language,"Katalog cadangan ReelShort; judul dan episode dapat berubah. Buka pemutar resmi untuk memeriksa akses.","ReelShort fallback catalog; titles and episodes may change. Open the official player to check access."),modifier=Modifier.padding(start=20.dp,end=20.dp,top=12.dp).testTag("reelshort-catalog-notice"),color=Muted,fontSize=11.sp,lineHeight=15.sp)
                Spacer(Modifier.height(16.dp))
                if(query.isBlank() && titles.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(tr(language,"✦ Pilihan dari sumber","✦ Picks from the source"),fontWeight=FontWeight.Bold,fontSize=15.sp,color=Color.White,modifier=Modifier.weight(1f))
                        Text(tr(language,"Geser ↔","Swipe ↔"),fontSize=10.sp,color=Muted)
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.fillMaxWidth()) {
                        items(titles.take(8),key={it.key}) { title -> MiniPoster(title,language,onOpen={selected=title}) }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(tr(language,"Semua koleksi","All titles"),modifier=Modifier.padding(horizontal=20.dp),fontWeight=FontWeight.Bold,fontSize=15.sp)
                    Spacer(Modifier.height(8.dp))
                }
            }
            when (state) {
                CatalogState.Loading -> item { LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) { items(4) { PosterLoadingCard() } } }
                CatalogState.Unavailable -> item { Column(Modifier.padding(20.dp)) { Text(tr(language,"Katalog belum dapat dimuat.","The catalog is unavailable."),color=Color.White);Spacer(Modifier.height(6.dp));Text(tr(language,"Periksa koneksi dan coba lagi.","Check your connection and try again."),color=Muted,fontSize=12.sp);TextButton(onClick={reload++}){Text(tr(language,"Coba lagi","Try again"),color=Cyan)} } }
                is CatalogState.Ready -> {
                    if(titles.isEmpty()) item { Text(tr(language,"Tidak ada judul yang cocok.","No matching titles."),color=Muted,modifier=Modifier.padding(20.dp)) }
                    items(titles.chunked(2),key={ row -> row.first().key }) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            row.forEach { title -> Box(Modifier.weight(1f)) { SourceCard(title,language) { selected=title } } }
                            if(row.size==1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp));Text(tr(language,"Katalog dari platform terpilih. Ketersediaan video dan subtitle mengikuti sumber.","Catalog from the selected platform. Video and subtitle availability depends on the source."),color=Muted,fontSize=11.sp,lineHeight=17.sp,modifier=Modifier.padding(horizontal=20.dp)) }
        }
    }
    }
}

private val wetvBrowseChannels=listOf("all","anime","movies","series","variety","documentary","children")
private fun wetvChannelLabel(channel:String,language:AppLanguage):String = when(channel) {
    "all" -> tr(language,"🔥 Populer di WeTV","🔥 Popular on WeTV")
    "anime" -> "Anime"
    "movies" -> tr(language,"Film","Movies")
    "series" -> tr(language,"Serial","TV Series")
    "variety" -> "Variety Show"
    "documentary" -> tr(language,"Dokumenter","Documentary")
    "children" -> tr(language,"Anak","Children")
    else -> if(channel.startsWith("collection:")) channel.substringAfter(":")+" · CINVO" else tr(language,"Koleksi CINVO","CINVO collection")
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun WeTVCatalogScreen(language:AppLanguage,onBack:()->Unit,onPicker:()->Unit,onLanguage:()->Unit,onOpen:(SourceTitle)->Unit) {
    var channel by remember { mutableStateOf<String?>(null) }
    var access by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var shelves by remember(language,retry) { mutableStateOf<Map<String,CatalogState>>(emptyMap()) }
    var collection by remember(language,retry) { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var browse by remember { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var pageOffset by remember { mutableIntStateOf(0) }
    var loadingMore by remember { mutableStateOf(false) }
    var moreError by remember { mutableStateOf(false) }
    var browseGeneration by remember { mutableIntStateOf(0) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(language,retry) {
        supervisorScope {
            (wetvBrowseChannels.map { key -> async { val loaded=loadProviderCatalog("wetv",language,key,"all",0);shelves=shelves+(key to loaded) } }+async { collection=loadProviderCatalog("wetv",language) }).awaitAll()
        }
    }
    LaunchedEffect(channel,access,language,retry) {
        browseGeneration++
        val selected=channel ?: return@LaunchedEffect
        browse=CatalogState.Loading;pageOffset=0;moreError=false;loadingMore=false
        browse=if(selected.startsWith("collection:")) {
            val loaded=loadProviderCatalog("wetv",language)
            if(loaded is CatalogState.Ready) CatalogState.Ready(loaded.titles.filter { it.category==selected.substringAfter(":") }) else loaded
        } else loadProviderCatalog("wetv",language,selected,access,0)
    }
    BackHandler(enabled=channel!=null) { channel=null;query="" }
    val popular=(shelves["all"] as? CatalogState.Ready)?.titles.orEmpty().filter { it.coverUrl!=null }.take(8)
    val hero=rememberPagerState(pageCount={popular.size})
    LaunchedEffect(popular) {
        if(popular.size>1) while(true) {delay(5000);if(!hero.isScrollInProgress) hero.animateScrollToPage((hero.currentPage+1)%popular.size)}
    }
    val active=channel
    val displayed=(browse as? CatalogState.Ready)?.titles.orEmpty().filter { matchesQuery(query,it.title,it.provider) }
    Surface(Modifier.fillMaxSize(),color=Background) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("catalog-list"),contentPadding=PaddingValues(bottom=36.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={if(active!=null){channel=null;query=""}else onBack()},contentPadding=PaddingValues(horizontal=5.dp)) {Text("‹",fontSize=25.sp,color=Color.White)}
                    ProviderLogo("wetv",32.dp);Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {Text("WeTV",fontSize=20.sp,fontWeight=FontWeight.Black);Text("CINVO",color=Pink,fontSize=9.sp,letterSpacing=1.sp)}
                    TextButton(onClick=onLanguage) {Text(if(language==AppLanguage.ID) "ID / EN" else "EN / ID",color=Cyan,fontSize=11.sp)}
                    TextButton(onClick=onPicker) {Text("WeTV ▾",color=Color.White,fontSize=11.sp)}
                }
                if(active==null && popular.isNotEmpty()) {
                    HorizontalPager(state=hero,modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp).height(225.dp).clip(RoundedCornerShape(22.dp)).testTag("wetv-featured")) { index ->
                        val title=popular[index]
                        Box(Modifier.fillMaxSize().background(Panel).clickable {onOpen(title)}) {
                            CinvoPosterImage(rememberPosterUrl(title),modifier=Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33100B19),Color(0xEE100B19)))))
                            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                                Text(tr(language,"🔥 POPULER DI WETV","🔥 POPULAR ON WETV"),color=Cyan,fontSize=10.sp,fontWeight=FontWeight.Bold)
                                Spacer(Modifier.height(6.dp));Text(title.title,color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Black,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Spacer(Modifier.height(8.dp));Text(tr(language,"Lihat episode  →","View episodes  →"),color=Color.White,fontSize=11.sp)
                            }
                            Text("${index+1} / ${popular.size}",modifier=Modifier.align(Alignment.BottomEnd).padding(15.dp),color=Color.White,fontSize=10.sp)
                        }
                    }
                }
                if(active!=null) {
                    Text(wetvChannelLabel(active,language),modifier=Modifier.padding(horizontal=20.dp,vertical=10.dp),fontSize=23.sp,fontWeight=FontWeight.Black)
                    if(!active.startsWith("collection:")) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp).testTag("wetv-access-filters"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            listOf("all","free","vip").forEach { item ->
                                val label=when(item){"all"->tr(language,"Semua","All");"free"->tr(language,"Gratis","Free");else->"VIP"}
                                FilterChip(selected=access==item,onClick={access=item;query=""},label={Text(label)},modifier=Modifier.testTag("wetv-access-$item"))
                            }
                        }
                    }
                    OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),singleLine=true,placeholder={Text(tr(language,"Cari di judul yang sudah dimuat","Search loaded titles"),fontSize=12.sp)},leadingIcon={Text("⌕",color=Cyan)},shape=RoundedCornerShape(14.dp))
                } else {
                    Spacer(Modifier.height(20.dp))
                    Text(tr(language,"Jelajahi saluran","Explore channels"),modifier=Modifier.padding(horizontal=20.dp),fontWeight=FontWeight.Bold,fontSize=16.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=18.dp,vertical=8.dp).testTag("wetv-channels"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        wetvBrowseChannels.forEach { key -> FilterChip(selected=false,onClick={access="all";channel=key;query=""},label={Text(wetvChannelLabel(key,language).removePrefix("🔥 "))},modifier=Modifier.testTag("wetv-channel-$key")) }
                    }
                }
            }
            if(active==null) {
                wetvBrowseChannels.forEach { key ->
                    item(key="shelf-$key") {
                        val content=shelves[key]
                        Row(Modifier.fillMaxWidth().padding(start=20.dp,end=12.dp,top=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(wetvChannelLabel(key,language),modifier=Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Bold)
                            TextButton(onClick={access="all";channel=key;query=""},modifier=Modifier.testTag("wetv-see-all-$key")){Text(tr(language,"Lihat semua","See all"),color=Cyan,fontSize=11.sp)}
                        }
                        when(content) {
                            null, CatalogState.Loading -> LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){items(4){PosterLoadingCard()}}
                            CatalogState.Unavailable -> TextButton(onClick={retry++},modifier=Modifier.padding(start=12.dp)){Text(tr(language,"Gagal memuat · Coba lagi","Could not load · Retry"),color=Muted)}
                            is CatalogState.Ready -> if(content.titles.isEmpty()) Text(tr(language,"Belum ada judul.","No titles available."),modifier=Modifier.padding(horizontal=20.dp),color=Muted,fontSize=12.sp) else LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.testTag("wetv-shelf-$key")){items(content.titles,key={it.key}){title->MiniPoster(title,language){onOpen(title)}}}
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
                val items=(collection as? CatalogState.Ready)?.titles.orEmpty()
                listOf("Mini Series","Drama").forEach { category ->
                    val list=items.filter { it.category==category }
                    if(list.isNotEmpty()) item(key="collection-$category") {
                        Row(Modifier.fillMaxWidth().padding(start=20.dp,end=12.dp,top=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text("$category · CINVO",modifier=Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Bold)
                            TextButton(onClick={channel="collection:$category";query=""},modifier=Modifier.testTag("wetv-collection-$category")){Text(tr(language,"Lihat semua","See all"),color=Cyan,fontSize=11.sp)}
                        }
                        LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){items(list,key={it.key}){title->MiniPoster(title,language){onOpen(title)}}}
                    }
                }
            } else when(val result=browse) {
                CatalogState.Loading -> item {LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){items(4){PosterLoadingCard()}}}
                CatalogState.Unavailable -> item {TextButton(onClick={retry++},modifier=Modifier.padding(20.dp)){Text(tr(language,"Gagal memuat · Coba lagi","Could not load · Retry"))}}
                is CatalogState.Ready -> {
                    if(displayed.isEmpty()) item {Text(tr(language,"Tidak ada judul yang cocok di halaman yang dimuat.","No matching titles in loaded pages."),color=Muted,modifier=Modifier.padding(20.dp))}
                    items(displayed.chunked(2),key={it.first().key}) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            row.forEach { title -> Box(Modifier.weight(1f)){SourceCard(title,language){onOpen(title)}} };if(row.size==1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if(result.hasNextPage && !active.startsWith("collection:")) item {
                        Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            if(moreError) Text(tr(language,"Halaman berikutnya belum dapat dimuat.","Could not load the next page."),color=Muted,fontSize=11.sp)
                            TextButton(enabled=!loadingMore,onClick={
                                loadingMore=true;moreError=false
                                val expectedChannel=active;val expectedAccess=access;val expectedGeneration=browseGeneration;val next=pageOffset+30
                                scope.launch {
                                    val page=loadProviderCatalog("wetv",language,expectedChannel,expectedAccess,next)
                                    if(channel==expectedChannel && access==expectedAccess && browseGeneration==expectedGeneration) {
                                        if(page is CatalogState.Ready) {browse=CatalogState.Ready((result.titles+page.titles).distinctBy{it.key},page.hasNextPage);pageOffset=next} else moreError=true
                                        loadingMore=false
                                    }
                                }
                            },modifier=Modifier.testTag("wetv-load-more")){Text(if(loadingMore) tr(language,"Memuat…","Loading…") else tr(language,"Muat lebih banyak","Load more"),color=Cyan)}
                        }
                    }
                }
            }
            item {Text(tr(language,"Urutan dan saluran mengikuti WeTV. Akses episode mengikuti sumber.","Order and channels follow WeTV. Episode access follows the source."),modifier=Modifier.padding(20.dp),fontSize=10.sp,color=Muted)}
        }
    }
}

@Composable private fun PosterShimmer(modifier: Modifier = Modifier,brandSize:androidx.compose.ui.unit.Dp? = null) {
    val transition = rememberInfiniteTransition(label="poster-shimmer")
    val shift by transition.animateFloat(
        initialValue=-1f,
        targetValue=2f,
        animationSpec=infiniteRepeatable(tween(1100,easing=LinearEasing)),
        label="poster-shimmer-shift"
    )
    Box(
        modifier.background(
            Brush.linearGradient(
                colors=listOf(Color(0xFF20232D),Color(0xFF3A3E4B),Color(0xFF20232D)),
                start=Offset(shift*420f,0f),
                end=Offset((shift+1f)*420f,420f)
            )
        ),contentAlignment=Alignment.Center
    ) {
        if(brandSize!=null) Image(painterResource(R.drawable.cinvo_brand),contentDescription=null,contentScale=ContentScale.Fit,modifier=Modifier.size(brandSize).clip(RoundedCornerShape(10.dp)).alpha(.72f).testTag("shimmer-cinvo-brand"))
    }
}

@Composable private fun CinvoPosterImage(
    model: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    onError: (() -> Unit)? = null
) {
    var loading by remember(model) { mutableStateOf(!model.isNullOrBlank()) }
    Box(modifier.background(Panel)) {
        AsyncImage(
            model=model,
            contentDescription=null,
            contentScale=contentScale,
            placeholder=painterResource(R.drawable.cinvo_poster_fallback),
            error=painterResource(R.drawable.cinvo_poster_fallback),
            fallback=painterResource(R.drawable.cinvo_poster_fallback),
            onLoading={ loading=true },
            onSuccess={ loading=false },
            onError={ loading=false;onError?.invoke() },
            modifier=Modifier.fillMaxSize()
        )
        if(loading) PosterShimmer(Modifier.fillMaxSize(),brandSize=42.dp)
    }
}

@Composable internal fun PosterLoadingCard(modifier: Modifier = Modifier) {
    Column(modifier.width(114.dp).clip(RoundedCornerShape(14.dp)).background(Panel)) {
        PosterShimmer(Modifier.fillMaxWidth().height(147.dp),brandSize=42.dp)
        Spacer(Modifier.height(8.dp))
        PosterShimmer(Modifier.fillMaxWidth(.78f).padding(horizontal=8.dp).height(9.dp))
        Spacer(Modifier.height(6.dp))
        PosterShimmer(Modifier.fillMaxWidth(.58f).padding(horizontal=8.dp).height(9.dp))
        Spacer(Modifier.height(10.dp))
    }
}

@Composable private fun EpisodeLoadingRows() {
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)) {
        repeat(5) {
            Row(
                Modifier.fillMaxWidth().padding(vertical=5.dp).clip(RoundedCornerShape(14.dp)).background(Panel).padding(14.dp),
                verticalAlignment=Alignment.CenterVertically
            ) {
                PosterShimmer(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)),brandSize=22.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                    PosterShimmer(Modifier.fillMaxWidth(.46f).height(12.dp).clip(RoundedCornerShape(6.dp)))
                    PosterShimmer(Modifier.fillMaxWidth(.72f).height(9.dp).clip(RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}

@Composable private fun ProfileMenu(icon:Int,title:String,subtitle:String,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1C1930)).clickable(onClick=onClick).padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(43.dp).clip(RoundedCornerShape(13.dp)).background(Purple.copy(alpha=.25f)),contentAlignment=Alignment.Center) { Icon(painterResource(icon),contentDescription=null,tint=Color(0xFFD187FF),modifier=Modifier.size(24.dp)) }
        Spacer(Modifier.width(14.dp));Column(Modifier.weight(1f)) { Text(title,color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold);Text(subtitle,color=Muted,fontSize=11.sp,lineHeight=15.sp) }
        Icon(painterResource(R.drawable.ic_cinvo_chevron),contentDescription=null,tint=Muted,modifier=Modifier.size(22.dp))
    }
}

@Composable private fun GuestProfile(language:AppLanguage,account:CinvoAccount,onLogin:()->Unit,onLogout:()->Unit,onBack:()->Unit,onLibrary:(String)->Unit,onArchive:()->Unit,onWallet:()->Unit,onCommunity:()->Unit,onEditProfile:()->Unit,onRanking:()->Unit,moderatorAllowed:Boolean,onModeration:()->Unit,onProvider:(String)->Unit) {
    val context=LocalContext.current
    var share by remember { mutableStateOf(GlobalTrending.enabled(context)) }
    var donationOpen by remember { mutableStateOf(false) }
    var ratingOpen by remember { mutableStateOf(false) }
    var profilePhoto by remember(account.sessionToken) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(account.sessionToken) {
        profilePhoto=null
        val session=account.sessionToken ?: return@LaunchedEffect
        repeat(5) { attempt ->
            try {
                val data=CinvoCommunityApi.myProfile(session)
                val id=data.getJSONObject("profile").optString("publicId").takeIf { it.isNotBlank() && it!="null" }
                if(id!=null && data.optBoolean("avatarUploadAvailable",false)) {
                    val image=loadApprovedProfileAvatar(id)
                    if(image!=null){profilePhoto=image;return@LaunchedEffect}
                }
            } catch(c:CancellationException){throw c} catch(_:Exception){return@LaunchedEffect}
            if(attempt<4)delay(1500)
        }
    }
    Surface(Modifier.fillMaxSize(),color=Background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal=18.dp).testTag("guest-profile")) {
            Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=onBack,contentPadding=PaddingValues(horizontal=4.dp)) { Text("‹",color=Color.White,fontSize=26.sp) }
                Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO",modifier=Modifier.size(37.dp).clip(RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(10.dp));Text("CINVO",fontWeight=FontWeight.Black,color=Color.White,fontSize=20.sp)
            }
            Spacer(Modifier.height(16.dp));Text(tr(language,"Profil","Profile"),fontSize=28.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text(tr(language,"Kelola pustaka dan pengaturan Anda","Manage your library and settings"),color=Muted,fontSize=12.sp)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF272147),Color(0xFF18162D)))).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Cyan,Purple))),contentAlignment=Alignment.Center) { Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF221D3A)),contentAlignment=Alignment.Center) { val photo=profilePhoto;if(photo!=null)Image(photo.asImageBitmap(),contentDescription=tr(language,"Foto profil","Profile photo"),contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize().testTag("cinvo-account-avatar")) else Icon(painterResource(R.drawable.ic_cinvo_person),contentDescription=null,tint=Color.White,modifier=Modifier.size(34.dp)) } }
                Spacer(Modifier.width(14.dp));Column { Text(account.profile?.displayName ?: tr(language,"Profil Tamu","Guest profile"),fontSize=18.sp,fontWeight=FontWeight.Black,color=Color.White);Spacer(Modifier.height(4.dp));Text(if(account.profile!=null) tr(language,"Akun CINVO · Google","CINVO account · Google") else tr(language,"Data pustaka tersimpan di perangkat ini.","Library data stays on this device."),fontSize=11.sp,color=Muted,lineHeight=15.sp) }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(enabled=!account.busy,onClick=if(account.profile==null) onLogin else onLogout,modifier=Modifier.testTag("cinvo-account-action")){Text(if(account.profile==null)tr(language,"Masuk dengan Google","Sign in with Google") else tr(language,"Keluar dari akun CINVO","Sign out of CINVO"),color=Cyan)}
            if(PROFILE_EDITOR_UI_ENABLED) TextButton(onClick=onEditProfile,modifier=Modifier.testTag("open-public-profile")){Text(tr(language,"Edit profil publik","Edit public profile"),color=Cyan)}
            if(account.error!=null && account.error!="cancelled")Text(tr(language,"Status akun belum dapat diperbarui. Coba lagi.","Account status could not be updated. Try again."),color=Muted,fontSize=11.sp)
            Spacer(Modifier.height(14.dp))
            Image(painterResource(R.drawable.cinvo_profile_donation),contentDescription=tr(language,"Donasi CINVO","Support CINVO"),contentScale=ContentScale.Fit,modifier=Modifier.fillMaxWidth(.68f).align(Alignment.CenterHorizontally).aspectRatio(836f/266f).clickable(role=Role.Button) { donationOpen=true }.testTag("profile-donation"))
            Spacer(Modifier.height(14.dp))
            ProfileMenu(R.drawable.ic_cinvo_heart,tr(language,"Pustaka saya","My library"),tr(language,"Judul yang disimpan","Saved titles")) { onLibrary("saved") }
            ProfileMenu(R.drawable.ic_cinvo_history,tr(language,"Riwayat tontonan","Watch history"),tr(language,"Lanjutkan cerita Anda","Continue your stories")) { onLibrary("history") }
            ProfileMenu(R.drawable.ic_cinvo_archive,tr(language,"Arsip","Archive"),tr(language,"Platform yang diarsipkan","Archived platforms"),onArchive)
            if(moderatorAllowed) ProfileMenu(R.drawable.ic_cinvo_shield,tr(language,"Moderasi","Moderation"),tr(language,"Periksa komentar dan foto","Review comments and photos"),onModeration)
            ProfileMenu(R.drawable.ic_cinvo_shield,tr(language,"Dompet Coin","Coin wallet"),tr(language,"Saldo dan riwayat transaksi","Balance and transaction history"),onWallet)
            if(DISCUSSION_UI_ENABLED) ProfileMenu(R.drawable.ic_cinvo_heart,tr(language,"Komunitas","Community"),tr(language,"Diskusi cerita CINVO","CINVO story discussions"),onCommunity)
            if(DONATION_RANKING_UI_ENABLED) ProfileMenu(R.drawable.ic_cinvo_heart,tr(language,"Ranking Donasi","Donation ranking"),tr(language,"Donasi publik bulan ini","Public donations this month"),onRanking)
            ProfileMenu(R.drawable.ic_cinvo_heart,tr(language,"Beri rating CINVO","Rate CINVO"),tr(language,"Bintang dan pengalaman","Stars and experience")) { ratingOpen=true }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment=Alignment.CenterVertically) { Icon(painterResource(R.drawable.ic_cinvo_shield),contentDescription=null,tint=Cyan,modifier=Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text(tr(language,"Privasi Trending","Trending privacy"),color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Bold) }
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(tr(language,"Bagikan pemutaran anonim","Share anonymous plays"),modifier=Modifier.weight(1f),color=Color.White,fontSize=13.sp)
                Switch(checked=share,onCheckedChange={share=it;GlobalTrending.setEnabled(context,it)},modifier=Modifier.testTag("profile-trending-switch"))
            }
            Text(tr(language,"Trending menghitung perkiraan awal pemutaran, bukan penonton unik, selama 7 hari kalender UTC. ID judul dan penyedia dikirim; IP di-hash sementara untuk membatasi trafik. Matikan untuk tidak membagikan pemutaran berikutnya.","Trending estimates playback starts, not unique viewers, over 7 UTC calendar days. Title and provider IDs are sent; IP is temporarily hashed for rate limiting. Turn off to stop sharing future plays."),color=Muted,fontSize=11.sp,lineHeight=16.sp)
            Spacer(Modifier.height(24.dp))
            Text(tr(language,"Platform CINVO","CINVO platforms"),color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("profile-providers"),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                platforms.forEach { item ->
                    Column(Modifier.width(58.dp).clickable(enabled=item.ready) { onProvider(item.id) }.semantics { contentDescription=item.display + if(item.ready) "" else if(language==AppLanguage.ID) ", belum tersedia" else ", unavailable" }.testTag("profile-provider-"+item.id),horizontalAlignment=Alignment.CenterHorizontally) {
                        Box {ProviderLogo(item.id,42.dp);if(item.ready && cinvoProviderLocked(item.id,account.profile!=null))Text("🔒",fontSize=13.sp,modifier=Modifier.align(Alignment.BottomEnd).background(Panel,CircleShape))}
                        Spacer(Modifier.height(5.dp));Text(item.display,color=if(item.ready) Color.White else Muted,fontSize=9.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
    if(donationOpen) ProfileDonationDialog(language,account) { donationOpen=false }
    if(ratingOpen) RatingDialog(language==AppLanguage.ID,account,onLogin) { ratingOpen=false }
}

@Composable private fun ArchiveScreen(language:AppLanguage,onBack:()->Unit) {
    Surface(Modifier.fillMaxSize(),color=Background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp).testTag("archive-screen")) {
            TextButton(onClick=onBack) { Text(tr(language,"‹ Kembali","‹ Back"),color=Cyan) }
            Spacer(Modifier.height(16.dp));Text(tr(language,"Arsip","Archive"),fontSize=26.sp,fontWeight=FontWeight.Black,color=Color.White)
            Spacer(Modifier.height(12.dp));Text(tr(language,"Belum ada platform yang diarsipkan.","There are no archived platforms."),color=Muted,fontSize=13.sp)
        }
    }
}

private fun clearCinvoDonationCookie() {
    CookieManager.getInstance().setCookie("https://cinvo.zevo.biz.id/api/donasi", "cinvo_donation_session=; Path=/api/donasi; Max-Age=0; Secure; HttpOnly; SameSite=Strict")
}
@Composable private fun ProfileDonationDialog(language:AppLanguage,account:CinvoAccount,onClose:()->Unit) {
    val context=LocalContext.current
    var pendingQrPoster by remember { mutableStateOf<ByteArray?>(null) }
    val saveQrPoster=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if(uri!=null) pendingQrPoster?.let { bytes -> try { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } } catch (_:Exception) {} }
        pendingQrPoster=null
    }
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.fillMaxWidth(.94f).fillMaxHeight(.84f).clip(RoundedCornerShape(22.dp)).background(Panel)) {
            Row(Modifier.fillMaxWidth().padding(start=16.dp,end=8.dp),verticalAlignment=Alignment.CenterVertically) { Text(tr(language,"Donasi CINVO","Support CINVO"),modifier=Modifier.weight(1f),fontWeight=FontWeight.Bold,color=Color.White);TextButton(onClick=onClose) { Text("✕",color=Color.White) } }
            AndroidView(modifier=Modifier.fillMaxSize(),factory={context -> WebView(context).apply {
                settings.javaScriptEnabled=true;settings.domStorageEnabled=true;settings.allowFileAccess=false;settings.allowContentAccess=false
                addJavascriptInterface(QrDownloadBridge { bytes -> pendingQrPoster=bytes;saveQrPoster.launch("CINVO-Donasi-QRIS.png") },"CinvoDownload")
                webViewClient=object:WebViewClient(){ override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {val uri=request.url;return uri.scheme!="https" || uri.host!="cinvo.zevo.biz.id" || uri.path!="/donasi"} }
                val token=account.sessionToken?.takeIf{it.matches(Regex("[A-Za-z0-9_-]{43}"))}
                val cookie=if(token==null) "cinvo_donation_session=; Path=/api/donasi; Max-Age=0; Secure; HttpOnly; SameSite=Strict" else "cinvo_donation_session=$token; Path=/api/donasi; Max-Age=1800; Secure; HttpOnly; SameSite=Strict"
                val view=this;view.tag="cinvo-donation-active"
                CookieManager.getInstance().setCookie("https://cinvo.zevo.biz.id/api/donasi",cookie) {ok ->
                    view.post {
                        if(view.tag!="cinvo-donation-active")return@post
                        if(ok) {CookieManager.getInstance().flush();view.loadUrl("https://cinvo.zevo.biz.id/donasi?embedded=1&lang=${if(language==AppLanguage.ID) "id" else "en"}")}
                        else view.loadDataWithBaseURL(null,"<html><body>"+tr(language,"Donasi belum dapat dibuka. Silakan coba lagi.","Could not open donations. Please try again.")+"</body></html>","text/html","UTF-8",null)
                    }
                }
            }},onRelease={it.tag=null;it.removeJavascriptInterface("CinvoDownload");it.destroy()})
        }
    }
}

private object PosterLookup {
    val gate=Semaphore(3)
    val cached=java.util.concurrent.ConcurrentHashMap<String,String>()
}
@Composable private fun rememberPosterUrl(title:SourceTitle):String? {
    var url by remember(title.key,title.coverUrl) { mutableStateOf(title.coverUrl ?: PosterLookup.cached[title.key]) }
    LaunchedEffect(title.key,title.coverUrl) {
        if(url==null && title.provider=="flickreels") {
            val parsed=Uri.parse(title.sourceUrl)
            if(parsed.scheme=="https" && parsed.host=="www.flickreels.net") {
                PosterLookup.gate.withPermit {
                    val cached=PosterLookup.cached[title.key]
                    val json=if(cached==null) readApi("flickreels","poster",parsed.path.orEmpty()) else null
                    val candidate=cached ?: json?.takeIf { it.optString("originalId")==title.sourceId }?.optString("coverUrl")
                    val image=Uri.parse(candidate.orEmpty())
                    if(image.scheme=="https" && image.host=="zshipubcf.farsunpteltd.com") { PosterLookup.cached[title.key]=candidate!!;url=candidate }
                }
            }
        }
    }
    return url
}

@Composable private fun CinemaHome(
    language:AppLanguage,
    signedIn:Boolean,
    onLanguage:(AppLanguage)->Unit,
    onOpen:(SourceTitle)->Unit,
    onLibrary:()->Unit,
    onProfile:()->Unit,
    onBrowse:(String)->Unit,
    shortLoading:Boolean,
    onShort:(SourceTitle)->Unit
) {
    val sources=remember(signedIn) { platforms.sortedBy {if(!signedIn && it.id=="moboreels")0 else 1} }
    val accessibleSources=remember(signedIn) {sources.filter { it.ready && !cinvoProviderLocked(it.id,signedIn) }}
    val catalogs=remember(language) { mutableStateMapOf<String,CatalogState>() }
    val trends=remember(language) { mutableStateMapOf<String,CatalogState>() }
    val context=LocalContext.current
    var weekly by remember { mutableStateOf<List<GlobalTrend>?>(null) }
    var weeklyError by remember { mutableStateOf(false) }
    var weeklyRetry by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {context.getSharedPreferences("cinvo_weekly_trending",0).edit().clear().apply()}
    LaunchedEffect(weeklyRetry) { weeklyError=false;weekly=GlobalTrending.load();weeklyError=weekly==null }
    LaunchedEffect(language,signedIn) {
        catalogs.clear();trends.clear()
        accessibleSources.forEach { catalogs[it.id]=CatalogState.Loading;trends[it.id]=CatalogState.Loading }
        supervisorScope { accessibleSources.forEach { source ->
            launch { catalogs[source.id]=loadProviderCatalog(source.id,language,allowDeviceFallback=false) }
            if(source.id in listOf("netshort","flickreels","moboreels","sereal")) launch { trends[source.id]=loadProviderCatalog(source.id,language,providerTrending=true) }
            if(source.id=="wetv") launch { trends[source.id]=loadProviderCatalog("wetv",language,"all","all",0) }
        } }
    }
    val knownTitles=accessibleSources.flatMap { source -> (catalogs[source.id] as? CatalogState.Ready)?.titles.orEmpty()+(trends[source.id] as? CatalogState.Ready)?.titles.orEmpty() } + remember(context,signedIn) {LocalLibrary(context).read("history").filter { !cinvoProviderLocked(it.provider,signedIn) }.map { SourceTitle(it.provider,it.id,it.title,it.sourceUrl,null,it.coverUrl) }}
    val knownById=knownTitles.associateBy { it.key }
    val featured= accessibleSources.flatMap { (catalogs[it.id] as? CatalogState.Ready)?.titles.orEmpty().take(20) }.filter { it.coverUrl!=null }.distinctBy { it.key }
    var currentKey by remember(language) { mutableStateOf<String?>(null) }
    LaunchedEffect(featured.map { it.key }) {
        if(featured.isNotEmpty() && featured.none { it.key==currentKey }) currentKey=featured.first().key
        while(featured.size>1) { delay(3000); val choices=featured.filter { it.key!=currentKey };if(choices.isNotEmpty())currentKey=choices.random().key }
    }
    val hero=featured.firstOrNull { it.key==currentKey } ?: featured.firstOrNull()
    val firstAvailable=hero ?: accessibleSources.firstNotNullOfOrNull { (catalogs[it.id] as? CatalogState.Ready)?.titles?.firstOrNull() }
    Box(Modifier.fillMaxSize().background(Background)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("cinema-home"),contentPadding=PaddingValues(bottom=100.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)),contentScale=ContentScale.Fit)
                    Spacer(Modifier.width(10.dp));Column { Row { Text("CIN",fontSize=20.sp,fontWeight=FontWeight.Black);Text("VO",fontSize=20.sp,fontWeight=FontWeight.Black,color=Pink) };Text("STORIES BEYOND LIMITS.",fontSize=8.sp,color=Muted,letterSpacing=.5.sp) }
                    Spacer(Modifier.weight(1f));TextButton(onClick={onLanguage(if(language==AppLanguage.ID) AppLanguage.EN else AppLanguage.ID)}) { Text(if(language==AppLanguage.ID) "ID  /  EN" else "EN  /  ID",fontSize=11.sp,color=Cyan,fontWeight=FontWeight.Bold) }
                }
                Box(Modifier.fillMaxWidth().padding(horizontal=14.dp).height(320.dp).clip(RoundedCornerShape(24.dp)).background(Panel).testTag("home-hero")) {
                    Crossfade(targetState=hero,label="hero-transition",animationSpec=tween(550)) { item ->
                        Box(Modifier.fillMaxSize()) {
                            CinvoPosterImage(item?.coverUrl,modifier=Modifier.fillMaxSize())
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x22100D1A),Color(0x66100D1A),Color(0xF5100D1A)))))
                            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xAA100D1A),Color.Transparent))))
                            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp)) {
                                Text(tr(language,"✦ PILIHAN DARI SUMBER","✦ SOURCE PICKS"),fontSize=9.sp,letterSpacing=1.sp,fontWeight=FontWeight.Black,color=Cyan,modifier=Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha=.42f)).padding(horizontal=10.dp,vertical=5.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(item?.title ?: tr(language,"Cerita untukmu","Stories for you"),fontSize=25.sp,lineHeight=29.sp,fontWeight=FontWeight.Black,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.testTag("hero-title"))
                                Spacer(Modifier.height(6.dp));Text(item?.provider?.uppercase() ?: "CINVO · SHORT DRAMA",fontSize=10.sp,color=Color.White.copy(alpha=.8f),fontWeight=FontWeight.Bold,letterSpacing=.6.sp)
                                Spacer(Modifier.height(12.dp));Row(verticalAlignment=Alignment.CenterVertically) {
                                    Button(onClick={item?.let(onOpen)},enabled=item!=null,colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFD63F81)),shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(horizontal=18.dp)) { Text(tr(language,"▶  Lihat episode","▶  View episodes"),fontSize=12.sp,fontWeight=FontWeight.Bold) }
                                    Spacer(Modifier.width(10.dp));Text(tr(language,"Berganti setiap 3 detik","Changes every 3 seconds"),fontSize=9.sp,color=Color.White.copy(alpha=.65f))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp));Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)){Text(tr(language,"JELAJAHI PLATFORM","EXPLORE PLATFORMS"),fontSize=9.sp,color=Pink,fontWeight=FontWeight.Bold,letterSpacing=1.sp);Text(tr(language,"Cerita untuk setiap suasana","Stories for every mood"),fontSize=16.sp,color=Color.White,fontWeight=FontWeight.Bold)}
                }
                Spacer(Modifier.height(10.dp));LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(sources,key={it.id}) { source -> Row(modifier=Modifier.clip(RoundedCornerShape(50)).background(Panel).clickable { onBrowse(source.id) }.padding(horizontal=12.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically) { ProviderLogo(source.id,22.dp);Spacer(Modifier.width(6.dp));Text(source.display+(if(!source.ready) "  ·" else if(cinvoProviderLocked(source.id,signedIn)) "  🔒" else ""),fontSize=11.sp,color=Color.White,fontWeight=FontWeight.Bold) } }
                }
                Spacer(Modifier.height(10.dp))
            }
            item(key="weekly-trending") {
                Row(Modifier.fillMaxWidth().padding(start=20.dp,end=20.dp,top=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(language,"🔥 Trending CINVO · Minggu ini","🔥 CINVO trending · This week"),fontSize=18.sp,fontWeight=FontWeight.Black,color=Color.White)
                        Text(tr(language,"Perkiraan pemutaran bersama · 7 hari UTC","Approximate shared plays · 7 UTC days"),fontSize=10.sp,color=Muted)
                    }
                }
                TextButton(onClick=onProfile,modifier=Modifier.padding(start=12.dp).testTag("trending-sharing")) { Text(tr(language,"Privasi & pengaturan","Privacy & settings"),color=Cyan,fontSize=10.sp) }
                Spacer(Modifier.height(4.dp))
                if(weeklyError) TextButton(onClick={weeklyRetry++},modifier=Modifier.padding(horizontal=12.dp)) {Text(tr(language,"Tren belum tersedia · Coba lagi","Trending unavailable · Retry"),color=Cyan)}
                else if(weekly==null) Text(tr(language,"Memuat tren CINVO…","Loading CINVO trends…"),color=Muted,fontSize=12.sp,modifier=Modifier.padding(horizontal=20.dp,vertical=10.dp))
                else if(weekly!!.none { !cinvoProviderLocked(it.provider,signedIn) }) Text(tr(language,"Belum ada data tontonan bersama minggu ini.","No shared viewing data this week yet."),color=Muted,fontSize=12.sp,modifier=Modifier.padding(horizontal=20.dp,vertical=10.dp))
                else LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.testTag("cinvo-weekly-trending")) {
                    items(weekly!!.filter { !cinvoProviderLocked(it.provider,signedIn) }.take(20).withIndex().toList(),key={it.value.provider+":"+it.value.id}) { (index,ranked) ->
                        val title=knownById[ranked.provider+":"+ranked.id]
                        if(title!=null) RankedPoster(title,index+1,language){onOpen(title)}
                        else RankedUnknownPoster(ranked.provider,index+1,language)
                    }
                }
            }
            items(sources,key={it.id}) { source ->
                val result=catalogs[source.id]
                val trending=(trends[source.id] as? CatalogState.Ready)?.titles.orEmpty()
                val allCatalog=(result as? CatalogState.Ready)?.titles.orEmpty().associateBy { it.key }
                val ranked=trending.map { title -> if(title.coverUrl==null) allCatalog[title.key]?.let { title.copy(coverUrl=it.coverUrl) } ?: title else title }
                Column(Modifier.fillMaxWidth().padding(top=14.dp,bottom=8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(4.dp)).background(Brush.verticalGradient(listOf(Pink,Purple))))
                        Spacer(Modifier.width(10.dp));ProviderLogo(source.id,32.dp);Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)) {Text(source.display,fontSize=19.sp,fontWeight=FontWeight.Black,color=Color.White);Text(tr(language,"KOLEKSI PLATFORM","PLATFORM COLLECTION"),fontSize=9.sp,color=Muted,letterSpacing=.8.sp)}
                        TextButton(onClick={onBrowse(source.id)},contentPadding=PaddingValues(horizontal=8.dp)) {Text(tr(language,"Lihat semua ›","View all ›"),fontSize=11.sp,color=Cyan,fontWeight=FontWeight.Bold)}
                    }
                    if(!source.ready) {
                        Text(tr(language,"Belum tersedia · masih dalam pengembangan","Not available yet · in development"),modifier=Modifier.padding(horizontal=20.dp,vertical=12.dp),color=Muted,fontSize=11.sp)
                    } else if(cinvoProviderLocked(source.id,signedIn)) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF2A2039),Color(0xFF1B1728)))).clickable { onBrowse(source.id) }.testTag("locked-provider-"+source.id).padding(18.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text("🔒",fontSize=22.sp);Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) {Text(tr(language,"Masuk untuk membuka ","Sign in to unlock ")+source.display,color=Color.White,fontWeight=FontWeight.Bold,fontSize=13.sp);Text(tr(language,"Akses lebih banyak cerita dengan akun CINVO","Access more stories with your CINVO account"),color=Muted,fontSize=11.sp)};Text("›",color=Cyan,fontSize=22.sp)
                        }
                    } else {
                    if(ranked.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(tr(language,"🔥 Populer menurut ","🔥 Popular on ")+source.display,modifier=Modifier.padding(horizontal=20.dp),fontSize=12.sp,fontWeight=FontWeight.Bold,color=Color.White)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.fillMaxWidth().testTag("trending-"+source.id)) {
                            items(ranked.take(20).withIndex().toList(),key={it.value.key}) { (index,title) -> RankedPoster(title,index+1,language){onOpen(title)} }
                        }
                    }
                    if((result as? CatalogState.Ready)?.cachedSource==true) Text(tr(language,"Katalog cadangan · akses mengikuti sumber","Fallback catalog · access depends on source"),modifier=Modifier.padding(start=20.dp,top=8.dp),fontSize=10.sp,color=Muted)
                    Spacer(Modifier.height(10.dp))
                    when(result) {
                        is CatalogState.Ready -> {
                            val list=result.titles
                            Text(tr(language,"✦ Pilihan dari sumber","✦ Picks from the source"),modifier=Modifier.padding(horizontal=20.dp),fontSize=11.sp,fontWeight=FontWeight.Bold,color=Color.White.copy(alpha=.85f))
                            Spacer(Modifier.height(8.dp));LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),modifier=Modifier.fillMaxWidth().testTag("shelf-"+source.id+"-1")) {
                                items(list.take(12),key={it.key}) { title -> MiniPoster(title,language,onOpen={onOpen(title)}) }
                            }
                            if(list.size>12) {
                                Spacer(Modifier.height(8.dp));LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),reverseLayout=true,modifier=Modifier.fillMaxWidth().testTag("shelf-"+source.id+"-2")) {
                                    items(list.drop(12).take(12),key={it.key}) { title -> MiniPoster(title,language,onOpen={onOpen(title)}) }
                                }
                            }
                        }
                        CatalogState.Unavailable -> Text(tr(language,"Katalog belum dapat dimuat.","Catalog unavailable."),color=Muted,fontSize=12.sp,modifier=Modifier.padding(horizontal=20.dp,vertical=10.dp))
                        else -> LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){items(3){PosterLoadingCard()}}
                    }
                    }
                }
            }
            item { Text(tr(language,"Ketersediaan episode dan subtitle mengikuti sumber.","Episode and subtitle availability depends on the source."),modifier=Modifier.padding(horizontal=20.dp,vertical=18.dp),color=Muted,fontSize=11.sp) }
        }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp,vertical=10.dp).height(68.dp),shape=RoundedCornerShape(24.dp),color=Color(0xF51B1724),shadowElevation=12.dp) {
            Row(Modifier.fillMaxSize().padding(horizontal=6.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                HomeNavItem(R.drawable.ic_cinvo_home,tr(language,"Beranda","Home"),true) { }
                HomeNavItem(R.drawable.ic_cinvo_search,tr(language,"Jelajah","Explore"),false) { onBrowse(if(signedIn) "netshort" else "moboreels") }
                Column(Modifier.weight(1f).clickable(enabled=firstAvailable!=null&&!shortLoading) { firstAvailable?.let(onShort) }.testTag("nav-short"),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Pink,Purple))),contentAlignment=Alignment.Center) {
                        if(shortLoading) CircularProgressIndicator(Modifier.size(18.dp),color=Color.White,strokeWidth=2.dp)
                        else Image(painterResource(R.drawable.cinvo_brand),contentDescription="Short CINVO",modifier=Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)),contentScale=ContentScale.Fit)
                    };Text("Short",fontSize=9.sp,fontWeight=FontWeight.Bold,color=Color.White)
                }
                HomeNavItem(R.drawable.ic_cinvo_heart,tr(language,"Pustaka","Library"),false) { onLibrary() }
                HomeNavItem(R.drawable.ic_cinvo_person,tr(language,"Profil","Profile"),false) { onProfile() }
            }
        }
    }
}

@Composable private fun NavigationFrame(language:AppLanguage,active:String,shortLoading:Boolean,onHome:()->Unit,onExplore:()->Unit,onShort:()->Unit,onLibrary:()->Unit,onProfile:()->Unit,content:@Composable ()->Unit) {
    Box(Modifier.fillMaxSize().background(Background)) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom=88.dp)) { content() }
        Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp,vertical=10.dp).height(68.dp).testTag("persistent-navigation"),shape=RoundedCornerShape(24.dp),color=Color(0xF51B1724),shadowElevation=12.dp) {
            Row(Modifier.fillMaxSize().padding(horizontal=6.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                HomeNavItem(R.drawable.ic_cinvo_home,tr(language,"Beranda","Home"),active=="home",onHome)
                HomeNavItem(R.drawable.ic_cinvo_search,tr(language,"Jelajah","Explore"),active=="explore",onExplore)
                Column(Modifier.weight(1f).clickable(enabled=!shortLoading,onClick=onShort).testTag("nav-short"),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Pink,Purple))),contentAlignment=Alignment.Center) {
                        if(shortLoading) CircularProgressIndicator(Modifier.size(18.dp),color=Color.White,strokeWidth=2.dp) else Image(painterResource(R.drawable.cinvo_brand),contentDescription="Short CINVO",modifier=Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)),contentScale=ContentScale.Fit)
                    };Text("Short",fontSize=9.sp,fontWeight=FontWeight.Bold,color=Color.White)
                }
                HomeNavItem(R.drawable.ic_cinvo_heart,tr(language,"Pustaka","Library"),active=="library",onLibrary)
                HomeNavItem(R.drawable.ic_cinvo_person,tr(language,"Profil","Profile"),active=="profile",onProfile)
            }
        }
    }
}

@Composable private fun RowScope.HomeNavItem(icon:Int,label:String,active:Boolean,onClick:()->Unit) {
    Column(Modifier.weight(1f).clickable(onClick=onClick),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Icon(painterResource(icon),contentDescription=null,modifier=Modifier.size(23.dp),tint=if(active) Pink else Muted);Text(label,fontSize=9.sp,maxLines=1,color=if(active) Color.White else Muted,fontWeight=if(active) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable private fun MiniPoster(title:SourceTitle,language:AppLanguage,onOpen:()->Unit) {
    val context=LocalContext.current
    Column(Modifier.width(114.dp).clip(RoundedCornerShape(14.dp)).background(Panel).clickable(onClick=onOpen)) {
        Box(Modifier.fillMaxWidth().height(147.dp)) {
            CinvoPosterImage(rememberPosterUrl(title),modifier=Modifier.fillMaxSize(),onError={ if(title.coverUrl!=null) Diagnostics.send(context,"android_image_failure") })
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xAA0D0B13)))))
            Text(title.provider.uppercase(),modifier=Modifier.align(Alignment.BottomStart).padding(7.dp),color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Black)
        }
        Text(title.title,modifier=Modifier.padding(horizontal=8.dp,vertical=7.dp),fontSize=10.sp,lineHeight=13.sp,fontWeight=FontWeight.SemiBold,maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis,color=Color.White)
    }
}

@Composable private fun RankedPoster(title:SourceTitle,rank:Int,language:AppLanguage,onOpen:()->Unit) {
    Box(Modifier.width(142.dp).testTag("ranking-$rank")) {
        Box(Modifier.align(Alignment.CenterEnd)) { MiniPoster(title,language,onOpen) }
        RankOutline(rank,Modifier.align(Alignment.BottomStart))
    }
}

@Composable private fun RankOutline(rank:Int,modifier:Modifier=Modifier) {
    Canvas(modifier.width(78.dp).height(142.dp)) {
            val text=rank.toString()
            val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                typeface=android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD)
                textSize=if(rank<10) 104.sp.toPx() else 79.sp.toPx()
                strokeJoin=android.graphics.Paint.Join.ROUND
                strokeWidth=2.5.dp.toPx()
            }
            val baseline=size.height-9.dp.toPx()
            paint.style=android.graphics.Paint.Style.STROKE
            paint.color=android.graphics.Color.WHITE
            drawContext.canvas.nativeCanvas.drawText(text,3.dp.toPx(),baseline,paint)
            paint.style=android.graphics.Paint.Style.FILL
            paint.color=android.graphics.Color.rgb(20,17,27)
            drawContext.canvas.nativeCanvas.drawText(text,3.dp.toPx(),baseline,paint)
        }
}

@Composable private fun RankedUnknownPoster(provider:String,rank:Int,language:AppLanguage) {
    Box(Modifier.width(142.dp).height(190.dp).testTag("ranking-$rank")) {
        Column(Modifier.align(Alignment.CenterEnd).width(114.dp).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(Panel).padding(10.dp),verticalArrangement=Arrangement.Bottom) {
            Text(provider.uppercase(),color=Cyan,fontSize=10.sp,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(tr(language,"Judul belum tersedia di katalog ini","Title not available in this catalog"),color=Color.White,fontSize=11.sp,lineHeight=14.sp)
        }
        RankOutline(rank,Modifier.align(Alignment.BottomStart))
    }
}

@Composable private fun SourceCard(title:SourceTitle,language:AppLanguage,onOpen:()->Unit) {
    val context=LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).clickable(onClick=onOpen)) {
        Box(Modifier.fillMaxWidth().height(210.dp).background(Brush.linearGradient(listOf(Color(0xFF322352),Color(0xFF692E5D))))) {
            CinvoPosterImage(rememberPosterUrl(title),modifier=Modifier.fillMaxSize(),onError={ if(title.coverUrl!=null) Diagnostics.send(context,"android_image_failure") })
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xB80D0B13)))))
            Text((platforms.firstOrNull { it.id==title.provider }?.display ?: title.provider).uppercase()+if(title.provider=="wetv") (title.category?.let { " · "+it.uppercase() } ?: "") else " · SHORT DRAMA",modifier=Modifier.align(Alignment.BottomStart).padding(10.dp),fontSize=8.sp,color=Color.White,letterSpacing=.4.sp,fontWeight=FontWeight.Bold)
        }
        Column(Modifier.padding(11.dp)) { Text(title.title,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Bold,maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis);Spacer(Modifier.height(6.dp));Text(tr(language,"Lihat episode  →","View episodes  →"),fontSize=10.sp,color=Muted) }
    }
}

@Composable private fun LibraryScreen(language:AppLanguage,initialTab:String="saved",onBack:()->Unit,onOpen:(SourceTitle)->Unit) {
    val context=LocalContext.current
    val store=remember(context) { LocalLibrary(context) }
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var revision by remember { mutableIntStateOf(0) }
    val entries=remember(tab,revision) { store.read(tab) }
    Surface(Modifier.fillMaxSize(),color=Background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal=18.dp).testTag("local-library")) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                TextButton(onClick=onBack) { Text(tr(language,"‹ Kembali","‹ Back"),color=Color.White) }
                Spacer(Modifier.weight(1f));Text("CINVO Beta  v${BuildConfig.VERSION_NAME}",color=Pink,fontWeight=FontWeight.Black)
            }
            Text(tr(language,"Pustaka","Library"),fontSize=26.sp,fontWeight=FontWeight.Black)
            Text(tr(language,"Disimpan hanya di perangkat ini","Stored only on this device"),fontSize=12.sp,color=Muted)
            Spacer(Modifier.height(14.dp))
            Row { TextButton(onClick={tab="saved"}) { Text(tr(language,"Tersimpan","Saved")+(if(tab=="saved") " ✓" else "")) };TextButton(onClick={tab="history"}) { Text(tr(language,"Riwayat tonton","Watch history")+(if(tab=="history") " ✓" else "")) } }
            if(entries.isEmpty()) Text(if(tab=="saved") tr(language,"Belum ada judul tersimpan.","No saved titles yet.") else tr(language,"Belum ada riwayat tonton.","No watch history yet."),color=Muted,modifier=Modifier.padding(vertical=24.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(entries,key={it.provider+":"+it.id}) { entry ->
                    Row(Modifier.fillMaxWidth().padding(vertical=5.dp).clip(RoundedCornerShape(14.dp)).background(Panel).clickable { onOpen(SourceTitle(entry.provider,entry.id,entry.title,entry.sourceUrl,null,entry.coverUrl)) }.padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                        AsyncImage(model=entry.coverUrl,contentDescription=null,contentScale=ContentScale.Crop,placeholder=painterResource(R.drawable.cinvo_poster_fallback),error=painterResource(R.drawable.cinvo_poster_fallback),fallback=painterResource(R.drawable.cinvo_poster_fallback),modifier=Modifier.size(width=52.dp,height=72.dp).clip(RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)) { Text(entry.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold);Text(entry.provider.uppercase()+(if(entry.episode>0) " · Episode ${entry.episode}" else ""),color=Muted,fontSize=11.sp) }
                        TextButton(onClick={store.remove(tab,entry.provider,entry.id);revision++}) { Text(tr(language,"Hapus","Remove"),fontSize=11.sp,color=Muted) }
                    }
                }
            }
        }
    }
}

@Composable private fun SeriesScreen(title: SourceTitle, language: AppLanguage, selectedRange:Int, onRangeChange:(Int)->Unit, onBack: () -> Unit, onDiscussion:()->Unit, onOfficial: (SourceTitle, String) -> Unit, onPlay: (SeriesDetail, Int) -> Unit) {
    val context=LocalContext.current
    val library=remember(context) { LocalLibrary(context) }
    val history=remember(context) { EpisodeHistory(context) }
    val started=remember(title.key) { history.started(title.provider,title.sourceId) }
    val lastEpisode=remember(title.key) { history.last(title.provider,title.sourceId) }
    var saved by remember(title.key) { mutableStateOf(library.read("saved").any { it.provider==title.provider && it.id==title.sourceId }) }
    var state by remember(title.key) { mutableStateOf<DetailState>(DetailState.Loading) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(title.key, retry, language) { state = DetailState.Loading; state = loadDetail(title, language == AppLanguage.ID) }
    LaunchedEffect(state,selectedRange) {
        val count=(state as? DetailState.Ready)?.value?.episodes?.size ?: 0
        if(count>0 && selectedRange>(count-1)/50) onRangeChange((count-1)/50)
    }
    Surface(Modifier.fillMaxSize(), color=Background) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("series-episode-list"), contentPadding=PaddingValues(bottom=32.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp, vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=onBack) { Text(tr(language,"‹  Kembali","‹  Back"),color=Color.White) }
                    Spacer(Modifier.weight(1f)); ProviderLogo(title.provider,25.dp);Spacer(Modifier.width(7.dp));Text(title.provider.uppercase(),color=Cyan,fontSize=11.sp,fontWeight=FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp, vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.width(115.dp).height(170.dp).clip(RoundedCornerShape(18.dp)).background(Panel)) {
                        CinvoPosterImage(rememberPosterUrl(title),modifier=Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if(title.provider=="wetv") "CINVO  ·  WETV" else "CINVO  ·  SHORT DRAMA",color=Pink,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=.8.sp)
                        Spacer(Modifier.height(10.dp)); Text((state as? DetailState.Ready)?.value?.title ?: title.title,fontSize=22.sp,lineHeight=27.sp,fontWeight=FontWeight.Black)
                        Spacer(Modifier.height(12.dp)); Text(if ((state as? DetailState.Ready)?.value?.localized == true) tr(language,"Versi Indonesia dari "+(platforms.firstOrNull { it.id==title.provider }?.display ?: title.provider),"Indonesian version from "+(platforms.firstOrNull { it.id==title.provider }?.display ?: title.provider)) else tr(language,"Episode dan akses mengikuti sumber.","Episodes and access follow the source."),fontSize=12.sp,lineHeight=17.sp,color=Muted)
                    }
                }
                TextButton(onClick={ if(saved) library.remove("saved",title.provider,title.sourceId) else library.add("saved",LibraryEntry(title.provider,title.sourceId,title.title,title.sourceUrl,title.coverUrl));saved=!saved },modifier=Modifier.padding(horizontal=16.dp).testTag("save-title")) { Text(if(saved) tr(language,"♥ Tersimpan di perangkat","♥ Saved on device") else tr(language,"♡ Simpan ke Pustaka","♡ Save to Library"),color=Cyan) }
                if(DISCUSSION_UI_ENABLED) TextButton(onClick=onDiscussion,modifier=Modifier.padding(horizontal=16.dp).testTag("series-discussion")) { Text(tr(language,"💬 Diskusi drama","💬 Story discussion"),color=Cyan) }
                if (title.provider in listOf("shortmax", "reelshort")) TextButton(onClick={onOfficial(title, if(title.provider=="shortmax") officialEpisodeUrl(title.provider,title.sourceUrl,title.sourceId,"1",1) ?: title.sourceUrl else title.sourceUrl)}, modifier=Modifier.padding(horizontal=16.dp).testTag("official-player")) {
                    Text(tr(language,"Buka pemutar resmi", "Open official player"),color=Cyan)
                }
                val synopsis=(state as? DetailState.Ready)?.value?.synopsis.orEmpty()
                if(synopsis.isNotBlank()) Text(synopsis,modifier=Modifier.padding(horizontal=20.dp,vertical=10.dp),color=Muted,fontSize=13.sp,lineHeight=20.sp,maxLines=5,overflow=TextOverflow.Ellipsis)
                HorizontalDivider(Modifier.padding(horizontal=20.dp,vertical=16.dp),color=Color.White.copy(alpha=.08f))
                Text(tr(language,"Daftar episode","Episodes"),modifier=Modifier.padding(horizontal=20.dp),fontSize=20.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                val loaded=(state as? DetailState.Ready)?.value
                if(loaded!=null) {
                    if(!loaded.episodesComplete) Text(tr(language,"Daftar episode belum lengkap dari sumber. Coba muat ulang.","The source episode list is incomplete. Try reloading."),modifier=Modifier.padding(horizontal=20.dp),color=Pink,fontSize=11.sp)
                    if(!loaded.episodesComplete) TextButton(onClick={retry++},modifier=Modifier.padding(horizontal=16.dp)) {Text(tr(language,"Muat ulang episode","Reload episodes"),color=Cyan)}
                    Text(tr(language,"Riwayat tersimpan di perangkat · ","History stored on this device · ")+started.size+tr(language," episode pernah diputar"," episodes played"),modifier=Modifier.padding(horizontal=20.dp),color=Muted,fontSize=11.sp)
                    val lastIndex=loaded.episodes.indexOfFirst { it.id==lastEpisode }
                    if(lastIndex>=0) TextButton(onClick={val episode=loaded.episodes[lastIndex];val officialUrl=officialEpisodeUrl(title.provider,title.sourceUrl,title.sourceId,episode.id,episode.number);if(useOfficialEpisode(title.provider,episode.locked,officialUrl))onOfficial(title,officialUrl!!) else onPlay(loaded,lastIndex)},modifier=Modifier.padding(horizontal=16.dp).testTag("episode-continue")) { Text(tr(language,"Putar lagi episode terakhir: ","Replay last episode: ")+loaded.episodes[lastIndex].number,color=Cyan) }
                    if(loaded.episodes.size>50) {
                        LazyRow(contentPadding=PaddingValues(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.fillMaxWidth().testTag("episode-ranges")) {
                            items((0 until (loaded.episodes.size+49)/50).toList()) { range ->
                                val first=loaded.episodes[range*50].number
                                val last=loaded.episodes[minOf(range*50+49,loaded.episodes.lastIndex)].number
                                FilterChip(selected=selectedRange==range,onClick={onRangeChange(range)},label={Text("$first–$last")},modifier=Modifier.testTag("episode-range-$range"))
                            }
                        }
                    }
                }
            }
            when(val detail=state) {
                DetailState.Loading -> item { EpisodeLoadingRows() }
                DetailState.Unavailable -> item { Column(Modifier.padding(20.dp)) { Text(tr(language,"Daftar episode belum dapat dimuat.","Episodes could not be loaded."),color=Muted);TextButton(onClick={retry++}){Text(tr(language,"Coba lagi","Try again"))} } }
                is DetailState.Ready -> items(detail.value.episodes.drop(selectedRange*50).take(50), key={it.id+":"+it.number}) { episode ->
                    val canPlay = episode.locked == false || title.provider == "wetv"
                    val status = when { title.provider=="wetv" && episode.access=="vip" -> tr(language,"VIP · akses mengikuti akun WeTV","VIP · access depends on WeTV account"); title.provider=="wetv" && episode.access=="rent" -> tr(language,"Sewa · akses mengikuti WeTV","Rent · access depends on WeTV"); title.provider=="wetv" && episode.access=="free" -> tr(language,"Gratis menurut WeTV","Free according to WeTV"); episode.locked == true -> tr(language,"Terkunci oleh sumber","Locked by source"); title.provider == "wetv" -> tr(language,"Status akses belum diketahui","Access status unknown"); episode.locked == null && title.provider=="reelshort" -> tr(language,"Buka resmi · akses mengikuti sumber","Open official · access depends on source"); episode.locked == null -> tr(language,"Status akses belum diketahui","Access status unknown"); canPlay && title.provider == "netshort" -> tr(language,"Putar episode","Play episode"); canPlay -> tr(language,"Coba putar episode","Try playing episode"); else -> tr(language,"Video belum tersedia","Video not available yet") }
                    val officialUrl = remember(title.key, episode.id, episode.number) { officialEpisodeUrl(title.provider, title.sourceUrl, title.sourceId, episode.id, episode.number) }
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=4.dp).clip(RoundedCornerShape(14.dp)).background(Panel).clickable { if(useOfficialEpisode(title.provider,episode.locked,officialUrl)) onOfficial(title,officialUrl!!) else onPlay(detail.value, detail.value.episodes.indexOf(episode)) }.testTag("episode-row-${episode.number}").padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Purple.copy(alpha=.18f)),contentAlignment=Alignment.Center) { Text(episode.number.toString(),color=Color.White,fontWeight=FontWeight.Bold) }
                        Spacer(Modifier.width(14.dp));Column(Modifier.weight(1f)) { Text("Episode ${episode.number}",fontWeight=FontWeight.Bold,fontSize=14.sp);Spacer(Modifier.height(3.dp));Text(status,color=if(canPlay) Cyan else Muted,fontSize=11.sp);Text(if(episode.id in started) tr(language,"Pernah diputar","Played") else tr(language,"Belum tercatat","Not yet recorded"),color=if(episode.id in started) Cyan else Muted,fontSize=10.sp) }
                        if (officialUrl != null) TextButton(onClick={onOfficial(title,officialUrl)},contentPadding=PaddingValues(horizontal=6.dp),modifier=Modifier.testTag("official-episode-${episode.number}")) { Text(tr(language,"Resmi","Official"),fontSize=10.sp,color=Cyan) }
                        Text(if(episode.locked==true) "🔒" else if(canPlay) "▶" else "—",color=if(canPlay) Cyan else Muted)
                    }
                }
            }
        }
    }
}

@Composable private fun OfficialPreparationWatcher(view: WebView?, preparing: Boolean, attempt: Int, onReady: () -> Unit, onSlow: () -> Unit) {
    val readyCallback by rememberUpdatedState(onReady)
    val slowCallback by rememberUpdatedState(onSlow)
    DisposableEffect(view,preparing,attempt) {
        val handler=Handler(Looper.getMainLooper())
        var active=true
        val started=android.os.SystemClock.elapsedRealtime()
        val poll=object:Runnable {
            override fun run() {
                val target=view ?: return
                if(!active || !preparing) return
                target.evaluateJavascript(OfficialPlayerLayout.readinessScript) { result -> if(active && result=="true") readyCallback() }
                if(android.os.SystemClock.elapsedRealtime()-started>=30000) slowCallback()
                handler.postDelayed(this,1000)
            }
        }
        if(view!=null && preparing) handler.post(poll)
        onDispose { active=false;handler.removeCallbacks(poll) }
    }
}

@Composable private fun WeTVQualityWatcher(view: WebView?, onResult: (String) -> Unit) {
    val callback by rememberUpdatedState(onResult)
    DisposableEffect(view) {
        val handler=Handler(Looper.getMainLooper())
        var active=true
        val poll=object:Runnable {
            override fun run() {
                val target=view ?: return
                if(!active) return
                target.evaluateJavascript("window.__cinvoWeTVQualityStorageError ? 'storage' : window.__cinvoWeTVQualityBlocked ? 'blocked' : 'ok'") { result ->
                    val status=result?.removeSurrounding("\"")
                    if(active && status in setOf("storage","blocked","ok")) callback(status!!)
                }
                handler.postDelayed(this,1000)
            }
        }
        if(view!=null) handler.post(poll)
        onDispose { active=false;handler.removeCallbacks(poll) }
    }
}

@Composable private fun PlayerPreparationScreen(provider: String, language: AppLanguage, slow: Boolean = false, failed: Boolean = false, onRetry: (() -> Unit)? = null, onPage: (() -> Unit)? = null, onBack: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().background(Background).clickable { }.testTag("player-preparing"),contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(horizontal=32.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(94.dp),contentScale=ContentScale.Fit)
            Spacer(Modifier.height(18.dp))
            Text("CINVO",color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Black,letterSpacing=3.sp)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment=Alignment.CenterVertically) { ProviderLogo(provider,24.dp);Spacer(Modifier.width(8.dp));Text(provider.uppercase(),color=Cyan,fontWeight=FontWeight.Bold,fontSize=12.sp) }
            Spacer(Modifier.height(20.dp))
            Text(if(failed) tr(language,"Video belum dapat disiapkan","Video could not be prepared") else if(slow) tr(language,"Video masih disiapkan","Still preparing the video") else tr(language,"Menyiapkan pemutaran layar penuh…","Preparing fullscreen playback…"),color=Color.White,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(9.dp))
            Text(if(slow || failed) tr(language,"Sumber mungkin memerlukan tindakan atau masuk akun.","The source may require an action or sign-in.") else tr(language,"Mohon tunggu sebentar","Please wait a moment"),color=Muted,fontSize=12.sp)
            Spacer(Modifier.height(24.dp))
            PosterShimmer(Modifier.fillMaxWidth(.8f).height(8.dp).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.height(8.dp));PosterShimmer(Modifier.fillMaxWidth(.55f).height(8.dp).clip(RoundedCornerShape(8.dp)))
            if((slow || failed) && onRetry!=null) TextButton(onClick=onRetry) { Text(tr(language,"Coba lagi","Try again"),color=Cyan) }
            if(onPage!=null) TextButton(onClick=onPage) { Text(tr(language,"Buka halaman / akun","Open page / account"),color=Muted,fontSize=12.sp) }
            if(onBack!=null) TextButton(onClick=onBack) { Text(tr(language,"Kembali","Back"),color=Muted,fontSize=12.sp) }
        }
    }
}

@Composable private fun ArchivedOfficialPlayer(provider: String, url: String, language: AppLanguage, onPlaybackReady:()->Unit, onBack: () -> Unit) {
    val safeUrl = remember(provider, url) {
        val uri = Uri.parse(url)
        val expectedHost = when (provider) { "shortmax" -> "www.shorttv.live"; "reelshort" -> "www.reelshort.com"; else -> "" }
        url.takeIf { expectedHost.isNotEmpty() && uri.scheme == "https" && uri.host == expectedHost && uri.userInfo == null && uri.port == -1 }
    }
    val activity = LocalContext.current as? ComponentActivity
    var currentOfficialView by remember(provider,url) { mutableStateOf<WebView?>(null) }
    var officialState by remember(provider,url) { mutableStateOf<WeTVPlaybackState?>(null) }
    val officialMonitor=remember(provider,url) { WeTVMonitor { officialState=it } }
    DisposableEffect(officialMonitor) { onDispose { officialMonitor.stop() } }
    var focusOfficial by remember(provider,url) { mutableStateOf(true) }
    var reelAccountMode by remember(provider,url) { mutableStateOf(false) }
    var reelReturnUrl by remember(provider,url) { mutableStateOf(safeUrl) }
    var preparing by remember(provider,url) { mutableStateOf(true) }
    var slow by remember(provider,url) { mutableStateOf(false) }
    var pageFailure by remember(provider,url) { mutableStateOf(false) }
    var attempt by remember(provider,url) { mutableIntStateOf(0) }
    val episodeNavigation=remember(provider,url) { OfficialEpisodeNavigation(provider,url) }
    val episodeChanged: (WebView,String) -> Unit = { view, page ->
        if(episodeNavigation.movedToEpisode(page)) {
            if(!preparing) view.evaluateJavascript(OfficialPlayerLayout.beginEpisodeScript,null)
            focusOfficial=true;preparing=true;slow=false;pageFailure=false;attempt++
            view.evaluateJavascript("window.__cinvoSetFocus?.(true)",null)
        }
    }
    OfficialPreparationWatcher(currentOfficialView,preparing,attempt,onReady={preparing=false;onPlaybackReady()},onSlow={slow=true})
    DisposableEffect(activity) {
        val controller=activity?.window?.let { WindowCompat.getInsetsController(it,it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val returnFromReelAccount: () -> Unit = {
        reelAccountMode=false;focusOfficial=true;preparing=true;slow=false;pageFailure=false;attempt++
        currentOfficialView?.loadUrl(reelReturnUrl ?: safeUrl.orEmpty())
    }
    BackHandler { if(provider=="reelshort" && reelAccountMode) returnFromReelAccount() else onBack() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (safeUrl == null) Text(tr(language,"Halaman resmi tidak tersedia.","Official page unavailable."),color=Muted,modifier=Modifier.align(Alignment.Center))
        else AndroidView(modifier=Modifier.fillMaxSize(), factory={ context ->
            WebView(context).apply {
                settings.javaScriptEnabled=true
                settings.domStorageEnabled=true
                settings.mediaPlaybackRequiresUserGesture=false
                settings.allowFileAccess=false
                settings.allowContentAccess=false
                settings.mixedContentMode=android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                webChromeClient=android.webkit.WebChromeClient()
                webViewClient=object:WebViewClient() {
                    override fun onPageStarted(view: WebView, pageUrl: String, favicon: android.graphics.Bitmap?) {
                        super.onPageStarted(view,pageUrl,favicon)
                        if(provider=="reelshort" && !reelAccountMode) {
                            val current=Uri.parse(pageUrl)
                            val path=current.path.orEmpty()
                            if(current.scheme=="https" && current.host=="www.reelshort.com" && current.userInfo==null && current.port == -1 && Regex("^/(?:id/)?(?:movie|episodes)/[^/]+/?$").matches(path)) {
                                reelReturnUrl=current.buildUpon().clearQuery().fragment(null).build().toString()
                            }
                        }
                        episodeChanged(view,pageUrl)
                        if(focusOfficial) { preparing=true;slow=false;pageFailure=false;attempt++ }
                    }
                    override fun doUpdateVisitedHistory(view: WebView, pageUrl: String, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view,pageUrl,isReload)
                        episodeChanged(view,pageUrl)
                    }
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                        super.onReceivedError(view,request,error)
                        if(request.isForMainFrame) pageFailure=true
                    }
                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                        super.onReceivedHttpError(view,request,response)
                        if(request.isForMainFrame && response.statusCode>=400) pageFailure=true
                    }
                    override fun onPageFinished(view: WebView, pageUrl: String) {
                        super.onPageFinished(view, pageUrl)
                        val page = Uri.parse(pageUrl)
                        if (page.scheme=="https" && page.host==Uri.parse(safeUrl).host) { OfficialPlayerLayout.script(provider)?.let { view.evaluateJavascript(it,null) };if(!focusOfficial)view.evaluateJavascript("window.__cinvoSetFocus?.(false)",null) }
                        if (provider == "shortmax" && page.host == "www.shorttv.live" && page.path.orEmpty().contains("/episode/")) {
                            view.evaluateJavascript("""
                                (() => {
                                  let style = document.getElementById('cinvo-shortmax-player-size');
                                  if (!style) {
                                    style = document.createElement('style');
                                    style.id = 'cinvo-shortmax-player-size';
                                    (document.head || document.documentElement).appendChild(style);
                                  }
                                  style.textContent = '.player-video-container,#player-video{height:75vh!important;min-height:240px!important;max-height:none!important}#player-core{width:100%!important;height:100%!important}';
                                })();
                            """.trimIndent(), null)
                        }
                        if (provider == "reelshort" && page.host == "www.reelshort.com") {
                            view.evaluateJavascript("""
                                (() => {
                                  let style = document.getElementById('cinvo-reelshort-player-size');
                                  if (!style) {
                                    style = document.createElement('style');
                                    style.id = 'cinvo-reelshort-player-size';
                                    (document.head || document.documentElement).appendChild(style);
                                  }
                                  style.textContent = 'div:has(>[class*="VideoPlayer_videoPlayer"]){height:75vh!important;min-height:240px!important;max-height:none!important}[class*="VideoPlayer_videoPlayer"],[class*="VideoPlayer_videoPlayer"] .xgplayer{height:100%!important;min-height:240px!important;max-height:none!important}';
                                })();
                            """.trimIndent(), null)
                        }
                    }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val destination=request.url
                        val blocked=destination.scheme!="https" || destination.host!=Uri.parse(safeUrl).host || destination.userInfo!=null || destination.port != -1
                        if(blocked && provider=="reelshort" && reelAccountMode) activity?.let {
                            Toast.makeText(it,tr(language,"Metode login ini belum didukung di CINVO.","This sign-in method is not supported in CINVO yet."),Toast.LENGTH_LONG).show()
                        }
                        return blocked
                    }
                }
                currentOfficialView=this
                officialMonitor.start(this)
                loadUrl(safeUrl)
            }
        }, onRelease={ view -> officialMonitor.stop();if(currentOfficialView===view)currentOfficialView=null;view.stopLoading();view.loadUrl("about:blank");view.clearHistory();view.removeAllViews();view.destroy() })
        if(focusOfficial && (officialState?.width ?: 0)>0 && (officialState?.height ?: 0)>0 && (officialState?.error ?: 0)==0) OfficialPlayerBrand(language,officialState!!.width.toFloat()/officialState!!.height)
        TextButton(onClick={if(provider=="reelshort" && reelAccountMode) returnFromReelAccount() else onBack()},modifier=Modifier.align(Alignment.TopStart).statusBarsPadding(),colors=ButtonDefaults.textButtonColors(contentColor=Color.White)) { Text("‹") }
        if(provider=="reelshort" && safeUrl!=null) TextButton(onClick={
            if(reelAccountMode) returnFromReelAccount() else {
                reelAccountMode=true;focusOfficial=false;preparing=false;slow=false;pageFailure=false
                currentOfficialView?.let { view ->
                    val current=Uri.parse(view.url.orEmpty())
                    val path=current.path.orEmpty()
                    if(current.scheme=="https" && current.host=="www.reelshort.com" && current.userInfo==null && current.port == -1 && Regex("^/(?:id/)?(?:movie|episodes)/[^/]+/?$").matches(path)) {
                        reelReturnUrl=current.buildUpon().clearQuery().fragment(null).build().toString()
                    }
                    view.evaluateJavascript("window.__cinvoSetFocus?.(false);document.querySelector('video')?.pause()",null)
                    view.loadUrl("https://www.reelshort.com/id/login?position=3&returnPath=%2Fdashboard")
                }
            }
        },modifier=Modifier.align(Alignment.TopEnd).statusBarsPadding().background(Color.Black.copy(alpha=.65f),RoundedCornerShape(18.dp)).testTag("reelshort-account")) { Text(if(reelAccountMode) tr(language,"Kembali ke tayangan","Return to video") else tr(language,"Akun","Account"),color=Color.White,fontSize=11.sp) }
        if(!reelAccountMode) TextButton(onClick={focusOfficial=!focusOfficial;currentOfficialView?.evaluateJavascript("window.__cinvoSetFocus?.("+focusOfficial+")",null);if(focusOfficial){preparing=true;slow=false;attempt++}},modifier=Modifier.align(Alignment.BottomStart).padding(start=8.dp,bottom=8.dp).background(Color.Black.copy(alpha=.55f),RoundedCornerShape(18.dp))) { Text(if(focusOfficial) tr(language,"Halaman / akun","Page / account") else tr(language,"Layar video","Video view"),color=Color.White,fontSize=11.sp) }
        if(safeUrl!=null && preparing) PlayerPreparationScreen(provider,language,slow,pageFailure || (officialState?.error ?: 0)>0,onRetry={slow=false;pageFailure=false;attempt++;currentOfficialView?.reload()},onPage={preparing=false;focusOfficial=false;currentOfficialView?.evaluateJavascript("window.__cinvoSetFocus?.(false)",null)},onBack=onBack)
    }
}

@Composable private fun WeTVSessionPlayer(session: ReelSession, language: AppLanguage, onEpisodeIndex:(Int)->Unit, onBack: () -> Unit) {
    var page by remember(session) { mutableIntStateOf(session.initialPage) }
    val context=LocalContext.current
    val episode=session.detail.episodes.getOrNull(page)
    val target=episode?.officialUrl
    if(target==null) {
        Box(Modifier.fillMaxSize().background(Background),contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Text(tr(language,"Tautan episode resmi belum tersedia.","The official episode link is not available."),color=Color.White)
                TextButton(onClick=onBack) { Text(tr(language,"Kembali","Back"),color=Cyan) }
            }
        }
    } else key(target) {
        WeTVPlayer(target,language,onBack,onPlaybackReady={
            episode?.let {
                EpisodeHistory(context).record(session.detail.source.provider,session.detail.source.sourceId,it.id)
                val entry=LibraryEntry(session.detail.source.provider,session.detail.source.sourceId,session.detail.source.title,session.detail.source.sourceUrl,session.detail.source.coverUrl,it.number)
                LocalLibrary(context).add("history",entry)
                GlobalTrending.record(context,entry.provider,entry.id)
            }
        },onSwipeEpisode={direction -> page=(page+direction).coerceIn(0,session.detail.episodes.lastIndex);onEpisodeIndex(page) },onOfficialEpisode={officialUrl ->
            fun parts(value:String): Pair<String?,String?> {
                val segments=Uri.parse(value).pathSegments
                val index=segments.indexOfFirst { it=="play" || it=="fullplay" }
                return if(index<0) null to null else segments.getOrNull(index+1) to segments.getOrNull(index+2)?.substringBefore('-')
            }
            val (series,identity)=parts(officialUrl)
            val next=session.detail.episodes.indexOfFirst { item -> item.id==identity && parts(item.officialUrl.orEmpty()).first==series }
            if(next>=0) {page=next;onEpisodeIndex(page)}
        })
    }
}

@Composable private fun WeTVPlayer(url: String, language: AppLanguage, onBack: () -> Unit, onPlaybackReady: () -> Unit, onSwipeEpisode: (Int) -> Unit, onOfficialEpisode: (String) -> Unit) {
    val activity = LocalContext.current as? ComponentActivity
    val preferences=remember(activity) { activity?.getSharedPreferences("cinvo_settings",0) }
    var quality by remember { mutableStateOf(WeTVQuality.preference(preferences?.getString("wetv_quality","480").orEmpty())) }
    var qualityMenu by remember { mutableStateOf(false) }
    var loginOpening by remember { mutableStateOf(false) }
    var accountState by remember(url) { mutableStateOf("unknown") }
    val login=remember { UniversalLoginHandler() }
    DisposableEffect(login) { onDispose { login.cancel() } }
    var qualityScript by remember { mutableStateOf<ScriptHandler?>(null) }
    val qualitySupported=remember { runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) }.getOrDefault(false) }
    var qualityAvailable by remember { mutableStateOf(qualitySupported) }
    var qualitySafety by remember(url) { mutableStateOf("ok") }
    val safeUrl = remember(url) { url.takeIf(WeTVEngine::validPage) }
    var playbackState by remember(url) { mutableStateOf<WeTVPlaybackState?>(null) }
    var focusWeTV by remember(url) { mutableStateOf(true) }
    var pageFailure by remember(url) { mutableStateOf(false) }
    var hidePlayerError by remember(url) { mutableStateOf(false) }
    var currentWebView by remember(url) { mutableStateOf<WebView?>(null) }
    var mobileUserAgent by remember(url) { mutableStateOf("") }
    var pendingLogin by remember(url) { mutableStateOf(false) }
    var preparing by remember(url) { mutableStateOf(true) }
    var slow by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    val episodeNavigation=remember(url) { OfficialEpisodeNavigation("wetv",url) }
    val switchMode: (Boolean) -> Unit = { desktop ->
        if(focusWeTV!=desktop) {
            focusWeTV=desktop
            preparing=desktop;slow=false;pageFailure=false;hidePlayerError=false;playbackState=null;attempt++
            currentWebView?.let { view ->
                val agent=if(desktop) WeTVDisplayMode.desktopUserAgent(mobileUserAgent) ?: mobileUserAgent else mobileUserAgent
                view.stopLoading()
                view.settings.userAgentString=agent
                view.settings.useWideViewPort=desktop
                view.settings.loadWithOverviewMode=desktop
                CookieManager.getInstance().flush()
                view.reload()
            }
        }
    }
    val episodeChanged: (WebView,String) -> Unit = { view, page ->
        if(episodeNavigation.movedToEpisode(page)) {
            if(!preparing) view.evaluateJavascript(OfficialPlayerLayout.beginEpisodeScript,null)
            onOfficialEpisode(page)
            if(!focusWeTV) switchMode(true)
            focusWeTV=true;preparing=true;slow=false;pageFailure=false;hidePlayerError=false;attempt++
            view.evaluateJavascript("window.__cinvoSetFocus?.(true)",null)
        }
    }
    LaunchedEffect(currentWebView) {
        val view=currentWebView ?: return@LaunchedEffect
        while (true) {
            login.state(view) { state ->
                if(currentWebView===view) {
                    if(state=="signed_in" && accountState!="signed_in") login.persistCookies()
                    accountState=state
                    if(login.observe("wetv",state)) {
                        login.persistCookies()
                        if(!focusWeTV) switchMode(true)
                        activity?.let { Toast.makeText(it,tr(language,"Login WeTV terdeteksi.","WeTV sign-in detected."),Toast.LENGTH_SHORT).show() }
                    }
                }
            }
            delay(1500)
        }
    }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _,event ->
            if(event==Lifecycle.Event.ON_STOP) login.persistCookies()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    OfficialPreparationWatcher(currentWebView,preparing,attempt,onReady={preparing=false;onPlaybackReady()},onSlow={slow=true})
    WeTVQualityWatcher(currentWebView) { qualitySafety=it }
    LaunchedEffect(qualitySafety) { if(qualitySafety!="ok") activity?.let { Diagnostics.videoFailure(it,"wetv",phase="quality") } }
    val monitor = remember(url) { WeTVMonitor { playbackState=it } }
    LaunchedEffect(playbackState?.error, pageFailure) {
        if ((playbackState?.error ?: 0) > 0 || pageFailure) Diagnostics.videoFailure(activity ?: return@LaunchedEffect, "wetv",phase=if(pageFailure) "web_page" else "player_error")
    }
    DisposableEffect(monitor) { onDispose { monitor.stop() } }
    DisposableEffect(activity) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousBehavior = controller?.systemBarsBehavior
        controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (previousBehavior != null) controller.systemBarsBehavior = previousBehavior
        }
    }
    BackHandler { onBack() }
    val openAccount: () -> Unit = {
        currentWebView?.let { view ->
            login.state(view) { status ->
                if(currentWebView===view) {
                    if(status=="signed_in") activity?.let { Toast.makeText(it,tr(language,"Akun WeTV sudah masuk.","WeTV account is signed in."),Toast.LENGTH_SHORT).show() }
                    // Unknown is not signed out. Open the provider's account control instead of blocking access.
                    else if(login.begin("wetv")) {
                        loginOpening=true
                        if(focusWeTV) { pendingLogin=true;switchMode(false) }
                        else login.open(view) { opened -> loginOpening=false;if(!opened) activity?.let { Diagnostics.videoFailure(it,"wetv",phase="login");Toast.makeText(it,tr(language,"Akun WeTV belum dapat dibuka. Coba lagi.","WeTV account could not be opened. Try again."),Toast.LENGTH_LONG).show() } }
                    }
                }
            }
        }
    }
    if(loginOpening) AlertDialog(onDismissRequest={pendingLogin=false;login.cancel();loginOpening=false},title={Text(tr(language,"Menyiapkan login WeTV","Preparing WeTV sign-in"))},text={Text(tr(language,"Membuka halaman resmi…","Opening the official page…"))},confirmButton={TextButton(onClick={pendingLogin=false;login.cancel();loginOpening=false}){Text(tr(language,"Batal","Cancel"))}})
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (safeUrl == null) {
            Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center) {
                Text(tr(language,"Tautan episode WeTV tidak valid.","The WeTV episode link is invalid."),color=Muted)
            }
        } else if (!qualityAvailable) {
            Column(Modifier.align(Alignment.Center).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(tr(language,"Perbarui Android System WebView agar batas kualitas WeTV dapat diterapkan.","Update Android System WebView to enable the WeTV quality limit."),color=Color.White)
                TextButton(onClick=onBack) { Text(tr(language,"Kembali","Back"),color=Cyan) }
            }
        } else {
            AndroidView(
                modifier=Modifier.fillMaxSize().testTag("wetv-webview"),
                factory={ context ->
                    WebView(context).apply {
                        var downX=0f
                        var downY=0f
                        setOnTouchListener { view, event ->
                            when(event.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN -> { downX=event.x;downY=event.y;false }
                                android.view.MotionEvent.ACTION_UP -> {
                                    val direction=if(focusWeTV && !preparing) weTVEpisodeSwipe(event.x-downX,event.y-downY,downY,view.height.toFloat(),view.resources.displayMetrics.density) else null
                                    if(direction!=null) { onSwipeEpisode(direction);true } else false
                                }
                                else -> false
                            }
                        }
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        mobileUserAgent=settings.userAgentString
                        settings.userAgentString=WeTVDisplayMode.desktopUserAgent(mobileUserAgent) ?: mobileUserAgent
                        settings.useWideViewPort=true
                        settings.loadWithOverviewMode=true
                        qualityScript=runCatching { WebViewCompat.addDocumentStartJavaScript(this,WeTVQuality.documentScript(quality)+";"+WeTVComments.documentScript,setOf("https://wetv.vip")) }.getOrNull()
                        if(qualityScript==null) qualityAvailable=false
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this,true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView, pageUrl: String, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, pageUrl, favicon)
                                accountState="unknown"
                                episodeChanged(view,pageUrl)
                                pageFailure=false
                                hidePlayerError=false
                                playbackState=null
                                if(focusWeTV) { preparing=true;slow=false;attempt++ }
                            }
                            override fun doUpdateVisitedHistory(view: WebView, pageUrl: String, isReload: Boolean) {
                                super.doUpdateVisitedHistory(view,pageUrl,isReload)
                                episodeChanged(view,pageUrl)
                            }
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                                super.onReceivedError(view, request, error)
                                if (request.isForMainFrame) {
                                    pageFailure=true
                                    if(pendingLogin) { pendingLogin=false;loginOpening=false;login.fail() }
                                }
                            }
                            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                super.onReceivedHttpError(view, request, response)
                                if (request.isForMainFrame && response.statusCode >= 500) {
                                    pageFailure=true
                                    if(pendingLogin) { pendingLogin=false;loginOpening=false;login.fail() }
                                }
                            }
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                if (ThirdPartyAdBlocker.shouldBlock(request.url.host)) return ThirdPartyAdBlocker.emptyResponse()
                                return super.shouldInterceptRequest(view, request)
                            }
                            override fun onPageFinished(view: WebView, url: String) {
                                super.onPageFinished(view, url)
                                if(Uri.parse(url).host=="wetv.vip") {
                                    OfficialPlayerLayout.script("wetv")?.let { view.evaluateJavascript(it,null) }
                                    if(!focusWeTV) view.evaluateJavascript("window.__cinvoSetFocus?.(false)",null)
                                    login.persistCookies()
                                    if(!focusWeTV && pendingLogin) {
                                        pendingLogin=false
                                        login.state(view) { status ->
                                            if(currentWebView===view) {
                                                if(status=="signed_in") {
                                                    accountState=status;loginOpening=false;login.cancel()
                                                    if(!focusWeTV) switchMode(true)
                                                    activity?.let { Toast.makeText(it,tr(language,"Akun WeTV sudah masuk.","WeTV account is signed in."),Toast.LENGTH_SHORT).show() }
                                                } else {
                                                    // The official control decides whether to show login or profile.
                                                    // A missing state is never treated as evidence of a successful login.
                                                    login.open(view) { opened -> loginOpening=false;if(!opened) activity?.let { Diagnostics.videoFailure(it,"wetv",phase="login");Toast.makeText(it,tr(language,"Akun WeTV belum dapat dibuka. Coba lagi.","WeTV account could not be opened. Try again."),Toast.LENGTH_LONG).show() } }
                                                }
                                            }
                                        }
                                    }
                                }
                                view.evaluateJavascript("""
                                    (() => {
                                      const styleId = 'cinvo-wetv-clean-style';
                                      const css = 'html,body{background:#000!important;margin:0!important}.sidebar__download,.download__wrapper,.download-tips,.footerForMobile,.wetv-shell-footer--mobile,footer{display:none!important;visibility:hidden!important}.wetv-m-play > a.play-toapp[dt-params*="mod_id=open_app"][href*="af_channel=msite_vip_play_only"]{display:none!important;visibility:hidden!important}';
                                      let style = document.getElementById(styleId);
                                      if (!style) {
                                        style = document.createElement('style');
                                        style.id = styleId;
                                        (document.head || document.documentElement).appendChild(style);
                                      }
                                      style.textContent = css;
                                      const clean = () => {
                                        document.querySelectorAll('.sidebar__download,.download__wrapper,.download-tips,.footerForMobile,.wetv-shell-footer--mobile,footer').forEach(node => {
                                          if (node.closest('#player-wrapper')) return;
                                          node.style.setProperty('display','none','important');
                                        });
                                        document.querySelectorAll('[role=dialog],dialog,[class*=modal],[class*=Modal]').forEach(node => {
                                          const text=(node.innerText||'').toLowerCase().replace(/\s+/g,' ');
                                          if(text.includes('unduh aplikasi secara gratis') && text.includes('streaming') && !node.querySelector('input')) node.style.setProperty('display','none','important');
                                        });
                                      };
                                      clean();
                                      if (!window.__cinvoWeTVCleanObserver) {
                                        window.__cinvoWeTVCleanObserver = new MutationObserver(clean);
                                        window.__cinvoWeTVCleanObserver.observe(document.documentElement,{childList:true,subtree:true});
                                      }
                                    })();
                                """.trimIndent(), null)
                            }
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (!request.isForMainFrame) return false
                                val uri = request.url
                                val blocked=uri.scheme != "https" || uri.host != "wetv.vip" || uri.userInfo != null
                                if(blocked && login.navigationBlocked("wetv")) {
                                    loginOpening=false;pendingLogin=false
                                    activity?.let { Toast.makeText(it,tr(language,"Metode login ini belum didukung di CINVO.","This sign-in method is not supported in CINVO yet."),Toast.LENGTH_LONG).show() }
                                }
                                return blocked
                            }
                        }
                        currentWebView=this
                        monitor.start(this)
                        if(qualityScript!=null) loadUrl(safeUrl)
                    }
                },
                onRelease={ view ->
                    login.persistCookies()
                    login.cancel()
                    monitor.stop()
                    qualityScript?.remove();qualityScript=null
                    if(currentWebView === view) currentWebView=null
                    view.stopLoading()
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    view.removeAllViews()
                    view.destroy()
                }
            )
            val qualityBlocked=qualitySafety!="ok" || ((playbackState?.width ?: 0)>0 && (playbackState?.height ?: 0)>0 && minOf(playbackState!!.width,playbackState!!.height)>720)
            if(focusWeTV && !qualityBlocked && (playbackState?.width ?: 0)>0 && (playbackState?.height ?: 0)>0 && (playbackState?.error ?: 0)==0) OfficialPlayerBrand(language,playbackState!!.width.toFloat()/playbackState!!.height)
            if (!hidePlayerError && (pageFailure || (playbackState?.error ?: 0) > 0)) Column(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha=.88f),RoundedCornerShape(12.dp)).padding(16.dp).testTag("wetv-player-error"),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(tr(language,"Pemutar WeTV belum dapat memuat video.","The WeTV player could not load the video."),color=Color.White)
                Row {
                    TextButton(onClick={pageFailure=false;playbackState=null;currentWebView?.reload()}) { Text(tr(language,"Coba lagi","Try again"),color=Cyan) }
                    TextButton(onClick={hidePlayerError=true}) { Text(tr(language,"Tutup","Close"),color=Muted) }
                }
            }
            TextButton(onClick={switchMode(!focusWeTV)},modifier=Modifier.align(Alignment.BottomStart).padding(start=8.dp,bottom=8.dp).background(Color.Black.copy(alpha=.55f),RoundedCornerShape(18.dp))) { Text(if(focusWeTV) tr(language,"Halaman / akun","Page / account") else tr(language,"Layar video","Video view"),color=Color.White,fontSize=11.sp) }
            TextButton(
                onClick=onBack,
                modifier=Modifier.align(Alignment.TopStart).padding(8.dp),
                colors=ButtonDefaults.textButtonColors(contentColor=Color.White)
            ) { Text("‹") }
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp),verticalAlignment=Alignment.Top) {
                TextButton(onClick=openAccount,modifier=Modifier.background(Color.Black.copy(alpha=.65f),RoundedCornerShape(18.dp)).testTag("wetv-account")) { Text(if(accountState=="signed_in") tr(language,"● Akun","● Account") else tr(language,"Akun","Account"),color=Color.White,fontSize=11.sp) }
                Spacer(Modifier.width(6.dp))
                Box {
                TextButton(onClick={qualityMenu=true},modifier=Modifier.background(Color.Black.copy(alpha=.65f),RoundedCornerShape(18.dp)).testTag("wetv-quality")) { Text("${quality}p ▾",color=Color.White,fontSize=11.sp) }
                DropdownMenu(expanded=qualityMenu,onDismissRequest={qualityMenu=false}) {
                    listOf("144","270","480","720").forEach { option ->
                        DropdownMenuItem(text={Text(option+"p"+(if(option==quality) " ✓" else ""))},onClick={
                            qualityMenu=false
                            if(option!=quality) {
                                quality=option
                                preferences?.edit()?.putString("wetv_quality",option)?.apply()
                                currentWebView?.let { view ->
                                    val updated=runCatching { WebViewCompat.addDocumentStartJavaScript(view,WeTVQuality.documentScript(option)+";"+WeTVComments.documentScript,setOf("https://wetv.vip")) }.getOrNull()
                                    if(updated==null) qualityAvailable=false else {
                                        qualityScript?.remove();qualityScript=updated
                                        view.evaluateJavascript(WeTVQuality.applyPreferenceScript(option),null)
                                    }
                                }
                                activity?.let { Toast.makeText(it,tr(language,"Kualitas berlaku pada episode berikutnya.","Quality applies to the next episode."),Toast.LENGTH_LONG).show() }
                            }
                        })
                    }
                }
                }
            }
            if(preparing && !qualityBlocked) PlayerPreparationScreen("wetv",language,slow,pageFailure || (playbackState?.error ?: 0)>0,onRetry={slow=false;pageFailure=false;playbackState=null;attempt++;currentWebView?.reload()},onPage={switchMode(false)},onBack=onBack)
            if(qualityBlocked) Column(Modifier.fillMaxSize().background(Background).padding(30.dp).testTag("wetv-quality-limit"),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(88.dp))
                Spacer(Modifier.height(18.dp))
                Text(if(qualitySafety=="storage") tr(language,"Pengaturan kualitas belum dapat diterapkan. Coba lagi.","The quality setting could not be applied. Try again.") else tr(language,"Resolusi melebihi batas 720p. Pemutaran dijeda untuk menghemat kuota.","Resolution exceeds the 720p limit. Playback is paused to save data."),color=Color.White)
                TextButton(onClick={quality="480";preferences?.edit()?.putString("wetv_quality","480")?.apply();currentWebView?.let { view -> val updated=runCatching { WebViewCompat.addDocumentStartJavaScript(view,WeTVQuality.documentScript("480")+";"+WeTVComments.documentScript,setOf("https://wetv.vip")) }.getOrNull();if(updated==null) qualityAvailable=false else { qualityScript?.remove();qualityScript=updated;qualitySafety="ok";playbackState=null;preparing=true;slow=false;attempt++;view.reload() } }}) { Text(tr(language,"Coba 480p","Try 480p"),color=Cyan) }
                TextButton(onClick=onBack) { Text(tr(language,"Kembali","Back"),color=Muted) }
            }
        }
    }
}

@Composable private fun OfficialPlayerBrand(language: AppLanguage, aspect: Float) {
    val activity=LocalContext.current as? ComponentActivity
    var donationOpen by remember { mutableStateOf(false) }
    var pendingQrPoster by remember { mutableStateOf<ByteArray?>(null) }
    val saveQrPoster=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bytes=pendingQrPoster
        pendingQrPoster=null
        if(uri!=null && bytes!=null) {
            val saved=runCatching { activity?.contentResolver?.openOutputStream(uri)?.use { it.write(bytes) } != null }.getOrDefault(false)
            activity?.let { Toast.makeText(it,if(saved) "QRIS tersimpan" else "QRIS tidak dapat disimpan",Toast.LENGTH_LONG).show() }
        }
    }
    val animation=rememberInfiniteTransition(label="official-donation-pulse")
    val scale by animation.animateFloat(initialValue=.97f,targetValue=1.03f,animationSpec=infiniteRepeatable(tween(1200),RepeatMode.Reverse),label="official-donation-scale")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ratio=aspect.coerceIn(.2f,5f)
        val videoWidth=minOf(maxWidth,maxHeight*ratio)
        val videoHeight=minOf(maxHeight,maxWidth/ratio)
        val left=(maxWidth-videoWidth)/2
        val top=(maxHeight-videoHeight)/2
        val logoTop=(top+54.dp).coerceAtMost(top+videoHeight-44.dp).coerceAtLeast(top)
        val donationTop=(top+videoHeight*.72f).coerceAtMost(top+videoHeight-38.dp).coerceAtLeast(top)
        Image(painterResource(R.drawable.cinvo_watermark),contentDescription="Watermark CINVO",contentScale=ContentScale.Fit,modifier=Modifier.offset(x=left+10.dp,y=logoTop).size(width=36.dp,height=44.dp).alpha(.88f))
        Box(Modifier.offset(x=(left+videoWidth-110.dp).coerceAtLeast(left),y=donationTop).size(width=100.dp,height=38.dp).scale(scale).clip(RoundedCornerShape(24.dp)).clickable(role=Role.Button) { donationOpen=true }.semantics { contentDescription=if(language==AppLanguage.ID) "Donasi untuk CINVO" else "Support CINVO" }.testTag("donation-button"),contentAlignment=Alignment.Center) {
            Image(painterResource(R.drawable.cinvo_donation),contentDescription=null,contentScale=ContentScale.Fit,modifier=Modifier.fillMaxSize())
        }
    }
    if(donationOpen) Dialog(onDismissRequest={donationOpen=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.fillMaxWidth(.94f).fillMaxHeight(.84f).clip(RoundedCornerShape(22.dp)).background(Panel)) {
            Row(Modifier.fillMaxWidth().padding(start=16.dp,end=8.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(tr(language,"Donasi CINVO","Support CINVO"),modifier=Modifier.weight(1f),fontWeight=FontWeight.Bold,color=Color.White)
                TextButton(onClick={donationOpen=false}) { Text("✕",color=Color.White) }
            }
            AndroidView(modifier=Modifier.fillMaxSize(),factory={context -> WebView(context).apply {
                settings.javaScriptEnabled=true
                settings.domStorageEnabled=true
                settings.allowFileAccess=false
                settings.allowContentAccess=false
                addJavascriptInterface(QrDownloadBridge { bytes -> pendingQrPoster=bytes;saveQrPoster.launch("CINVO-Donasi-QRIS.png") },"CinvoDownload")
                webViewClient=object:WebViewClient(){
                    override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
                        val uri=request.url
                        return uri.scheme!="https" || uri.host!="cinvo.zevo.biz.id" || uri.path!="/donasi"
                    }
                }
                loadUrl("https://cinvo.zevo.biz.id/donasi?embedded=1&lang=${if(language==AppLanguage.ID) "id" else "en"}")
            }},onRelease={it.removeJavascriptInterface("CinvoDownload");it.destroy()})
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun ReelPlayer(session: ReelSession, language: AppLanguage, account:CinvoAccount, donorPipEligible:Boolean, onLogin:()->Unit, onDonorRefresh:()->Unit, onEpisodeIndex:(Int)->Unit, onBack: () -> Unit) {
    val activity = LocalContext.current as? ComponentActivity
    val pager = rememberPagerState(initialPage=session.initialPage, pageCount={session.detail.episodes.size})
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.settledPage) { onEpisodeIndex(pager.settledPage) }
    var autoLanguage by remember(session.detail.source.key) { mutableStateOf<AutoCaptionConfig?>(null) }
    var screenTranslation by remember(session.detail.source.key) { mutableStateOf<SubtitleTranslationConfig?>(null) }
    var trackTranslation by remember(session.detail.source.key) { mutableStateOf<SubtitleTranslationConfig?>(null) }
    var controlsVisible by remember(pager.settledPage) { mutableStateOf(true) }
    var donationOpen by remember { mutableStateOf(false) }
    var commentsOpen by remember { mutableStateOf(false) }
    var videoAspect by remember(pager.settledPage) { mutableFloatStateOf(9f/16f) }
    var drawer by remember { mutableStateOf(false) }
    val pipActivity = activity as? MainActivity
    val inPip = pipActivity?.pipMode == true
    var videoPlaying by remember(pager.settledPage) { mutableStateOf(false) }
    SideEffect {
        pipActivity?.pipAllowed = donorPipEligible && !donationOpen && !drawer && !commentsOpen
        pipActivity?.pipPlaying = videoPlaying
        pipActivity?.pipAspect = videoAspect
    }
    DisposableEffect(pipActivity) { onDispose { pipActivity?.pipAllowed = false; pipActivity?.pipPlaying = false } }

    val animation = rememberInfiniteTransition(label="donation-pulse")
    val donateScale by animation.animateFloat(initialValue=.97f,targetValue=1.03f,animationSpec=infiniteRepeatable(tween(1200),RepeatMode.Reverse),label="donation-scale")
    DisposableEffect(activity) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    BackHandler(enabled=drawer) { drawer=false }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(state=pager,modifier=Modifier.fillMaxSize().testTag("reel-pager")) { page ->
            if (page == pager.settledPage) ReelEpisode(session.detail, session.detail.episodes[page],language,autoLanguage,{ autoLanguage=it },screenTranslation,{ screenTranslation=it },trackTranslation,{ trackTranslation=it },controlsVisible,{ controlsVisible=it },{ videoPlaying=it },{
                val next = nextEpisodePage(page, pager.settledPage, pager.currentPage, session.detail.episodes.size, pager.isScrollInProgress)
                if (next != null) scope.launch {
                    if (nextEpisodePage(page, pager.settledPage, pager.currentPage, session.detail.episodes.size, pager.isScrollInProgress) == next) pager.animateScrollToPage(next)
                }
            }) { ratio -> if(page==pager.settledPage) videoAspect=ratio }
            else if(session.detail.episodes[page].locked==false) PlayerPreparationScreen(session.detail.source.provider,language)
            else Box(Modifier.fillMaxSize().background(Color.Black))
        }

        if (!inPip) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val ratio=videoAspect.coerceIn(.2f,5f)
            val videoWidth = minOf(maxWidth, maxHeight * ratio)
            val videoHeight = minOf(maxHeight, maxWidth / ratio)
            val videoLeft = (maxWidth-videoWidth)/2
            val videoTop = (maxHeight-videoHeight)/2
            val logoTop = (videoTop + 54.dp).coerceAtMost(videoTop+videoHeight-44.dp).coerceAtLeast(videoTop)
            val donationTop = (videoTop + videoHeight*.72f).coerceAtMost(videoTop+videoHeight-38.dp).coerceAtLeast(videoTop)
            Image(painterResource(R.drawable.cinvo_watermark),contentDescription="Watermark CINVO",contentScale=ContentScale.Fit,modifier=Modifier.offset(x=videoLeft+10.dp,y=logoTop).size(width=36.dp,height=44.dp).alpha(.88f))
            Box(Modifier.offset(x=(videoLeft+videoWidth-110.dp).coerceAtLeast(videoLeft),y=donationTop).size(width=100.dp,height=38.dp).scale(donateScale).clip(RoundedCornerShape(24.dp)).clickable(role=Role.Button) { donationOpen=true }.semantics { contentDescription=if(language==AppLanguage.ID) "Donasi untuk CINVO" else "Support CINVO" }.testTag("donation-button"),contentAlignment=Alignment.Center) {
                Image(painterResource(R.drawable.cinvo_donation),contentDescription=null,contentScale=ContentScale.Fit,modifier=Modifier.fillMaxSize())
            }
        }

        var drag by remember { mutableFloatStateOf(0f) }
        Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight(.40f).width(48.dp).testTag("reel-swipe-zone").pointerInput(pager.settledPage, drawer) {
            detectVerticalDragGestures(onDragStart={drag=0f},onVerticalDrag={change,amount -> change.consume();drag+=amount},onDragEnd={
                if (!drawer && drag < -60f && pager.settledPage < session.detail.episodes.lastIndex) scope.launch { pager.animateScrollToPage(pager.settledPage+1) }
                if (!drawer && drag > 60f && pager.settledPage > 0) scope.launch { pager.animateScrollToPage(pager.settledPage-1) }
            })
        })
        if (controlsVisible) Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().testTag("reel-controls-top").background(Brush.verticalGradient(listOf(Color(0xCC000000),Color.Transparent))).padding(horizontal=12.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack){Text(tr(language,"‹ Kembali","‹ Back"),color=Color.White)}
            Spacer(Modifier.weight(1f))
            if(DISCUSSION_UI_ENABLED) TextButton(onClick={commentsOpen=true},modifier=Modifier.testTag("player-discussion")) { Text("💬",color=Color.White) }
            if (donorPipEligible && android.os.Build.VERSION.SDK_INT >= 26) TextButton(enabled=videoPlaying,onClick={pipActivity?.tryEnterDonorPip()}) { Text("PiP",color=Color.White) }
            TextButton(onClick={drawer=true}){Text(tr(language,"☷ Episode","☷ Episodes"),color=Color.White)}
        }
        if (controlsVisible) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("reel-controls-bottom").background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xDD000000)))).padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.detail.title,color=Color.White,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text("${session.detail.source.provider.uppercase()}  ·  Episode ${session.detail.episodes[pager.settledPage].number}",color=Color.White.copy(alpha=.8f),fontSize=12.sp)
            }
            TextButton(enabled=pager.settledPage>0,onClick={scope.launch{pager.animateScrollToPage(pager.settledPage-1)}}){Text("↑",fontSize=24.sp,color=if(pager.settledPage>0)Color.White else Muted)}
            TextButton(enabled=pager.settledPage<session.detail.episodes.lastIndex,onClick={scope.launch{pager.animateScrollToPage(pager.settledPage+1)}}){Text("↓",fontSize=24.sp,color=if(pager.settledPage<session.detail.episodes.lastIndex)Color.White else Muted)}
        }
        if(commentsOpen) PlayerDiscussionOverlay(language==AppLanguage.ID,account,session.discussionSource.provider,session.discussionSource.sourceId,session.discussionSource.title,onClose={commentsOpen=false},onLogin=onLogin)
        if(donationOpen) ProfileDonationDialog(language,account) { donationOpen=false; onDonorRefresh() }
        if(drawer) {
            var episodeRange by remember { mutableIntStateOf(pager.settledPage/50) }
            val context=LocalContext.current
            val played=remember(drawer,pager.settledPage) { EpisodeHistory(context).started(session.detail.source.provider,session.detail.source.sourceId) }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.38f)).clickable { drawer=false })
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.58f),shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp),color=Color(0xE6181620),tonalElevation=0.dp) {
                Column(Modifier.fillMaxSize().padding(horizontal=18.dp)) {
                    Box(Modifier.align(Alignment.CenterHorizontally).padding(top=10.dp,bottom=4.dp).size(width=36.dp,height=4.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha=.35f)))
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(tr(language,"Daftar episode","Episodes"),color=Color.White,fontWeight=FontWeight.Bold,fontSize=18.sp);Text("${pager.settledPage+1} / ${session.detail.episodes.size}",color=Color.White.copy(alpha=.55f),fontSize=11.sp) }
                        TextButton(onClick={drawer=false}){Text(tr(language,"Tutup","Close"),color=Cyan)}
                    }
                    if(session.detail.episodes.size>50) LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        items((0 until (session.detail.episodes.size+49)/50).toList()) { range ->
                            val first=session.detail.episodes[range*50].number
                            val last=session.detail.episodes[minOf(range*50+49,session.detail.episodes.lastIndex)].number
                            FilterChip(selected=episodeRange==range,onClick={episodeRange=range},label={Text("$first–$last")})
                        }
                    }
                    LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("reel-episode-list")) {
                        items(session.detail.episodes.drop(episodeRange*50).take(50), key={it.id+":"+it.number}) { episode ->
                            val index=session.detail.episodes.indexOf(episode)
                            Row(Modifier.fillMaxWidth().padding(vertical=3.dp).clip(RoundedCornerShape(12.dp)).background(if(index==pager.settledPage) Color.White.copy(alpha=.12f) else Color.Transparent).clickable { drawer=false; scope.launch { pager.scrollToPage(index) } }.padding(vertical=12.dp,horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text("Episode ${episode.number}",color=if(index==pager.settledPage) Cyan else Color.White,fontWeight=if(index==pager.settledPage) FontWeight.Bold else FontWeight.Normal,modifier=Modifier.weight(1f))
                                if(episode.id in played) Text(tr(language,"Pernah diputar  ","Played  "),color=Cyan,fontSize=10.sp)
                                if(episode.locked==true)Text(tr(language,"Terkunci oleh sumber","Locked by source"),color=Muted,fontSize=11.sp)
                                else if(episode.locked==null) Text(tr(language,"Status belum diketahui","Status unknown"),color=Muted,fontSize=11.sp)
                            }
                        }
                    }
                }
            }
        }
        } // playback chrome is hidden in picture-in-picture
    }
}

private data class AutoCaptionConfig(val source: SpeechLanguage, val target: String, val spoken: String = "auto")
private data class SubtitleTranslationConfig(val source: String, val target: String)

@Composable private fun ReelEpisode(detail: SeriesDetail, episode: Episode, language: AppLanguage, autoLanguage: AutoCaptionConfig?, onAutoLanguage: (AutoCaptionConfig?) -> Unit, screenTranslation: SubtitleTranslationConfig?, onScreenTranslation: (SubtitleTranslationConfig?) -> Unit, trackTranslation: SubtitleTranslationConfig?, onTrackTranslation: (SubtitleTranslationConfig?) -> Unit, controlsVisible: Boolean, onControlsVisible: (Boolean) -> Unit, onPlayingChanged: (Boolean) -> Unit, onEnded: () -> Unit, onVideoAspect: (Float) -> Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var media by remember(detail.source.key,episode.id) { mutableStateOf<SourceTitle?>(null) }
    var loading by remember(detail.source.key,episode.id) { mutableStateOf(episode.locked == false) }
    var error by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var isPlaying by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    LaunchedEffect(isPlaying) { onPlayingChanged(isPlaying) }
    DisposableEffect(Unit) { onDispose { onPlayingChanged(false) } }

    var frameRendered by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var noFrameWarning by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var subtitleMenu by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var subtitleSelected by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var activeLabel by remember(detail.source.key,episode.id) { mutableStateOf("") }
    var tracks by remember(detail.source.key,episode.id) { mutableStateOf<Tracks?>(null) }
    var retry by remember(detail.source.key,episode.id) { mutableIntStateOf(0) }
    var showAutoCaptionConsent by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var showTrackTranslation by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var showScreenTranslation by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var playerView by remember(detail.source.key,episode.id) { mutableStateOf<PlayerView?>(null) }
    var screenTranslated by remember(detail.source.key,episode.id) { mutableStateOf("") }
    var screenStatus by remember(detail.source.key,episode.id) { mutableStateOf("") }
    var showModelManager by remember(detail.source.key,episode.id) { mutableStateOf(false) }
    var trackCue by remember(detail.source.key,episode.id) { mutableStateOf("") }
    var trackTranslated by remember(detail.source.key,episode.id) { mutableStateOf("") }
    var trackStatus by remember(detail.source.key,episode.id) { mutableStateOf("") }
    var autoCaptionStatus by remember(detail.source.key,episode.id,retry) { mutableStateOf("") }
    var autoCaptionStatusVisible by remember(detail.source.key,episode.id,retry) { mutableStateOf(false) }
    var captionAttempt by remember(detail.source.key,episode.id,retry) { mutableIntStateOf(0) }
    var captionFailed by remember(detail.source.key,episode.id,retry) { mutableStateOf(false) }
    var autoCaptionText by remember(detail.source.key,episode.id,retry) { mutableStateOf("") }
    val autoTimeline = remember(detail.source.key,episode.id,retry) { CaptionTimeline() }
    LaunchedEffect(detail.source.key,episode.id,retry) {
        media=null;error=false;frameRendered=false;noFrameWarning=false
        if(episode.locked==false) { loading=true;media=loadPlayback(detail.source,episode);loading=false;if(media==null){error=true;Diagnostics.videoFailure(context,detail.source.provider,"playback_source_unavailable","load_playback")} } else loading=false
    }
    val player = remember(media) {
        media?.let { source ->
            val headers = when(source.provider) {
                "reelshort" -> mapOf("Referer" to "https://www.reelshort.com/", "Origin" to "https://www.reelshort.com")
                "shortmax" -> mapOf("Referer" to "https://www.shorttv.live/", "Origin" to "https://www.shorttv.live")
                "flickreels" -> mapOf("Referer" to "https://www.flickreels.net/", "Origin" to "https://www.flickreels.net")
                else -> emptyMap()
            }
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
                .setDefaultRequestProperties(headers)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory))
                .build().apply {
            addListener(object:Player.Listener {
                override fun onPlayerError(playbackError:PlaybackException) { error=true;Diagnostics.videoFailure(context,detail.source.provider,playbackError.errorCodeName,"player_error") }
                override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState == Player.STATE_ENDED) onEnded() }
                override fun onRenderedFirstFrame() { frameRendered=true;noFrameWarning=false }
                override fun onVideoSizeChanged(videoSize:VideoSize) { if(videoSize.width>0 && videoSize.height>0) onVideoAspect(videoSize.width.toFloat()*videoSize.pixelWidthHeightRatio/videoSize.height) }
                override fun onIsPlayingChanged(value:Boolean) { isPlaying=value }
                override fun onTracksChanged(value:Tracks) {
                    tracks=value
                    val textGroups=value.groups.filter { it.type==C.TRACK_TYPE_TEXT }
                    if (media?.subtitles?.isNotEmpty() == true && textGroups.isEmpty()) Diagnostics.send(context, "android_subtitle_track_failure", mapOf("provider" to detail.source.provider, "phase" to "track_selection", "track_count" to value.groups.size.toString(), "subtitle_count" to media?.subtitles?.size.toString()))
                    val selected=textGroups.flatMap { group -> (0 until group.length).filter { group.isTrackSelected(it) }.map { group.getTrackFormat(it).label.orEmpty() } }
                    activeLabel=selected.firstOrNull().orEmpty();subtitleSelected=activeLabel.isNotEmpty()
                }
            })
            val preferredLanguage=if(language==AppLanguage.ID) "id" else "en"
            val configs=source.subtitles.map { sub -> MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url)).setMimeType(MimeTypes.TEXT_VTT).setLanguage(sub.language).setLabel(if(sub.language.startsWith("id")) "Bahasa Indonesia" else sub.language).setSelectionFlags(if(sub.language.startsWith(preferredLanguage)) C.SELECTION_FLAG_DEFAULT else 0).build() }
            if(source.subtitles.any { it.language.startsWith(preferredLanguage) }) trackSelectionParameters=trackSelectionParameters.buildUpon().setPreferredTextLanguage(preferredLanguage).build()
            val builder=MediaItem.Builder().setUri(source.playbackUrl!!).setSubtitleConfigurations(configs)
            if(source.provider in listOf("shortmax","flickreels")||(source.provider=="reelshort"&&source.playbackUrl.orEmpty().endsWith(".m3u8")))builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            setMediaItem(builder.build());prepare();playWhenReady=true
        } }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) {
                trackCue = cueGroup.cues.mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotEmpty) }.joinToString("\n").take(1000)
            }
        }
        player?.addListener(listener)
        trackCue = player?.currentCues?.cues?.mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotEmpty) }?.joinToString("\n")?.take(1000).orEmpty()
        onDispose { player?.removeListener(listener); trackCue = "" }
    }
    LaunchedEffect(player, trackTranslation) {
        val config = trackTranslation
        trackTranslated = ""
        trackStatus = ""
        if (player != null && config != null) {
            val translator = LocalCaptionTranslator(config.source, config.target)
            try {
                trackStatus = tr(language,"Menyiapkan model terjemahan subtitle…","Preparing subtitle translation models…")
                translator.prepare(wifiOnly=false)
                trackStatus = ""
                snapshotFlow { trackCue }.collectLatest { text ->
                    trackTranslated = ""
                    if (text.isNotBlank()) {
                        val translated = translator.translate(text).trim()
                        if (trackCue == text) trackTranslated = translated
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { trackStatus = tr(language,"Terjemahan subtitle gagal. Subtitle asli tetap tersedia.","Subtitle translation failed. Original subtitles remain available.") }
            finally { translator.close() }
        }
    }
    LaunchedEffect(player, playerView, screenTranslation) {
        val config = screenTranslation
        val view = playerView
        screenTranslated = ""; screenStatus = ""
        if (player != null && view != null && config != null) {
            val translator = LocalCaptionTranslator(config.source, config.target)
            val reader = ScreenSubtitleReader(config.source)
            try {
                screenStatus = tr(language,"Menyiapkan model terjemahan dan pembaca teks…","Preparing translation and text recognition models…")
                translator.prepare(wifiOnly=false)
                reader.prepare(context) { progress ->
                    screenStatus = tr(language,"Menyiapkan model pembaca teks", "Preparing text recognition model") + (progress?.let { ": $it%" } ?: "…")
                }
                var previous = ""
                var pendingModelAttempts = 0
                while (true) {
                    if (!player.isPlaying) { screenTranslated = ""; previous = ""; delay(1000); continue }
                    val surface = view.videoSurfaceView as? android.view.SurfaceView ?: error("video_surface_unsupported")
                    val startPosition = player.currentPosition
                    val detected = try { reader.read(surface) } catch (e: com.google.mlkit.common.MlKitException) {
                        if (e.errorCode == com.google.mlkit.common.MlKitException.UNAVAILABLE) {
                            pendingModelAttempts++
                            if (pendingModelAttempts > 40) error("ocr_model_unavailable")
                            screenStatus = tr(language,"Mengunduh model pembaca teks melalui Google Play…","Downloading text recognition model through Google Play…")
                            delay(3000); continue
                        } else throw e
                    }
                    if (!player.isPlaying || kotlin.math.abs(player.currentPosition - startPosition) > 3000) { screenTranslated = ""; previous = ""; continue }
                    screenStatus = ""; pendingModelAttempts = 0
                    if (detected != previous) {
                        screenTranslated = ""
                        if (detected.isNotBlank()) {
                            val result = translator.translate(detected).trim()
                            if (player.isPlaying && kotlin.math.abs(player.currentPosition - startPosition) <= 3000) { screenTranslated = result; previous = detected }
                            else previous = ""
                        } else previous = ""
                    }
                    delay(1500)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { screenStatus = tr(language,"Pembaca teks video tidak tersedia. Coba subtitle bawaan atau suara.","Video text recognition unavailable. Try subtitle tracks or speech.") }
            finally { reader.close(); translator.close() }
        }
    }
    LaunchedEffect(player, autoLanguage, captionAttempt) {
        val config = autoLanguage
        captionFailed = false
        val source = media
        val session = autoTimeline.reset()
        autoCaptionText = ""
        if (player != null && config != null && source?.playbackUrl != null) {
            captionsFromService(context, source.playbackUrl, config.source, config.target, config.spoken).collect { event ->
                when(event) {
                    CaptionEvent.Preparing -> autoCaptionStatus = tr(language,"Memeriksa model suara di perangkat…","Checking the on-device speech model…")
                    CaptionEvent.TranslationModel -> autoCaptionStatus = tr(language,"Menyiapkan model terjemahan…","Preparing translation models…")
                    is CaptionEvent.Progress -> autoCaptionStatus = if(event.total>0) tr(language,"Mengunduh model suara: ","Downloading speech model: ")+((event.current*100/event.total).coerceIn(0,100)).toString()+"%" else tr(language,"Mengunduh model suara…","Downloading speech model…")
                    is CaptionEvent.LanguageDetected -> autoCaptionStatus = tr(language,"Bahasa audio: ","Audio language: ") + java.util.Locale.forLanguageTag(event.language).getDisplayLanguage(if(language == AppLanguage.ID) java.util.Locale.forLanguageTag("id") else java.util.Locale.ENGLISH)
                    CaptionEvent.Processing -> autoCaptionStatus = tr(language,"Memproses suara di perangkat; teks bisa terlambat.","Processing audio on device; captions may be delayed.")
                    is CaptionEvent.Cue -> autoTimeline.add(session,event.value)
                    CaptionEvent.Done -> autoCaptionStatus = if (autoTimeline.first() != null) tr(language,"Terjemahan otomatis siap. Jika terlewat, ulangi episode.","Auto translation ready. Replay if captions were missed.") else tr(language,"Tidak ada ucapan yang dikenali.","No speech was recognized.")
                    is CaptionEvent.Error -> {
                        captionFailed = true
                        autoCaptionStatus = when (event.reason) {
                            "speech_model" -> tr(language,"Model suara gagal disiapkan. Periksa koneksi dan ruang penyimpanan.","Speech model preparation failed. Check connection and storage.")
                            "translation_model" -> tr(language,"Model bahasa gagal disiapkan. Periksa koneksi.","Translation model preparation failed. Check your connection.")
                            "unsupported_language" -> tr(language,"Bahasa yang terdeteksi belum didukung. Pilih bahasa audio manual.","Detected language is unsupported. Choose an audio language manually.")
                            "audio" -> tr(language,"Audio belum dapat diproses. Coba lagi atau pilih teks di video.","Audio could not be processed. Retry or select video text.")
                            "translation" -> tr(language,"Penerjemahan teks gagal. Coba lagi.","Text translation failed. Try again.")
                            else -> tr(language,"Proses terjemahan terhenti. Coba lagi lewat CC.","Translation stopped. Retry using CC.")
                        }
                        Diagnostics.send(context,"android_caption_failure")
                    }
                }
            }
        } else autoCaptionStatus = ""
    }
    LaunchedEffect(autoCaptionStatus) {
        autoCaptionStatusVisible = autoCaptionStatus.isNotEmpty()
        if (autoCaptionStatusVisible) { delay(if(captionFailed) 10000 else 4000); autoCaptionStatusVisible = false }
    }
    LaunchedEffect(player, autoLanguage) {
        while (player != null && autoLanguage != null) {
            autoCaptionText = autoTimeline.at(player.currentPosition)?.text.orEmpty()
            delay(200)
        }
    }
    if (showAutoCaptionConsent) {
        var speech by remember { mutableStateOf(SpeechLanguage.AUTO) }
        var spoken by remember { mutableStateOf("auto") }
        var speechMenu by remember { mutableStateOf(false) }
        var target by remember { mutableStateOf("id") }
        var targetMenu by remember { mutableStateOf(false) }
        val locale = if (language == AppLanguage.ID) java.util.Locale.forLanguageTag("id") else java.util.Locale.ENGLISH
        val options = remember(locale) { com.google.mlkit.nl.translate.TranslateLanguage.getAllLanguages().sortedBy { java.util.Locale.forLanguageTag(it).getDisplayLanguage(locale) } }
        AlertDialog(
            onDismissRequest = { showAutoCaptionConsent = false },
            title = { Text(tr(language,"Terjemahan suara","Speech translation")) },
            text = { Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())) {
                Text(tr(language,"Mesin suara","Speech engine"))
                TextButton(onClick={speech=SpeechLanguage.AUTO}) { Text((if(speech==SpeechLanguage.AUTO) "✓ " else "") + "Whisper Tiny") }
                Row {
                    TextButton(onClick={speech=SpeechLanguage.CHINESE}) { Text((if(speech==SpeechLanguage.CHINESE) "✓ " else "") + tr(language,"Mandarin (Vosk)","Chinese (Vosk)")) }
                    TextButton(onClick={speech=SpeechLanguage.ENGLISH}) { Text((if(speech==SpeechLanguage.ENGLISH) "✓ " else "") + tr(language,"Inggris (Vosk)","English (Vosk)")) }
                }
                if (speech==SpeechLanguage.AUTO) {
                    Text(tr(language,"Bahasa audio","Audio language"))
                    Box {
                        TextButton(onClick={speechMenu=true},modifier=Modifier.testTag("caption-spoken")) { Text(if(spoken=="auto") tr(language,"Otomatis","Automatic") else java.util.Locale.forLanguageTag(spoken).getDisplayLanguage(locale)) }
                        DropdownMenu(expanded=speechMenu,onDismissRequest={speechMenu=false}) {
                            DropdownMenuItem(text={Text(tr(language,"Otomatis","Automatic"))},onClick={spoken="auto";speechMenu=false})
                            options.forEach { code -> DropdownMenuItem(text={Text(java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale))},onClick={spoken=code;speechMenu=false}) }
                        }
                    }
                }
                Text(tr(language,"Bahasa tujuan","Target language"))
                Box {
                    TextButton(onClick={targetMenu=true}, modifier=Modifier.testTag("caption-target")) { Text(java.util.Locale.forLanguageTag(target).getDisplayLanguage(locale)) }
                    DropdownMenu(expanded=targetMenu,onDismissRequest={targetMenu=false}) {
                        options.forEach { code -> DropdownMenuItem(text={Text(java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale))},onClick={target=code;targetMenu=false}) }
                    }
                }
                Text(tr(language,"Model suara dan bahasa diunduh jika diperlukan. Suara diproses di perangkat. Whisper dapat mendeteksi bahasa dari suara. Hasil bisa terlambat atau kurang akurat. Jika video sudah menampilkan teks, coba Terjemahkan teks di video.","Speech and language models download when needed. Audio is processed on device. Whisper can detect the spoken language. Results may be delayed or inaccurate. If the video already shows text, try Translate text in video."),fontSize=12.sp)
            } },
            confirmButton = { TextButton(onClick={onTrackTranslation(null);onScreenTranslation(null);onAutoLanguage(AutoCaptionConfig(speech,target,if(speech==SpeechLanguage.AUTO) spoken else "auto"));showAutoCaptionConsent=false}) { Text(tr(language,"Mulai","Start")) } },
            dismissButton = { TextButton(onClick={showAutoCaptionConsent=false}) { Text(tr(language,"Batal","Cancel")) } }
        )
    }
    if (showModelManager) {
        val scope = rememberCoroutineScope()
        val manager = remember { com.google.mlkit.common.model.RemoteModelManager.getInstance() }
        var revision by remember { mutableIntStateOf(0) }
        var speechModels by remember { mutableStateOf(emptyList<SpeechLanguage>()) }
        var translationModels by remember { mutableStateOf(emptyList<com.google.mlkit.nl.translate.TranslateRemoteModel>()) }
        var status by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val locale = if (language == AppLanguage.ID) java.util.Locale.forLanguageTag("id") else java.util.Locale.ENGLISH
        LaunchedEffect(revision) {
            try {
                speechModels = withContext(Dispatchers.IO) { SpeechLanguage.entries.filter { if(it==SpeechLanguage.AUTO) WhisperSpeechModel.installed(context) else java.io.File(context.filesDir,"speech-models/${it.archive}/.installed-sha256").isFile } }
                translationModels = manager.getDownloadedModels(com.google.mlkit.nl.translate.TranslateRemoteModel::class.java).await().sortedBy { it.language }
            } catch (cancelled: CancellationException) { throw cancelled }
              catch (_: Exception) { status = tr(language,"Tidak dapat memeriksa model.","Could not check models.") }
        }
        AlertDialog(onDismissRequest={if(!busy) showModelManager=false},title={Text(tr(language,"Model offline","Offline models"))},text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())) {
            Text(tr(language,"Model suara","Speech models"),fontWeight=FontWeight.Bold)
            if(speechModels.isEmpty()) Text(tr(language,"Belum ada model suara.","No speech models installed."))
            speechModels.forEach { model -> Row(verticalAlignment=Alignment.CenterVertically) {
                Text(when(model) { SpeechLanguage.AUTO -> "Whisper Tiny"; SpeechLanguage.CHINESE -> tr(language,"Mandarin (Vosk)","Chinese (Vosk)"); SpeechLanguage.ENGLISH -> tr(language,"Inggris (Vosk)","English (Vosk)") },modifier=Modifier.weight(1f))
                TextButton(enabled=!busy && autoLanguage==null && trackTranslation==null && screenTranslation==null,onClick={busy=true;scope.launch {
                    status=tr(language,"Menghapus model…","Deleting model…")
                    val ok=try { removeSpeechModel(context,model).first() } catch (cancelled:CancellationException) { throw cancelled } catch (_:Exception) { false }
                    status=if(ok) tr(language,"Model dihapus.","Model deleted.") else tr(language,"Model gagal dihapus.","Could not delete model.")
                    busy=false;revision++
                }}) { Text(tr(language,"Hapus","Delete")) }
            } }
            Spacer(Modifier.height(12.dp));Text(tr(language,"Model terjemahan","Translation models"),fontWeight=FontWeight.Bold)
            if(translationModels.isEmpty()) Text(tr(language,"Belum ada model terjemahan.","No translation models installed."))
            translationModels.forEach { model -> Row(verticalAlignment=Alignment.CenterVertically) {
                Text(java.util.Locale.forLanguageTag(model.language).getDisplayLanguage(locale),modifier=Modifier.weight(1f))
                TextButton(enabled=!busy && autoLanguage==null && trackTranslation==null && screenTranslation==null,onClick={busy=true;scope.launch {
                    status=tr(language,"Menghapus model…","Deleting model…")
                    status=try { manager.deleteDownloadedModel(model).await();tr(language,"Model dihapus.","Model deleted.") } catch (cancelled:CancellationException) { throw cancelled } catch (_:Exception) { tr(language,"Model gagal dihapus.","Could not delete model.") }
                    busy=false;revision++
                }}) { Text(tr(language,"Hapus","Delete")) }
            } }
            if(autoLanguage!=null || trackTranslation!=null || screenTranslation!=null) Text(tr(language,"Matikan terjemahan sebelum menghapus model.","Turn off translation before deleting models."),fontSize=12.sp)
            if(status.isNotEmpty()) Text(status,fontSize=12.sp)
        }},confirmButton={TextButton(enabled=!busy,onClick={showModelManager=false}){Text(tr(language,"Tutup","Close"))}})
    }
    if (showScreenTranslation) {
        val locale = if (language == AppLanguage.ID) java.util.Locale.forLanguageTag("id") else java.util.Locale.ENGLISH
        val options = remember(locale) { com.google.mlkit.nl.translate.TranslateLanguage.getAllLanguages().sortedBy { java.util.Locale.forLanguageTag(it).getDisplayLanguage(locale) } }
        var source by remember { mutableStateOf("en") }
        var target by remember { mutableStateOf("id") }
        var sourceMenu by remember { mutableStateOf(false) }
        var targetMenu by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest={showScreenTranslation=false},title={Text(tr(language,"Terjemahkan teks di video","Translate text in video"))},text={Column {
            Text(tr(language,"Bahasa teks sumber","Source text language"))
            Box { TextButton(onClick={sourceMenu=true},modifier=Modifier.testTag("screen-source")) { Text(java.util.Locale.forLanguageTag(source).getDisplayLanguage(locale)) }
                DropdownMenu(expanded=sourceMenu,onDismissRequest={sourceMenu=false}) { listOf("id","en","zh","ja","ko").forEach { code -> DropdownMenuItem(text={Text(java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale))},onClick={source=code;sourceMenu=false}) } }
            }
            Text(tr(language,"Bahasa tujuan","Target language"))
            Box { TextButton(onClick={targetMenu=true},modifier=Modifier.testTag("screen-target")) { Text(java.util.Locale.forLanguageTag(target).getDisplayLanguage(locale)) }
                DropdownMenu(expanded=targetMenu,onDismissRequest={targetMenu=false}) { options.forEach { code -> DropdownMenuItem(text={Text(java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale))},onClick={target=code;targetMenu=false}) } }
            }
            Text(tr(language,"Membaca bagian bawah gambar video di perangkat. Dapat keliru membaca teks lain. Model pembaca teks diunduh melalui Google Play; fitur mungkin tidak tersedia pada perangkat tanpa layanan Google.","Reads the lower part of the video on device and may capture other text. Text recognition models download through Google Play; this may be unavailable without Google services."),fontSize=12.sp)
        }},confirmButton={TextButton(onClick={onAutoLanguage(null);onTrackTranslation(null);onScreenTranslation(SubtitleTranslationConfig(source,target));showScreenTranslation=false}){Text(tr(language,"Mulai","Start"))}},dismissButton={TextButton(onClick={showScreenTranslation=false}){Text(tr(language,"Batal","Cancel"))}})
    }
    if (showTrackTranslation) {
        val locale = if (language == AppLanguage.ID) java.util.Locale.forLanguageTag("id") else java.util.Locale.ENGLISH
        val options = remember(locale) { com.google.mlkit.nl.translate.TranslateLanguage.getAllLanguages().sortedBy { java.util.Locale.forLanguageTag(it).getDisplayLanguage(locale) } }
        val selectedLanguage = tracks?.groups.orEmpty().filter { it.type==C.TRACK_TYPE_TEXT }.flatMap { group -> (0 until group.length).filter { group.isTrackSelected(it) }.mapNotNull { group.getTrackFormat(it).language } }.firstOrNull()?.substringBefore('-')
        var source by remember { mutableStateOf(selectedLanguage?.takeIf { it in options } ?: "en") }
        var target by remember { mutableStateOf("id") }
        var sourceMenu by remember { mutableStateOf(false) }
        var targetMenu by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest={showTrackTranslation=false}, title={Text(tr(language,"Terjemahkan track subtitle","Translate subtitle track"))}, text={Column {
            Text(tr(language,"Bahasa subtitle sumber","Source subtitle language"))
            Box { TextButton(onClick={sourceMenu=true},modifier=Modifier.testTag("subtitle-source")) { Text(java.util.Locale.forLanguageTag(source).getDisplayLanguage(locale)) }
                DropdownMenu(expanded=sourceMenu,onDismissRequest={sourceMenu=false}) { options.forEach { code -> DropdownMenuItem(text={Text(java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale))},onClick={source=code;sourceMenu=false}) } }
            }
            Text(tr(language,"Bahasa tujuan","Target language"))
            Box { TextButton(onClick={targetMenu=true},modifier=Modifier.testTag("subtitle-target")) { Text(java.util.Locale.forLanguageTag(target).getDisplayLanguage(locale)) }
                DropdownMenu(expanded=targetMenu,onDismissRequest={targetMenu=false}) { options.forEach { code -> DropdownMenuItem(text={Text(java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale))},onClick={target=code;targetMenu=false}) } }
            }
            Text(tr(language,"Pilih track subtitle yang aktif dan pastikan bahasa sumber benar. Model bahasa diunduh jika diperlukan.","Select an active subtitle track and confirm its source language. Language models download when needed."),fontSize=12.sp)
        }},confirmButton={TextButton(onClick={onAutoLanguage(null);onScreenTranslation(null);onTrackTranslation(SubtitleTranslationConfig(source,target));showTrackTranslation=false}){Text(tr(language,"Mulai","Start"))}},dismissButton={TextButton(onClick={showTrackTranslation=false}){Text(tr(language,"Batal","Cancel"))}})
    }
    LaunchedEffect(player, detail.source.key, episode.id) {
        if(player!=null && episode.locked==false) {
            var recorded=false
            while(true) {
                if(!recorded && player.currentPosition >= 2000 && frameRendered) {
                    EpisodeHistory(context).record(detail.source.provider,detail.source.sourceId,episode.id)
                    val entry=LibraryEntry(detail.source.provider,detail.source.sourceId,detail.source.title,detail.source.sourceUrl,detail.source.coverUrl,episode.number)
                    LocalLibrary(context).add("history",entry)
                    GlobalTrending.record(context,entry.provider,entry.id)
                    recorded=true
                }
                delay(1000)
            }
        }
    }
    LaunchedEffect(player, detail.source.provider) {
        if(player != null && detail.source.provider == "shortmax") {
            val watchdog=FrameWatchdog()
            while(true) {
                delay(1000)
                val warn=watchdog.tick(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),player.playWhenReady && !error,frameRendered)
                if(warn && !noFrameWarning) { noFrameWarning=true;Diagnostics.videoFailure(context,detail.source.provider,"no_first_frame","frame_watchdog") }
            }
        }
    }
    DisposableEffect(player,lifecycle) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP && (context as? MainActivity)?.isInPictureInPictureMode != true)player?.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer);player?.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black),contentAlignment=Alignment.Center) {
        if(player!=null) AndroidView(factory={PlayerView(it).apply {
            this.player=player;useController=(context as? MainActivity)?.pipMode != true;controllerShowTimeoutMs=5000
            setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
                post { if (isAttachedToWindow) onControlsVisible(visibility == android.view.View.VISIBLE) }
            })
            post { if (isAttachedToWindow) playerView=this }
        }},update={it.player=player;it.useController=(context as? MainActivity)?.pipMode != true},modifier=Modifier.fillMaxSize())
        if((loading || (player!=null && !frameRendered)) && !error && !noFrameWarning && episode.locked==false) PlayerPreparationScreen(detail.source.provider,language)
        if(episode.locked==true || episode.locked==null || error) Column(Modifier.padding(horizontal=36.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Text(when { episode.locked==true -> tr(language,"Terkunci oleh sumber","Locked by source");episode.locked==null -> tr(language,"Status akses belum diketahui","Access status unknown");else -> tr(language,"Video belum dapat diputar","Video cannot be played yet") },color=Color.White,fontWeight=FontWeight.Bold)
            if(error) { Spacer(Modifier.height(8.dp));Text(tr(language,"Sumber belum dapat dimuat di CINVO.","The source cannot be loaded in CINVO."),color=Muted,fontSize=12.sp);TextButton(onClick={retry++}) { Text(tr(language,"Coba lagi","Try again"),color=Cyan) } }
        }
        if(noFrameWarning && !error && !frameRendered) {
            Column(Modifier.padding(horizontal=36.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha=.82f)).padding(16.dp).testTag("video-frame-warning"),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(tr(language,"Gambar video belum muncul","Video image has not appeared"),color=Color.White,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(6.dp));Text(tr(language,"Pemutaran masih bermasalah. Anda bisa mencoba lagi atau memilih episode lain.","Playback is still having trouble. Try again or choose another episode."),color=Muted,fontSize=12.sp)
                TextButton(onClick={retry++}) { Text(tr(language,"Coba lagi","Try again"),color=Cyan) }
            }
        }
        if(player!=null && !error) {
            if (controlsVisible || subtitleMenu) Box(Modifier.align(Alignment.TopEnd).padding(top=58.dp,end=12.dp)) {
                TextButton(onClick={subtitleMenu=true},modifier=Modifier.background(Color.Black.copy(alpha=.58f),RoundedCornerShape(50))) { Text("CC",color=Color.White,fontWeight=FontWeight.Bold) }
                DropdownMenu(expanded=subtitleMenu,onDismissRequest={subtitleMenu=false}) {
                    val groups=tracks?.groups.orEmpty().filter { it.type==C.TRACK_TYPE_TEXT }
                    DropdownMenuItem(text={Text(tr(language,"Terjemahkan suara","Translate speech"))},onClick={subtitleMenu=false;showAutoCaptionConsent=true})
                    if (captionFailed && autoCaptionStatus.isNotBlank()) DropdownMenuItem(text={Text(autoCaptionStatus)},onClick={},enabled=false)
                    if (autoLanguage != null && captionFailed) DropdownMenuItem(text={Text(tr(language,"Coba ulang terjemahan suara","Retry speech translation"))},onClick={captionAttempt++;subtitleMenu=false})
                    if (autoLanguage != null) DropdownMenuItem(text={Text(tr(language,"Matikan terjemahan otomatis","Turn off automatic translation"))},onClick={onAutoLanguage(null);autoCaptionText="";subtitleMenu=false})
                    DropdownMenuItem(text={Text(tr(language,"Terjemahkan teks di video","Translate text in video"))},onClick={subtitleMenu=false;showScreenTranslation=true})
                    if(screenTranslation != null) DropdownMenuItem(text={Text(tr(language,"Matikan pembaca teks video","Turn off video text reading"))},onClick={onScreenTranslation(null);screenTranslated="";subtitleMenu=false})
                    DropdownMenuItem(text={Text(tr(language,"Kelola model offline","Manage offline models"))},onClick={subtitleMenu=false;showModelManager=true})
                    if(groups.isNotEmpty()) DropdownMenuItem(text={Text(tr(language,"Terjemahkan subtitle bawaan","Translate embedded subtitles"))},onClick={subtitleMenu=false;showTrackTranslation=true})
                    if(trackTranslation != null) DropdownMenuItem(text={Text(tr(language,"Matikan terjemahan subtitle","Turn off subtitle translation"))},onClick={onTrackTranslation(null);trackTranslated="";subtitleMenu=false})
                    if(groups.isEmpty()) DropdownMenuItem(text={Text(tr(language,"Subtitle tidak tersedia","Subtitles unavailable"))},onClick={subtitleMenu=false},enabled=false)
                    else {
                        DropdownMenuItem(text={Text(tr(language,"Matikan subtitle","Subtitles off"))},onClick={player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,true).build();subtitleMenu=false})
                        groups.forEach { group -> (0 until group.length).forEach { index ->
                            val label=group.getTrackFormat(index).label ?: group.getTrackFormat(index).language ?: "Subtitle"
                            DropdownMenuItem(text={Text(label+(if(group.isTrackSelected(index))" ✓" else ""))},onClick={player.trackSelectionParameters=player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT,false).setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup,listOf(index))).build();subtitleMenu=false})
                        } }
                    }
                }
            }
            if(screenTranslated.isNotEmpty()) Text(screenTranslated, modifier=Modifier.align(Alignment.BottomCenter).padding(start=24.dp,end=24.dp,bottom=165.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(6.dp)).padding(horizontal=10.dp,vertical=5.dp).testTag("translated-screen"),color=Color.White,fontSize=18.sp)
            if(controlsVisible && screenStatus.isNotEmpty()) Text(screenStatus,modifier=Modifier.align(Alignment.TopCenter).padding(start=12.dp,end=12.dp,top=155.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(6.dp)).padding(8.dp),color=Color.White,fontSize=11.sp)
            if(trackTranslated.isNotEmpty()) Text(trackTranslated, modifier=Modifier.align(Alignment.BottomCenter).padding(start=24.dp,end=24.dp,bottom=165.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(6.dp)).padding(horizontal=10.dp,vertical=5.dp).testTag("translated-track"),color=Color.White,fontSize=18.sp)
            if(controlsVisible && trackStatus.isNotEmpty()) Text(trackStatus,modifier=Modifier.align(Alignment.TopCenter).padding(start=12.dp,end=12.dp,top=130.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(6.dp)).padding(8.dp),color=Color.White,fontSize=11.sp)
            if(autoCaptionText.isNotEmpty()) Text(autoCaptionText, modifier=Modifier.align(Alignment.BottomCenter).padding(start=24.dp,end=24.dp,bottom=125.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(6.dp)).padding(horizontal=10.dp,vertical=5.dp).testTag("generated-caption"),color=Color.White,fontSize=18.sp)
            if((autoCaptionStatusVisible || controlsVisible) && autoCaptionStatus.isNotEmpty()) Text(autoCaptionStatus,modifier=Modifier.align(Alignment.TopCenter).padding(start=12.dp,end=12.dp,top=105.dp).background(Color.Black.copy(alpha=.72f),RoundedCornerShape(6.dp)).padding(8.dp).testTag(autoTimeline.first()?.let { "caption-cue-${it.startMs}-${it.endMs}" } ?: "caption-status"),color=Color.White,fontSize=11.sp)
            if(controlsVisible && isPlaying) Text(tr(language,"Memutar","Playing"),modifier=Modifier.align(Alignment.BottomEnd).padding(end=18.dp,bottom=85.dp).background(Color.Black.copy(alpha=.62f),RoundedCornerShape(8.dp)).padding(horizontal=8.dp,vertical=4.dp),color=Color.White,fontSize=10.sp)
            if(controlsVisible) Text(if(autoLanguage!=null) tr(language,"Terjemahan otomatis","Automatic translation") else if(subtitleSelected) (if(activeLabel=="Bahasa Indonesia") tr(language,"Subtitle Bahasa Indonesia aktif","Indonesian subtitles active") else "Subtitle: $activeLabel") else tr(language,"Subtitle belum aktif / tidak tersedia","Subtitles off or unavailable"),modifier=Modifier.align(Alignment.BottomStart).padding(start=18.dp,bottom=85.dp).background(Color.Black.copy(alpha=.62f),RoundedCornerShape(8.dp)).padding(horizontal=8.dp,vertical=4.dp),color=Color.White,fontSize=10.sp)
        }
    }
}
