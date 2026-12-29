package id.zevo.cinvo

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Background = Color(0xFF0D0B13)
private val Panel = Color(0xFF1B1724)
private val Muted = Color(0xFFADA5BA)
private val Pink = Color(0xFFF04BCD)
private val Cyan = Color(0xFF5CE2EC)
private val Purple = Color(0xFF9864F4)
private data class SourceTitle(val provider: String, val sourceId: String, val title: String, val sourceUrl: String, val playbackUrl: String?, val coverUrl: String?, val subtitles: List<SourceSubtitle> = emptyList()) {
    val key: String get() = "$provider:$sourceId"
}
private data class SourceSubtitle(val url: String, val language: String)
private data class Episode(val id: String, val number: Int, val locked: Boolean?)
private data class SeriesDetail(val source: SourceTitle, val title: String, val synopsis: String, val episodes: List<Episode>, val localized: Boolean)
private sealed interface DetailState {
    data object Loading : DetailState
    data object Unavailable : DetailState
    data class Ready(val value: SeriesDetail) : DetailState
}
private suspend fun readApi(provider: String, endpoint: String, sourcePath: String, episode: Int? = null): JSONObject? = withContext(Dispatchers.IO) {
    if (provider !in listOf("netshort", "shortmax", "flickreels") || endpoint !in listOf("detail", "playback")) return@withContext null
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
private suspend fun loadDetail(title: SourceTitle, preferIndonesian: Boolean): DetailState {
    val original = readApi(title.provider, "detail", Uri.parse(title.sourceUrl).path ?: return DetailState.Unavailable) ?: return DetailState.Unavailable
    if (original.optString("provider") != title.provider || original.optString("originalId") != title.sourceId) return DetailState.Unavailable
    var json = original
    var source = title
    var localized = false
    if (preferIndonesian && title.provider == "netshort") {
        // Only follow the explicit Indonesian-version relation supplied by our NetShort adapter.
        val path = original.optString("indonesianPath")
        val match = Regex("^/id/episode/[a-z0-9-]{1,200}-([0-9]{1,30})$").matchEntire(path)
        if (match != null && path != Uri.parse(title.sourceUrl).path) {
            val alternate = readApi("netshort", "detail", path)
            val alternateId = match.groupValues[1]
            if (alternate != null && alternate.optString("provider") == "netshort" && alternate.optString("originalId") == alternateId && alternate.optJSONArray("episodes")?.length()?.let { it > 0 } == true) {
                json = alternate
                source = title.copy(sourceId = alternateId, title = alternate.optString("title", title.title), sourceUrl = "https://netshort.com$path")
                localized = true
            }
        } else if (path == Uri.parse(title.sourceUrl).path && path.startsWith("/id/episode/")) localized = true
    }
    val arr = json.optJSONArray("episodes") ?: return DetailState.Unavailable
    val seen = mutableSetOf<Int>()
    val episodes = (0 until minOf(arr.length(), 1000)).mapNotNull { i ->
        val e = arr.optJSONObject(i) ?: return@mapNotNull null
        val n = e.optInt("number", 0); val id = e.optString("originalId")
        if (n < 1 || !id.matches(Regex("[0-9]+")) || !seen.add(n)) return@mapNotNull null
        val locked = if (e.isNull("locked")) null else (e.opt("locked") as? Boolean)
        Episode(id, n, locked)
    }
    if (episodes.isEmpty()) return DetailState.Unavailable
    return DetailState.Ready(SeriesDetail(source, json.optString("title", title.title), json.optString("synopsis", ""), episodes, localized))
}
private suspend fun loadPlayback(title: SourceTitle, episode: Episode): SourceTitle? {
    if (title.provider != "netshort" || episode.locked != false) return null
    val json = readApi(title.provider, "playback", Uri.parse(title.sourceUrl).path ?: return null, episode.number) ?: return null
    if (json.optString("provider") != title.provider || json.optString("originalId") != title.sourceId || json.optString("episodeId") != episode.id || json.optInt("number") != episode.number) return null
    val url = json.optString("url"); val uri = Uri.parse(url)
    if (uri.scheme != "https" || uri.host != "cfcdn.netshort.com" || uri.userInfo != null || uri.port != -1) return null
    val subs = json.optJSONArray("subtitles")
    val subtitles = if (subs == null) emptyList() else (0 until minOf(subs.length(), 40)).mapNotNull { i ->
        val sub = subs.optJSONObject(i) ?: return@mapNotNull null; val link = sub.optString("url"); val language = sub.optString("language")
        val u = Uri.parse(link)
        if (u.scheme == "https" && u.host == "cfcdn.netshort.com" && u.userInfo == null && u.port == -1 && language.matches(Regex("[a-z]{2,3}(-[A-Z]{2})?"))) SourceSubtitle(link, language) else null
    }
    return title.copy(title = "${title.title} · Episode ${episode.number}", playbackUrl = url, subtitles = subtitles)
}
private sealed interface CatalogState {
    data object Loading : CatalogState
    data class Ready(val titles: List<SourceTitle>) : CatalogState
    data object Unavailable : CatalogState
}
private suspend fun loadProviderCatalog(provider: String): CatalogState = withContext(Dispatchers.IO) {
    val route = when(provider) { "netshort", "shortmax", "flickreels" -> provider; else -> return@withContext CatalogState.Unavailable }
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("https://cinvo.zevo.biz.id/api/v1/providers/$route/catalog?release=1").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false
            requestMethod = "GET"; setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode != 200) return@withContext CatalogState.Unavailable
        val payload = connection.inputStream.bufferedReader().use { reader ->
            val buffer = CharArray(4096); val output = StringBuilder()
            while (true) { val n = reader.read(buffer); if (n < 0) break; output.append(buffer, 0, n); if (output.length > 200_000) return@withContext CatalogState.Unavailable }
            output.toString()
        }
        val json = JSONObject(payload)
        if (json.optString("provider") != provider) return@withContext CatalogState.Unavailable
        val records = json.getJSONArray("items")
        val titles = (0 until minOf(records.length(), 300)).mapNotNull { index ->
            val item = records.getJSONObject(index)
            val source = item.optString("provider"); val id = item.optString("originalId")
            val title = item.optString("title"); val link = item.optString("sourceUrl")
            val uri = Uri.parse(link)
            val validSource = when (provider) {
                "netshort" -> id.matches(Regex("[0-9]+")) && uri.host == "netshort.com" && (uri.path.orEmpty().startsWith("/episode/") || uri.path.orEmpty().startsWith("/id/episode/"))
                "shortmax" -> id.matches(Regex("[0-9]+")) && uri.host == "www.shorttv.live" && (uri.path.orEmpty().startsWith("/drama/") || uri.path.orEmpty().startsWith("/id/drama/"))
                "flickreels" -> id.matches(Regex("[0-9]+")) && uri.host == "www.flickreels.net" && (uri.path.orEmpty().startsWith("/movie/") || uri.path.orEmpty().startsWith("/playlist/") || uri.path.orEmpty().startsWith("/id/playlist/"))
                else -> false
            }
            if (source != provider || !validSource || title.isBlank() || uri.scheme != "https") null
            else {
                // Only consume an explicit HTTPS playback URL marked available by our backend.
                // A provider page URL is never treated as a stream.
                // Current adapters expose metadata only; no source playback URL has been verified.
                val playback: String? = null
                val cover = item.optString("coverUrl").takeIf { candidate ->
                    val image = Uri.parse(candidate)
                    image.scheme == "https" && image.host in listOf("awscover.netshort.com", "akamai-static.shorttv.live", "shortweb-banner.shorttv.live", "zshipubcf.farsunpteltd.com") && image.userInfo == null
                }
                SourceTitle(provider, id, title, link, playback, cover)
            }
        }.distinctBy { it.key }
        if (titles.isEmpty()) CatalogState.Unavailable else CatalogState.Ready(titles)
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
    Platform("reelshort","ReelShort",false), Platform("shortmax","ShortMax",true),
    Platform("netshort","NetShort",true), Platform("melolo","Melolo",false),
    Platform("freereels","FreeReels",false), Platform("flickreels","FlickReels",true)
)
private enum class AppLanguage { ID, EN }
private fun tr(language: AppLanguage, id: String, en: String) = if (language == AppLanguage.ID) id else en

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Background, surface = Panel)) { CinvoRoot() } }
    }
}

