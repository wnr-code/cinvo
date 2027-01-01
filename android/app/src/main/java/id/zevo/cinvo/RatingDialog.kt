package id.zevo.cinvo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class RatingOption(val id:String,val idText:String,val enText:String)
private val ratingOptions=listOf(
    RatingOption("easy","Mudah digunakan","Easy to use"),RatingOption("design","Tampilan menarik","Appealing design"),
    RatingOption("selection","Banyak cerita","Many stories"),RatingOption("smooth","Pemutaran lancar","Smooth playback"),
    RatingOption("slow","Aplikasi lambat","App is slow"),RatingOption("playback","Video sulit diputar","Playback problems"),
    RatingOption("subtitle","Masalah subtitle","Subtitle problems"),RatingOption("missing","Konten belum tersedia","Content unavailable")
)
private data class MyRating(val stars:Int,val choices:Set<String>)
private class RatingError(val status:Int):Exception()
private object RatingApi {
    suspend fun call(method:String,token:String,body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO) {
        val c=(URL("https://cinvo.zevo.biz.id/api/v1/ratings/me").openConnection() as HttpURLConnection).apply {
            requestMethod=method;connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false
            setRequestProperty("Authorization","Bearer $token");setRequestProperty("Accept","application/json")
        }
        try {
            if(body!=null) {val bytes=body.toString().toByteArray(Charsets.UTF_8);c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.size);c.outputStream.use {it.write(bytes)}}
            val code=c.responseCode;if(code !in 200..299)throw RatingError(code)
            val text=c.inputStream.use { input ->val out=java.io.ByteArrayOutputStream();val buf=ByteArray(1024);while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8192);out.write(buf,0,n)};out.toString("UTF-8") }
            JSONObject(text)
        } finally {c.disconnect()}
    }
    suspend fun load(token:String):MyRating? {val o=call("GET",token).optJSONObject("rating") ?: return null;val list=o.optJSONArray("choices")?:JSONArray();return MyRating(o.getInt("stars"),(0 until list.length()).map{list.getString(it)}.toSet())}
    suspend fun save(token:String,stars:Int,choices:Set<String>) {call("PUT",token,JSONObject().put("stars",stars).put("choices",JSONArray(choices.sorted())))}
}

