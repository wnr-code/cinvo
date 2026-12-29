package id.zevo.cinvo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
private data class Title(val id: Int, val name: String, val country: String, val genre: String, val description: String, val color: Long)
private val sampleCatalog = listOf(
    Title(1,"After the Rain","Korea","Romansa","Dua orang asing bertemu ketika kota mulai tenang. Ini hanya contoh katalog fiktif.",0xFF493753),
    Title(2,"Moonlit Promise","China","Fantasi","Sebuah janji lama menemukan jalannya kembali. Ini hanya contoh katalog fiktif.",0xFF534163),
    Title(3,"Tokyo in Spring","Jepang","Romansa","Cerita kesempatan kedua di kota yang tak pernah diam. Ini hanya contoh katalog fiktif.",0xFF774356),
    Title(4,"The Last Letter","Thailand","Misteri","Satu surat mengubah segalanya. Ini hanya contoh katalog fiktif.",0xFF38515B),
    Title(5,"Beyond Tomorrow","Korea","Drama","Perjalanan kecil menuju hari yang baru. Ini hanya contoh katalog fiktif.",0xFF614D55)
)
private const val SAMPLE_VIDEO = "https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4"


private suspend fun loadCatalog(): List<Title>? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        val url = URL("https://cinvo.zevo.biz.id/api/v1/catalog")
        connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            instanceFollowRedirects = false
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode != 200) return@withContext null
        val payload = connection.inputStream.bufferedReader().use { it.readText() }
        if (payload.length > 100_000) return@withContext null
        val items = JSONObject(payload).getJSONArray("items")
        val result = (0 until minOf(items.length(), 100)).map { i ->
            val item = items.getJSONObject(i)
            Title(item.getInt("id"), item.getString("title"), item.getString("country"), item.getString("genre"), item.getString("description"), 0xFF493753 + (i % 5) * 0x00090405)
        }
        result.ifEmpty { null }
    } catch (_: java.io.IOException) { null }
      catch (_: org.json.JSONException) { null }
    finally { connection?.disconnect() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Background, surface = Panel)) { CinvoApp() } }
    }
}

@Composable private fun CinvoApp() {
    var selected by remember { mutableStateOf<Title?>(null) }
    var player by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("Semua") }
    var catalog by remember { mutableStateOf(sampleCatalog) }
    var serverConnected by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val loaded = loadCatalog()
        if (loaded != null) { catalog = loaded; serverConnected = true }
    }
    BackHandler(enabled = player || selected != null) { if (player) player = false else selected = null }
    Surface(color = Background, modifier = Modifier.fillMaxSize()) {
        when {
            player -> PlayerScreen { player = false }
            selected != null -> DetailScreen(selected!!) { play -> if (play) player = true else selected = null }
            else -> HomeScreen(query, { query = it }, country, { country = it }, catalog, serverConnected) { selected = it }
        }
    }
}