@Composable private fun CinvoRoot() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("cinvo_settings", 0) }
    var language by remember { mutableStateOf(if (preferences.getString("language", "id") == "en") AppLanguage.EN else AppLanguage.ID) }
    var splash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1500); splash = false }
    if (splash) SplashScreen() else CinvoApp(language) {
        language = it
        preferences.edit().putString("language", if (it == AppLanguage.ID) "id" else "en").apply()
    }
}

@Composable private fun SplashScreen() {
    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(activity) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val pulse = rememberInfiniteTransition(label="splash")
    val glow by pulse.animateFloat(initialValue=.7f,targetValue=1f,animationSpec=infiniteRepeatable(tween(900),RepeatMode.Reverse),label="splash-glow")
    val scale = remember { Animatable(.78f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, tween(850)) }
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF302255),Color(0xFF100D1A),Background))),contentAlignment=Alignment.Center) {
        Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.scale(scale.value).alpha(glow)) {
            Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(150.dp).clip(RoundedCornerShape(30.dp)),contentScale=ContentScale.Crop)
            Spacer(Modifier.height(24.dp)); Row { Text("CIN",fontSize=38.sp,fontWeight=FontWeight.Black,letterSpacing=3.sp);Text("VO",fontSize=38.sp,fontWeight=FontWeight.Black,letterSpacing=3.sp,color=Pink) }
            Spacer(Modifier.height(8.dp));Text("STORIES BEYOND LIMITS.",fontSize=10.sp,letterSpacing=2.sp,color=Cyan)
        }
        Text("C I N V O   •   S T O R I E S",modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=45.dp),fontSize=9.sp,color=Muted)
    }
}

