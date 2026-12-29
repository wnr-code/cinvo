package id.zevo.cinvo

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
private data class SourceTitle(val provider: String, val sourceId: String, val title: String, val sourceUrl: String) {
    val key: String get() = "$provider:$sourceId"
}
private sealed interface CatalogState {
    data object Loading : CatalogState
    data class Ready(val titles: List<SourceTitle>) : CatalogState
    data object Unavailable : CatalogState
}
private suspend fun loadNetshortCatalog(): CatalogState = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL("https://cinvo.zevo.biz.id/api/v1/providers/netshort/catalog").openConnection() as HttpURLConnection).apply {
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
        if (json.optString("provider") != "netshort") return@withContext CatalogState.Unavailable
        val records = json.getJSONArray("items")
        val titles = (0 until minOf(records.length(), 100)).mapNotNull { index ->
            val item = records.getJSONObject(index)
            val provider = item.optString("provider"); val id = item.optString("originalId")
            val title = item.optString("title"); val link = item.optString("sourceUrl")
            val uri = Uri.parse(link)
            if (provider != "netshort" || !id.matches(Regex("[0-9]+")) || title.isBlank() || uri.scheme != "https" || uri.host != "netshort.com" || !uri.path.orEmpty().startsWith("/episode/")) null
            else SourceTitle(provider, id, title, link)
        }.distinctBy { it.key }
        if (titles.isEmpty()) CatalogState.Unavailable else CatalogState.Ready(titles)
    } catch (_: Exception) { CatalogState.Unavailable } finally { connection?.disconnect() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Background, surface = Panel)) { CinvoApp() } }
    }
}

@Composable private fun CinvoApp() {
    var state by remember { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(reload) { state = CatalogState.Loading; state = loadNetshortCatalog() }
    val context = LocalContext.current
    fun openSource(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_: ActivityNotFoundException) { Toast.makeText(context, "Tidak ada browser untuk membuka sumber.", Toast.LENGTH_LONG).show() }
    }
    val titles = (state as? CatalogState.Ready)?.titles.orEmpty().filter { matchesQuery(query, it.title, it.provider) }
    Surface(Modifier.fillMaxSize(), color = Background) {
        LazyColumn(modifier = Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 36.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp), verticalAlignment=Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.cinvo_brand), contentDescription="Logo CINVO", modifier=Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), contentScale=ContentScale.Crop)
                    Spacer(Modifier.width(10.dp))
                    Column { Row { Text("CIN",fontSize=21.sp,fontWeight=FontWeight.Black); Text("VO",fontSize=21.sp,fontWeight=FontWeight.Black,color=Pink) }; Text("STORIES BEYOND LIMITS.",fontSize=8.sp,color=Muted,letterSpacing=.7.sp) }
                    Spacer(Modifier.weight(1f)); Text("SHORT DRAMA",color=Cyan,fontSize=10.sp,fontWeight=FontWeight.Bold)
                }
                Column(Modifier.fillMaxWidth().padding(horizontal=18.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF20234A),Color(0xFF46205A),Color(0xFF1D1729)))).padding(22.dp)) {
                    Text("✦  STORIES BEYOND LIMITS",color=Cyan,fontSize=10.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.height(12.dp));Text("Cerita pendek.\nRasa yang panjang.",fontSize=30.sp,lineHeight=35.sp,fontWeight=FontWeight.Black)
                    Spacer(Modifier.height(10.dp));Text("Temukan short drama dari sumber aslinya.",fontSize=13.sp,color=Color(0xFFDFD7E7))
                    Spacer(Modifier.height(14.dp));Text("KATALOG LANGSUNG  ·  NETSHORT",fontSize=9.sp,color=Cyan,letterSpacing=.8.sp,fontWeight=FontWeight.Bold)
                }
                Spacer(Modifier.height(22.dp))
                Text("SHORT DRAMA",Modifier.padding(horizontal=20.dp),color=Pink,fontSize=10.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp),singleLine=true,placeholder={Text("Cari judul...",color=Muted)},shape=RoundedCornerShape(16.dp),colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Panel,focusedContainerColor=Panel,unfocusedBorderColor=Color.Transparent,focusedBorderColor=Purple))
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp),verticalAlignment=Alignment.CenterVertically) { Text("Jelajahi cerita",fontSize=22.sp,fontWeight=FontWeight.Black);Spacer(Modifier.weight(1f));if(state is CatalogState.Ready)Text("${titles.size} judul",color=Muted,fontSize=11.sp) }
                Spacer(Modifier.height(12.dp))
            }
            when (state) {
                CatalogState.Loading -> item { Row(Modifier.padding(22.dp),verticalAlignment=Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Spacer(Modifier.width(12.dp));Text("Memuat katalog NetShort...",color=Muted) } }
                CatalogState.Unavailable -> item { Column(Modifier.padding(20.dp)) { Text("Katalog NetShort belum dapat dimuat.",color=Color.White);Spacer(Modifier.height(6.dp));Text("Coba lagi nanti. Kami tidak menggantinya dengan judul contoh.",color=Muted,fontSize=12.sp);TextButton(onClick={reload++}){Text("Coba lagi",color=Cyan)}; OutlinedButton(onClick={openSource("https://netshort.com/")}) { Text("Buka NetShort di browser") } } }
                is CatalogState.Ready -> {
                    if (titles.isEmpty()) item { Text("Tidak ada judul yang cocok.",color=Muted,modifier=Modifier.padding(20.dp)) }
                    items(titles,key={it.key}) { title -> SourceCard(title) { openSource(title.sourceUrl) } }
                }
            }
            item { Spacer(Modifier.height(14.dp));Text("Saat ini judul dibuka di situs resmi NetShort melalui browser. Ketersediaan episode, bahasa, dan akses mengikuti penyedia. Pemutar CINVO dan premium belum tersedia.",color=Muted,fontSize=11.sp,lineHeight=17.sp,modifier=Modifier.padding(horizontal=20.dp)) }
        }
    }
}
@Composable private fun SourceCard(title:SourceTitle,onOpen:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=5.dp).clip(RoundedCornerShape(18.dp)).background(Panel).clickable(onClick=onOpen).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(width=60.dp,height=72.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Purple.copy(alpha=.8f),Pink.copy(alpha=.55f)))),contentAlignment=Alignment.Center) { Text("▶",color=Color.White,fontSize=22.sp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Text("NETSHORT · SHORT DRAMA",fontSize=9.sp,color=Cyan,letterSpacing=.5.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(6.dp));Text(title.title,fontSize=15.sp,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis);Spacer(Modifier.height(5.dp));Text("Buka situs sumber ↗",fontSize=11.sp,color=Muted) }
    }
}
