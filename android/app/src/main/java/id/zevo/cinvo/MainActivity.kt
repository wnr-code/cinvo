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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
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
private data class SourceTitle(val provider: String, val sourceId: String, val title: String, val sourceUrl: String, val playbackUrl: String?, val coverUrl: String?) {
    val key: String get() = "$provider:$sourceId"
}
private sealed interface CatalogState {
    data object Loading : CatalogState
    data class Ready(val titles: List<SourceTitle>) : CatalogState
    data object Unavailable : CatalogState
}
private suspend fun loadProviderCatalog(provider: String): CatalogState = withContext(Dispatchers.IO) {
    val route = when(provider) { "netshort" -> "netshort"; "internet_archive" -> "internet-archive"; else -> return@withContext CatalogState.Unavailable }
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
        val titles = (0 until minOf(records.length(), 100)).mapNotNull { index ->
            val item = records.getJSONObject(index)
            val source = item.optString("provider"); val id = item.optString("originalId")
            val title = item.optString("title"); val link = item.optString("sourceUrl")
            val uri = Uri.parse(link)
            val validSource = when (provider) {
                "netshort" -> id.matches(Regex("[0-9]+")) && uri.host == "netshort.com" && uri.path.orEmpty().startsWith("/episode/")
                "internet_archive" -> id.matches(Regex("[A-Za-z0-9_-]+")) && uri.host == "archive.org" && uri.path.orEmpty().startsWith("/details/")
                else -> false
            }
            if (source != provider || !validSource || title.isBlank() || uri.scheme != "https") null
            else {
                // Only consume an explicit HTTPS playback URL marked available by our backend.
                // A provider page URL is never treated as a stream.
                val playback = item.optString("playbackUrl").takeIf { item.optBoolean("playbackAvailable", false) && isSafePlaybackUrl(it) && provider == "internet_archive" && Uri.parse(it).host == "archive.org" }
                val cover = item.optString("coverUrl").takeIf { candidate ->
                    val image = Uri.parse(candidate)
                    image.scheme == "https" && image.host in listOf("awscover.netshort.com", "archive.org") && image.userInfo == null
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
    var films by remember { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(reload) { state = CatalogState.Loading; state = loadProviderCatalog("netshort") }
    LaunchedEffect(reload) { films = CatalogState.Loading; films = loadProviderCatalog("internet_archive") }
    var selected by remember { mutableStateOf<SourceTitle?>(null) }
    var playing by remember { mutableStateOf<SourceTitle?>(null) }
    BackHandler(enabled = playing != null) { playing = null }
    if (playing != null) { NativePlayer(playing!!,language) { playing = null }; return }
    selected?.let { item ->
        AlertDialog(onDismissRequest={selected=null}, title={Text(item.title)},
            text={Text(if(item.playbackUrl == null) tr(language,"Pemutaran di CINVO belum tersedia untuk judul ini.","Playback in CINVO is not available for this title yet.") else if(item.provider=="internet_archive") tr(language,"Film bisu China (1934). Sumber: Internet Archive.","Chinese silent film (1934). Source: Internet Archive.") else tr(language,"Putar episode di CINVO.","Play this episode in CINVO."))},
            confirmButton={ if(item.playbackUrl != null) TextButton(onClick={selected=null;playing=item}){Text(tr(language,"Putar","Play"))} },
            dismissButton={TextButton(onClick={selected=null}){Text(tr(language,"Tutup","Close"))}})
    }
    val titles = (state as? CatalogState.Ready)?.titles.orEmpty().filter { matchesQuery(query, it.title, it.provider) }
    val filmTitles = (films as? CatalogState.Ready)?.titles.orEmpty().filter { matchesQuery(query, it.title, "film", "China") }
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
                    Spacer(Modifier.weight(1f));Text(if(state is CatalogState.Ready) "NETSHORT · ${titles.size}" else "NETSHORT",color=Cyan,fontSize=10.sp,fontWeight=FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp),singleLine=true,placeholder={Text(tr(language,"Cari judul...","Search titles..."),color=Muted,fontSize=13.sp)},leadingIcon={Text("⌕",color=Cyan,fontSize=22.sp)},shape=RoundedCornerShape(14.dp),colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Panel,focusedContainerColor=Panel,unfocusedBorderColor=Color.Transparent,focusedBorderColor=Purple))
                Spacer(Modifier.height(16.dp))
            }
            if (filmTitles.isNotEmpty()) {
                item { Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(tr(language,"FILM CHINA · BISA DIPUTAR","CHINESE FILM · PLAYABLE"),color=Cyan,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=.6.sp)
                } }
                items(filmTitles,key={it.key}) { title ->
                    Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) { SourceCard(title,language) { selected=title } }
                        Spacer(Modifier.weight(1f))
                    }
                }
                item { Spacer(Modifier.height(12.dp));Text(tr(language,"DRAMA PENDEK · NETSHORT","SHORT DRAMAS · NETSHORT"),Modifier.padding(horizontal=20.dp,vertical=8.dp),color=Cyan,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=.6.sp) }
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
            item { Spacer(Modifier.height(16.dp));Text(tr(language,"Sumber dipisahkan: NetShort dan Internet Archive. The Goddess (1934), Wu Yonggang; item Internet Archive ditandai CC0 oleh pengunggah. Film bisu; bahasa antarmuka tidak mengubah bahasa video. Premium belum tersedia.","Sources are kept separate: NetShort and Internet Archive. The Goddess (1934), Wu Yonggang; Internet Archive item marked CC0 by its uploader. Silent film; interface language does not change video language. Premium is not available yet."),color=Muted,fontSize=11.sp,lineHeight=17.sp,modifier=Modifier.padding(horizontal=20.dp)) }
        }
    }
}