@Composable private fun CinvoApp(language:AppLanguage, onLanguage:(AppLanguage)->Unit) {
    var state by remember { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var provider by remember { mutableStateOf(platforms.first { it.id == "netshort" }) }
    var pickerOpen by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(provider, reload) { state = CatalogState.Loading; state = loadProviderCatalog(provider.id) }
    var selected by remember { mutableStateOf<SourceTitle?>(null) }
    var playing by remember { mutableStateOf<SourceTitle?>(null) }
    BackHandler(enabled = playing != null) { playing = null }
    if (playing != null) { NativePlayer(playing!!,language) { playing = null }; return }
    BackHandler(enabled = selected != null) { selected = null }
    if (selected != null) { SeriesScreen(selected!!, language, onBack = { selected = null }, onPlay = { playing = it }); return }
    if (pickerOpen) {
        AlertDialog(onDismissRequest={pickerOpen=false}, title={Text(tr(language,"Pilih platform","Choose platform"))},
            text={ Column { platforms.forEach { platform ->
                TextButton(onClick={provider=platform;query="";pickerOpen=false},enabled=platform.ready,modifier=Modifier.fillMaxWidth()) {
                    Text(platform.display,modifier=Modifier.weight(1f),color=if(platform.ready)Color.White else Muted)
                    if(!platform.ready) Text(tr(language,"Belum tersedia","Not available"),fontSize=10.sp,color=Muted)
                    else if(platform.id==provider.id) Text("✓",color=Cyan)
                }
            } } }, confirmButton={TextButton(onClick={pickerOpen=false}){Text(tr(language,"Tutup","Close"))}})
    }
    val titles = (state as? CatalogState.Ready)?.titles.orEmpty().filter { matchesQuery(query, it.title, it.provider) }
    Surface(Modifier.fillMaxSize(),color=Background) {
        LazyColumn(modifier=Modifier.fillMaxSize().statusBarsPadding(),contentPadding=PaddingValues(bottom=36.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.cinvo_brand),contentDescription="CINVO logo",modifier=Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)),contentScale=ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Column { Row { Text("CIN",fontSize=20.sp,fontWeight=FontWeight.Black);Text("VO",fontSize=20.sp,fontWeight=FontWeight.Black,color=Pink) };Text("STORIES BEYOND LIMITS.",fontSize=8.sp,color=Muted,letterSpacing=.5.sp) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={onLanguage(if(language==AppLanguage.ID)AppLanguage.EN else AppLanguage.ID)},contentPadding=PaddingValues(horizontal=8.dp)) {Text(if(language==AppLanguage.ID)"ID  /  EN" else "EN  /  ID",fontSize=11.sp,color=Cyan,fontWeight=FontWeight.Bold)}
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().padding(horizontal=18.dp).height(198.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF202957),Color(0xFF55235C),Color(0xFF25172E))))) {
                    Box(Modifier.align(Alignment.TopEnd).offset(x=34.dp,y=(-50).dp).size(180.dp).background(Brush.radialGradient(listOf(Pink.copy(alpha=.35f),Color.Transparent))))
                    Column(Modifier.align(Alignment.CenterStart).padding(20.dp)) {
                        Text("✦  CINVO ORIGINAL EXPERIENCE",color=Cyan,fontSize=9.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(10.dp));Text(tr(language,"Satu layar.\nBanyak cerita.","One screen.\nEndless stories."),fontSize=27.sp,lineHeight=31.sp,fontWeight=FontWeight.Black)
                        Spacer(Modifier.height(10.dp));Text(tr(language,"Drama pendek untuk setiap suasana.","Short dramas for every mood."),fontSize=12.sp,color=Color(0xFFDED4E5))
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
                Spacer(Modifier.height(16.dp))
            }
            when (state) {
                CatalogState.Loading -> item { Row(Modifier.padding(22.dp),verticalAlignment=Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Spacer(Modifier.width(12.dp));Text(tr(language,"Memuat katalog...","Loading catalog..."),color=Muted) } }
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

@Composable private fun SourceCard(title:SourceTitle,language:AppLanguage,onOpen:()->Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).clickable(onClick=onOpen)) {
        Box(Modifier.fillMaxWidth().height(210.dp).background(Brush.linearGradient(listOf(Color(0xFF322352),Color(0xFF692E5D))))) {
            if(title.coverUrl != null) AsyncImage(model=title.coverUrl,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xB80D0B13)))))
            Text((platforms.firstOrNull { it.id==title.provider }?.display ?: title.provider).uppercase()+" · SHORT DRAMA",modifier=Modifier.align(Alignment.BottomStart).padding(10.dp),fontSize=8.sp,color=Color.White,letterSpacing=.4.sp,fontWeight=FontWeight.Bold)
        }
        Column(Modifier.padding(11.dp)) { Text(title.title,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Bold,maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis);Spacer(Modifier.height(6.dp));Text(tr(language,"Lihat episode  →","View episodes  →"),fontSize=10.sp,color=Muted) }
    }
}

