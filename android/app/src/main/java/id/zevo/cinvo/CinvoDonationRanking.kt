package id.zevo.cinvo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.util.Locale

private data class RankingEntry(val name:String,val total:Long)
private data class RankingData(val month:String,val entries:List<RankingEntry>)
private suspend fun loadDonationRanking():RankingData = withContext(Dispatchers.IO) {
    val c=(URL("https://cinvo.zevo.biz.id/api/donasi/peringkat").openConnection() as HttpURLConnection).apply {
        requestMethod="GET";connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false
        setRequestProperty("Accept","application/json")
    }
    try {
        check(c.responseCode==200)
        val body=c.inputStream.use { input -> val out=ByteArrayOutputStream();val buf=ByteArray(4096);while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=65536);out.write(buf,0,n)};out.toString("UTF-8") }
        val result=JSONObject(body);val month=result.getString("month")
        require(month.matches(Regex("[0-9]{4}-(0[1-9]|1[0-2])")) && result.getString("timezone")=="Asia/Jakarta")
        val array=result.getJSONArray("entries");require(array.length()<=50)
        val entries=(0 until array.length()).map { index ->
            val item=array.getJSONObject(index);val name=item.getString("name");val total=item.getLong("total")
            require(name.isNotBlank() && name.length<=120 && total>0)
            RankingEntry(name,total)
        }
        RankingData(month,entries)
    } finally {c.disconnect()}
}

/** Draft read-only ranking; donation and consent remain in the existing donation flow. */
@Composable internal fun CinvoDonationRanking(indonesian:Boolean,onBack:()->Unit,onDonate:()->Unit) {
    fun t(id:String,en:String)=if(indonesian)id else en
    var data by remember { mutableStateOf<RankingData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(refresh) {
        loading=true;error=false
        try{data=loadDonationRanking()}catch(c:CancellationException){throw c}catch(_:Exception){data=null;error=true}finally{loading=false}
    }
    Surface(Modifier.fillMaxSize().testTag("donation-ranking"),color=Color(0xFF0D0B16)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(),contentPadding=PaddingValues(horizontal=20.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                TextButton(onClick=onBack){Text(t("‹ Kembali","‹ Back"),color=Color(0xFFD5BAFF))}
                Text(t("Ranking Donasi","Donation ranking"),fontSize=25.sp,fontWeight=FontWeight.Black,color=Color.White)
                Spacer(Modifier.height(4.dp));Text((data?.month ?: "—")+" · WIB",fontSize=12.sp,color=Color(0xFFB8AEC7))
            }
            item {
                Text(t("Hanya donasi terverifikasi dengan persetujuan tampil publik dan waktu pembayaran yang dapat dipastikan yang masuk ranking bulanan.","Only verified donations with public consent and a confirmed payment time appear in the monthly ranking."),color=Color(0xFFB8AEC7),fontSize=12.sp,lineHeight=18.sp)
            }
            if(loading)item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(error)item {Column {Text(t("Ranking belum tersedia.","Ranking is unavailable."),color=Color.White);TextButton(onClick={refresh++}){Text(t("Coba lagi","Retry"))}}}
            val entries=data?.entries.orEmpty()
            if(!loading&&!error&&entries.isEmpty())item {Text(t("Belum ada donasi yang tampil di bulan ini.","No donations are displayed for this month yet."),color=Color.White)}
            itemsIndexed(entries) { index,entry ->
                Row(Modifier.fillMaxWidth().background(Color(0xFF1C182A),RoundedCornerShape(16.dp)).padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("${index+1}",fontWeight=FontWeight.Bold,color=Color(0xFFFFD589))
                    Text(entry.name,modifier=Modifier.weight(1f),color=Color.White,fontWeight=FontWeight.SemiBold)
                    Text("Rp"+NumberFormat.getNumberInstance(Locale("id","ID")).format(entry.total),color=Color(0xFFD5BAFF),fontWeight=FontWeight.Bold)
                }
            }
            item {Button(onClick=onDonate,modifier=Modifier.fillMaxWidth().testTag("ranking-donate")){Text(t("Dukung CINVO","Support CINVO"))}}
        }
    }
}