@Composable internal fun RatingDialog(indonesian:Boolean,account:CinvoAccount,onLogin:()->Unit,onClose:()->Unit) {
    val scope=rememberCoroutineScope();val token=account.sessionToken
    var stars by remember { mutableIntStateOf(0) };var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) };var status by remember { mutableStateOf("") };var confirmDelete by remember { mutableStateOf(false) }
    fun text(id:String,en:String)=if(indonesian)id else en
    fun fail(e:Exception){status=if(e is RatingError && e.status==429)text("Tunggu beberapa detik sebelum mengubah rating lagi.","Please wait a few seconds before updating your rating.") else if(e is RatingError && e.status==401)text("Sesi berakhir. Masuk kembali untuk melanjutkan.","Session expired. Sign in again to continue.") else text("Belum dapat menyimpan. Periksa koneksi dan coba lagi.","Could not save. Check your connection and retry.")}
    LaunchedEffect(token) {
        if(token!=null){busy=true;status="";try{val saved=RatingApi.load(token);stars=saved?.stars?:0;selected=saved?.choices?:emptySet()}catch(c:CancellationException){throw c}catch(e:Exception){fail(e)}finally{busy=false}}
    }
    if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text(text("Hapus rating?","Delete rating?"))},text={Text(text("Bintang dan pilihan pengalaman akan dihapus.","Your stars and experiences will be deleted."))},confirmButton={TextButton(onClick={confirmDelete=false;val t=token?:return@TextButton;busy=true;scope.launch {try{RatingApi.call("DELETE",t);stars=0;selected=emptySet();status=text("Rating berhasil dihapus.","Rating deleted.")}catch(c:CancellationException){throw c}catch(e:Exception){fail(e)}finally{busy=false}}}){Text(text("Hapus","Delete"))}},dismissButton={TextButton(onClick={confirmDelete=false}){Text(text("Batal","Cancel"))}})
    Dialog(onDismissRequest={if(!busy)onClose()},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Column(Modifier.fillMaxWidth(.92f).heightIn(max=650.dp).background(Color(0xFF171225),RoundedCornerShape(28.dp)).border(1.dp,Color(0xFF493656),RoundedCornerShape(28.dp)).verticalScroll(rememberScrollState()).padding(22.dp).testTag("rating-dialog")) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text("✦  CINVO COMMUNITY",color=Color(0xFFCD9FFF),fontSize=10.sp,letterSpacing=1.2.sp,fontWeight=FontWeight.Black,modifier=Modifier.weight(1f))
                Text("✕",color=Color.White,fontSize=20.sp,modifier=Modifier.clickable(enabled=!busy){onClose()}.padding(5.dp))
            }
            Spacer(Modifier.height(12.dp));Text(text("Ceritakan pengalamanmu","Tell us about your experience"),color=Color.White,fontSize=23.sp,lineHeight=28.sp,fontWeight=FontWeight.Black)
            Spacer(Modifier.height(7.dp));Text(text("Pendapatmu membantu CINVO menjadi lebih baik.","Your feedback helps CINVO improve."),color=Color(0xFFB9ADC8),fontSize=12.sp,lineHeight=18.sp)
            Spacer(Modifier.height(20.dp))
            if(token==null) {
                Text(text("Masuk dengan Google untuk memberi atau mengubah rating dari aplikasi.","Sign in with Google to rate or update your feedback in the app."),color=Color.White,fontSize=13.sp)
                Spacer(Modifier.height(12.dp));Button(onClick=onLogin,enabled=!account.busy,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF9850E6))) {Text(text("Masuk dengan Google","Sign in with Google"))}
            } else {
                Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF30203C),Color(0xFF241A37))),RoundedCornerShape(20.dp)).padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(text("SEBERAPA SUKA?","HOW DO YOU LIKE IT?"),color=Color(0xFFE2B6FF),fontSize=10.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.height(7.dp));Row(horizontalArrangement=Arrangement.spacedBy(7.dp),modifier=Modifier.testTag("rating-stars")) { (1..5).forEach { n -> Text(if(n<=stars)"★" else "☆",fontSize=34.sp,color=if(n<=stars)Color(0xFFFFC765) else Color(0xFF80748E),modifier=Modifier.clickable(enabled=!busy){stars=n;status=""}.semantics {contentDescription="$n ${if(indonesian)"bintang" else "stars"}"}.testTag("rating-star-$n")) } }
                    Text(if(stars==0)text("Ketuk bintang untuk menilai","Tap a star to rate") else "$stars / 5",color=Color(0xFFD5C8E1),fontSize=11.sp)
                }
                Spacer(Modifier.height(18.dp));Text(text("Apa yang kamu rasakan?","How was your experience?"),color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold)
                Text(text("Pilih yang sesuai · tanpa komentar","Choose any that apply · no comments"),color=Color(0xFFB9ADC8),fontSize=11.sp)
                Spacer(Modifier.height(10.dp))
                ratingOptions.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        pair.forEach { option ->val checked=option.id in selected;Box(Modifier.weight(1f).padding(bottom=8.dp).background(if(checked)Color(0xFF4D3163) else Color(0xFF241C31),RoundedCornerShape(14.dp)).border(1.dp,if(checked)Color(0xFFC287FF) else Color(0xFF44384D),RoundedCornerShape(14.dp)).clickable(enabled=!busy){selected=if(checked)selected-option.id else selected+option.id;status=""}.testTag("rating-choice-"+option.id).padding(horizontal=10.dp,vertical=10.dp)) {Text((if(checked)"✓  " else "＋  ")+if(indonesian)option.idText else option.enText,color=if(checked)Color.White else Color(0xFFD3C7DC),fontSize=11.sp,lineHeight=15.sp)} }
                    }
                }
                Spacer(Modifier.height(8.dp));Button(onClick={val t=token;busy=true;status="";scope.launch {try{RatingApi.save(t,stars,selected);status=text("Terima kasih! Rating tersimpan.","Thank you! Your rating is saved.")}catch(c:CancellationException){throw c}catch(e:Exception){fail(e)}finally{busy=false}}},enabled=!busy && stars in 1..5,modifier=Modifier.fillMaxWidth().height(48.dp).testTag("rating-save"),shape=RoundedCornerShape(14.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF9850E6))) {Text(text("Simpan rating","Save rating"),fontWeight=FontWeight.Bold)}
                TextButton(onClick={confirmDelete=true},enabled=!busy,modifier=Modifier.align(Alignment.CenterHorizontally).testTag("rating-delete")){Text(text("Hapus rating saya","Delete my rating"),color=Color(0xFFBEACC9),fontSize=11.sp)}
            }
            if(busy){Spacer(Modifier.height(8.dp));LinearProgressIndicator(modifier=Modifier.fillMaxWidth())}
            if(status.isNotEmpty()){Spacer(Modifier.height(8.dp));Text(status,color=Color(0xFFFFD598),fontSize=12.sp,lineHeight=18.sp)}
        }
    }
}