@Composable private fun SeriesScreen(title: SourceTitle, language: AppLanguage, onBack: () -> Unit, onPlay: (SourceTitle) -> Unit) {
    var state by remember(title.key) { mutableStateOf<DetailState>(DetailState.Loading) }
    var retry by remember { mutableIntStateOf(0) }
    var selectedEpisode by remember(title.key) { mutableStateOf<Episode?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(title.key, retry, language) { state = DetailState.Loading; state = loadDetail(title, language == AppLanguage.ID) }
    LaunchedEffect(selectedEpisode) {
        val ep = selectedEpisode ?: return@LaunchedEffect
        loading = true; failed = false
        val actualSource = (state as? DetailState.Ready)?.value?.source
        val result = if (actualSource != null) loadPlayback(actualSource, ep) else null
        loading = false
        if (result != null) { selectedEpisode = null; onPlay(result) } else { selectedEpisode = null; failed = true }
    }
    Surface(Modifier.fillMaxSize(), color=Background) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding=PaddingValues(bottom=32.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp, vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=onBack) { Text(tr(language,"‹  Kembali","‹  Back"),color=Color.White) }
                    Spacer(Modifier.weight(1f)); Text(title.provider.uppercase(),color=Cyan,fontSize=11.sp,fontWeight=FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp, vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.width(115.dp).height(170.dp).clip(RoundedCornerShape(18.dp)).background(Panel)) {
                        if (title.coverUrl != null) AsyncImage(model=title.coverUrl,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
                    }
                    Column(Modifier.weight(1f)) {
                        Text("CINVO  ·  SHORT DRAMA",color=Pink,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=.8.sp)
                        Spacer(Modifier.height(10.dp)); Text((state as? DetailState.Ready)?.value?.title ?: title.title,fontSize=22.sp,lineHeight=27.sp,fontWeight=FontWeight.Black)
                        Spacer(Modifier.height(12.dp)); Text(if ((state as? DetailState.Ready)?.value?.localized == true) tr(language,"Versi Indonesia dari NetShort","Indonesian version from NetShort") else tr(language,"Episode dan akses mengikuti sumber.","Episodes and access follow the source."),fontSize=12.sp,lineHeight=17.sp,color=Muted)
                    }
                }
                val synopsis=(state as? DetailState.Ready)?.value?.synopsis.orEmpty()
                if(synopsis.isNotBlank()) Text(synopsis,modifier=Modifier.padding(horizontal=20.dp,vertical=10.dp),color=Muted,fontSize=13.sp,lineHeight=20.sp,maxLines=5,overflow=TextOverflow.Ellipsis)
                HorizontalDivider(Modifier.padding(horizontal=20.dp,vertical=16.dp),color=Color.White.copy(alpha=.08f))
                Text(tr(language,"Daftar episode","Episodes"),modifier=Modifier.padding(horizontal=20.dp),fontSize=20.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                if (loading) Row(Modifier.padding(horizontal=20.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp);Spacer(Modifier.width(10.dp));Text(tr(language,"Menyiapkan video…","Preparing video…"),color=Muted,fontSize=12.sp) }
                if (failed) Text(tr(language,"Video belum dapat dimuat. Coba lagi nanti.","Video could not be loaded. Try again later."),color=Pink,fontSize=12.sp,modifier=Modifier.padding(horizontal=20.dp,vertical=6.dp))
            }
            when(val detail=state) {
                DetailState.Loading -> item { CircularProgressIndicator(Modifier.padding(20.dp).size(24.dp),strokeWidth=2.dp) }
                DetailState.Unavailable -> item { Column(Modifier.padding(20.dp)) { Text(tr(language,"Daftar episode belum dapat dimuat.","Episodes could not be loaded."),color=Muted);TextButton(onClick={retry++}){Text(tr(language,"Coba lagi","Try again"))} } }
                is DetailState.Ready -> items(detail.value.episodes, key={it.id+":"+it.number}) { episode ->
                    val canPlay = title.provider == "netshort" && episode.locked == false
                    val status = when { episode.locked == true -> tr(language,"Terkunci oleh sumber","Locked by source"); episode.locked == null -> tr(language,"Status akses belum diketahui","Access status unknown"); canPlay -> tr(language,"Putar episode","Play episode"); else -> tr(language,"Video belum tersedia","Video not available yet") }
                    Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=4.dp).clip(RoundedCornerShape(14.dp)).background(Panel).clickable(enabled=canPlay && !loading) { selectedEpisode=episode }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Purple.copy(alpha=.18f)),contentAlignment=Alignment.Center) { Text(episode.number.toString(),color=Color.White,fontWeight=FontWeight.Bold) }
                        Spacer(Modifier.width(14.dp));Column(Modifier.weight(1f)) { Text("Episode ${episode.number}",fontWeight=FontWeight.Bold,fontSize=14.sp);Spacer(Modifier.height(3.dp));Text(status,color=if(canPlay) Cyan else Muted,fontSize=11.sp) }
                        Text(if(episode.locked==true) "🔒" else if(canPlay) "▶" else "—",color=if(canPlay) Cyan else Muted)
                    }
                }
            }
        }
    }
}