@Composable private fun HomeScreen(query:String, onQuery:(String)->Unit, country:String, onCountry:(String)->Unit, catalog:List<Title>, serverConnected:Boolean, onSelect:(Title)->Unit) {
    val transition = rememberInfiniteTransition(label = "cinematic-glow")
    val glow by transition.animateFloat(initialValue = .45f, targetValue = .9f, animationSpec = infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val filtered = catalog.filter { (country == "Semua" || it.country == country) && matchesQuery(query, it.name, it.genre, it.country) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.cinvo_brand), contentDescription = "Logo CINVO", modifier = Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(10.dp))
            Column { Row { Text("CIN", fontSize = 21.sp, fontWeight = FontWeight.Black); Text("VO", fontSize = 21.sp, fontWeight = FontWeight.Black, color = Pink) }; Text("STORIES BEYOND LIMITS.", fontSize = 8.sp, color = Muted, letterSpacing = .7.sp) }
            Spacer(Modifier.weight(1f))
            Text(if (serverConnected) "● ONLINE" else "○ LOKAL", color = if (serverConnected) Cyan else Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(260.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF242043), Color(0xFF40235A), Color(0xFF171620))))) {
            Box(Modifier.align(Alignment.TopEnd).offset(x = 55.dp, y = (-35).dp).size(225.dp).alpha(glow).background(Brush.radialGradient(listOf(Pink.copy(alpha=.5f), Purple.copy(alpha=.2f), Color.Transparent)), CircleShape))
            Image(painterResource(R.drawable.cinvo_brand), contentDescription = null, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).size(130.dp).clip(RoundedCornerShape(20.dp)).alpha(.6f), contentScale = ContentScale.Crop)
            Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
                Text("✦  YOUR NEXT STORY AWAITS", color = Cyan, fontSize = 9.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp)); Text("Cerita besar.\nDalam genggaman.", fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(8.dp)); Text("Drama, film, dan serial dalam satu ruang.", color = Color(0xFFD2C8D8), fontSize = 12.sp)
                Spacer(Modifier.height(15.dp))
                Button(onClick = { onSelect(catalog.first()) }, colors = ButtonDefaults.buttonColors(containerColor = Pink, contentColor = Color.White), shape = RoundedCornerShape(12.dp)) { Text("▶   Jelajahi cerita", fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("TEMUKAN DUNIAMU", Modifier.padding(horizontal = 20.dp), color = Pink, fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(9.dp))
        OutlinedTextField(value=query, onValueChange=onQuery, modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp), singleLine=true, placeholder={ Text("Cari judul, negara, atau genre...", color=Muted, fontSize=13.sp) }, leadingIcon={ Text("⌕", color=Cyan, fontSize=25.sp) }, shape=RoundedCornerShape(16.dp), colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Panel, focusedContainerColor=Panel, unfocusedBorderColor=Color.Transparent, focusedBorderColor=Purple))
        Spacer(Modifier.height(14.dp))
        LazyRow(contentPadding=PaddingValues(horizontal=18.dp), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items(listOf("Semua", "Korea", "China", "Jepang", "Thailand")) { item ->
                FilterChip(selected=country == item, onClick={ onCountry(item) }, label={ Text(item, fontSize=12.sp) }, shape=RoundedCornerShape(50), colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Purple, selectedLabelColor=Color.White, containerColor=Panel, labelColor=Muted))
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp), verticalAlignment=Alignment.Bottom) { Column { Text("PILIHAN UNTUKMU", color=Pink, fontSize=9.sp, letterSpacing=1.sp, fontWeight=FontWeight.Bold); Spacer(Modifier.height(5.dp));Text("Jelajahi cerita", fontSize=22.sp, fontWeight=FontWeight.Black) }; Spacer(Modifier.weight(1f)); Text("${filtered.size} contoh", color=Muted, fontSize=11.sp) }
        Spacer(Modifier.height(14.dp))
        AnimatedVisibility(visible = filtered.isEmpty()) { Text("Tidak ada judul yang cocok.", color=Muted, modifier=Modifier.padding(20.dp)) }
        LazyRow(contentPadding=PaddingValues(horizontal=18.dp), horizontalArrangement=Arrangement.spacedBy(12.dp)) { items(filtered, key={it.id}) { item -> MovieCard(item) { onSelect(item) } } }
        Spacer(Modifier.height(22.dp))
        Text("Judul dan gambar di aplikasi ini masih contoh fiktif. Konten nyata akan hadir setelah tersedia sumber berizin.", color=Muted, fontSize=11.sp, lineHeight=17.sp, modifier=Modifier.padding(horizontal=20.dp))
        Spacer(Modifier.height(35.dp))
    }
}
@Composable private fun MovieCard(item:Title, onClick:()->Unit) {
    Column(Modifier.width(150.dp).clickable(onClick=onClick)) {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(Color(item.color), Color(0xFF17131F))))) {
            Text("✦", color=Color.White.copy(alpha=.3f), fontSize=45.sp, modifier=Modifier.align(Alignment.TopEnd).padding(14.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) { Text("CINVO · CONTOH", color=Cyan, fontSize=8.sp, letterSpacing=1.sp); Spacer(Modifier.height(5.dp)); Text(item.name, fontSize=22.sp, lineHeight=24.sp, fontWeight=FontWeight.Black, maxLines=2, overflow=TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.height(9.dp)); Text(item.name, fontSize=13.sp, fontWeight=FontWeight.Bold, maxLines=1, overflow=TextOverflow.Ellipsis); Text("${item.country} · ${item.genre}", fontSize=11.sp, color=Muted)
    }
}
@Composable private fun DetailScreen(title:Title, onAction:(Boolean)->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp)) {
        TextButton(onClick={onAction(false)}) { Text("‹  Kembali", color=Color.White) }
        Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(title.color), Color(0xFF16121E))))) {
            Text("✦", color=Pink.copy(alpha=.55f), fontSize=110.sp, modifier=Modifier.align(Alignment.Center))
            Text("CINVO  /  KATALOG CONTOH", color=Cyan, fontSize=10.sp, fontWeight=FontWeight.Bold, modifier=Modifier.align(Alignment.BottomStart).padding(18.dp))
        }
        Spacer(Modifier.height(22.dp)); Text(title.name,fontSize=31.sp,lineHeight=36.sp,fontWeight=FontWeight.Black)
        Spacer(Modifier.height(8.dp));Text("${title.country}  ·  ${title.genre}  ·  Fiktif",color=Muted,fontSize=12.sp)
        Spacer(Modifier.height(18.dp));Text(title.description,color=Color.LightGray,lineHeight=23.sp)
        Spacer(Modifier.height(24.dp));Button(onClick={onAction(true)},colors=ButtonDefaults.buttonColors(containerColor=Pink),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth().height(50.dp)){Text("▶  Putar video contoh",fontWeight=FontWeight.Bold)}
        Spacer(Modifier.height(18.dp));Text("EPISODE",fontSize=11.sp,color=Cyan,fontWeight=FontWeight.Bold,letterSpacing=1.sp)
        Spacer(Modifier.height(9.dp));Text("Video demonstrasi ini bukan episode drama. Konten sebenarnya memerlukan sumber berizin.",fontSize=12.sp,color=Muted,lineHeight=19.sp)
    }
}
@Composable private fun PlayerScreen(onBack:()->Unit) {
    val context=LocalContext.current
    val exo=remember { ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(SAMPLE_VIDEO));prepare();playWhenReady=true } }
    DisposableEffect(exo){onDispose{exo.release()}}
    Column(Modifier.fillMaxSize().statusBarsPadding()) { TextButton(onClick=onBack){Text("‹  Kembali ke detail",color=Color.White)};Text("Video contoh · Bukan episode drama",modifier=Modifier.padding(16.dp),color=Muted,fontSize=12.sp);AndroidView(factory={ PlayerView(it).apply { player=exo } },modifier=Modifier.fillMaxWidth().weight(1f));Spacer(Modifier.height(24.dp)) }
}