@Composable private fun SourceCard(title:SourceTitle,language:AppLanguage,onOpen:()->Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).clickable(onClick=onOpen)) {
        Box(Modifier.fillMaxWidth().height(210.dp).background(Brush.linearGradient(listOf(Color(0xFF322352),Color(0xFF692E5D))))) {
            if(title.coverUrl != null) AsyncImage(model=title.coverUrl,contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xB80D0B13)))))
            Text(if(title.provider=="internet_archive") "INTERNET ARCHIVE · FILM" else "NETSHORT · SHORT DRAMA",modifier=Modifier.align(Alignment.BottomStart).padding(10.dp),fontSize=8.sp,color=Color.White,letterSpacing=.4.sp,fontWeight=FontWeight.Bold)
        }
        Column(Modifier.padding(11.dp)) { Text(title.title,fontSize=13.sp,lineHeight=17.sp,fontWeight=FontWeight.Bold,maxLines=2,minLines=2,overflow=TextOverflow.Ellipsis);Spacer(Modifier.height(6.dp));Text(if(title.playbackUrl!=null)tr(language,"Siap diputar","Ready to play") else tr(language,"Belum tersedia","Not available yet"),fontSize=10.sp,color=Muted) }
    }
}

@Composable private fun NativePlayer(title:SourceTitle,language:AppLanguage,onBack:()->Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var error by remember(title.key) { mutableStateOf(false) }
    var playing by remember(title.key) { mutableStateOf(false) }
    var advanced by remember(title.key) { mutableStateOf(false) }
    val player=remember(title.key) { ExoPlayer.Builder(context).build().apply {
        addListener(object:Player.Listener {
            override fun onPlayerError(playbackError:PlaybackException) { error=true }
            override fun onIsPlayingChanged(isPlaying:Boolean) { playing=isPlaying }
        })
        setMediaItem(MediaItem.fromUri(title.playbackUrl!!));prepare();playWhenReady=true
    } }
    LaunchedEffect(playing) { if(playing) { delay(1500); advanced = player.currentPosition > 500 } }
    DisposableEffect(player,lifecycle) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer);player.release() }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().background(Background)) {
        TextButton(onClick=onBack) {Text(tr(language,"‹  Kembali","‹  Back"),color=Color.White)}
        Text(title.title,modifier=Modifier.padding(horizontal=18.dp,vertical=8.dp),fontSize=18.sp,fontWeight=FontWeight.Bold)
        AndroidView(factory={PlayerView(it).apply { this.player=player }},modifier=Modifier.fillMaxWidth().weight(1f))
        if(playing && advanced) Text(tr(language,"Memutar","Playing"),color=Cyan,fontSize=11.sp,modifier=Modifier.padding(horizontal=18.dp))
        if(error) Text(tr(language,"Video tidak dapat diputar. Coba lagi nanti.","This video cannot be played. Try again later."),color=Pink,modifier=Modifier.padding(18.dp))
    }
}