@Composable private fun NativePlayer(title:SourceTitle,language:AppLanguage,onBack:()->Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var error by remember(title.key) { mutableStateOf(false) }
    var playing by remember(title.key) { mutableStateOf(false) }
    var advanced by remember(title.key) { mutableStateOf(false) }
    var subtitleSelected by remember(title.key) { mutableStateOf(false) }
    val player=remember(title.key) { ExoPlayer.Builder(context).build().apply {
        addListener(object:Player.Listener {
            override fun onPlayerError(playbackError:PlaybackException) { error=true }
            override fun onIsPlayingChanged(isPlaying:Boolean) { playing=isPlaying }
            override fun onTracksChanged(tracks: Tracks) {
                android.util.Log.i("CinvoSubtitle", "Text tracks: " + tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.joinToString { group -> (0 until group.length).joinToString { i -> "${group.getTrackFormat(i).language}:${group.isTrackSelected(i)}" } })
                subtitleSelected = tracks.groups.any { group -> group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { i -> group.isTrackSelected(i) && group.getTrackFormat(i).language?.lowercase()?.startsWith("id") == true } }
            }
        })
        android.util.Log.i("CinvoSubtitle", "Available subtitle tracks: ${title.subtitles.size}; Indonesian: ${title.subtitles.any { it.language.startsWith("id") }}")
        val subtitleItems = title.subtitles.map { sub ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url)).setMimeType(MimeTypes.TEXT_VTT).setLanguage(sub.language).setLabel(if (sub.language.startsWith("id")) "Bahasa Indonesia" else sub.language).setSelectionFlags(if (sub.language.startsWith("id")) C.SELECTION_FLAG_DEFAULT else 0).build()
        }
        if (language == AppLanguage.ID && title.subtitles.any { it.language.lowercase().startsWith("id") }) {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setPreferredTextLanguage("id").build()
        }
        setMediaItem(MediaItem.Builder().setUri(title.playbackUrl!!).setSubtitleConfigurations(subtitleItems).build());prepare();playWhenReady=true
    } }
    LaunchedEffect(playing) { if(playing) { delay(1500); advanced = player.currentPosition > 500 } }
    DisposableEffect(player,lifecycle) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer);player.release() }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().background(Background)) {
        TextButton(onClick=onBack) {Text(tr(language,"‹  Kembali","‹  Back"),color=Color.White)}
        Text(title.title,modifier=Modifier.padding(horizontal=18.dp,vertical=8.dp),fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White)
        AndroidView(factory={PlayerView(it).apply { this.player=player }},modifier=Modifier.fillMaxWidth().weight(1f))
        if(playing && advanced) Text(tr(language,"Memutar","Playing"),color=Cyan,fontSize=11.sp,modifier=Modifier.padding(horizontal=18.dp))
        if (language == AppLanguage.ID) Text(if (subtitleSelected) "Subtitle Bahasa Indonesia aktif" else if (title.subtitles.any { it.language.lowercase().startsWith("id") }) "Subtitle Indonesia tersedia; periksa pengaturan CC" else "Subtitle Indonesia tidak tersedia dari sumber", color=Muted,fontSize=11.sp,modifier=Modifier.padding(horizontal=18.dp,vertical=5.dp))
        if(error) Text(tr(language,"Video tidak dapat diputar. Coba lagi nanti.","This video cannot be played. Try again later."),color=Pink,modifier=Modifier.padding(18.dp))
    }
}
