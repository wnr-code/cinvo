package id.zevo.cinvo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal data class ModerationItem(val id:String,val name:String,val body:String,val detail:String,val avatar:Boolean,val status:String="pending")
internal interface ModerationTransport {
    suspend fun isModerator(token:String):Boolean
    suspend fun pending(token:String,avatar:Boolean,published:Boolean=false):List<ModerationItem>
    suspend fun preview(token:String,id:String):Bitmap?
    suspend fun decide(token:String,item:ModerationItem,approve:Boolean)
}
internal object LiveModerationTransport:ModerationTransport {
    private const val base="https://cinvo.zevo.biz.id/api/v1/moderator/"
    private suspend fun call(token:String,path:String,body:JSONObject?=null,image:Boolean=false):ByteArray=withContext(Dispatchers.IO) {
        require(token.matches(Regex("[A-Za-z0-9_-]{43}")))
        val c=(URL(base+path).openConnection() as HttpURLConnection).apply { connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false;requestMethod=if(body==null)"GET" else "POST";setRequestProperty("Authorization","Bearer $token");setRequestProperty("Accept",if(image)"image/webp" else "application/json") }
        try {
            if(body!=null){ val bytes=body.toString().toByteArray(Charsets.UTF_8);c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.size);c.outputStream.use{it.write(bytes)} }
            if(c.responseCode !in 200..299)throw IllegalStateException("moderation_unavailable")
            if(image && c.contentType?.startsWith("image/webp")!=true)throw IllegalStateException("invalid_image")
            c.inputStream.use { input -> val out=ByteArrayOutputStream();val buf=ByteArray(4096);val max=if(image)512*1024 else 131072
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=max);out.write(buf,0,n)};out.toByteArray() }
        }finally{c.disconnect()}
    }
    override suspend fun isModerator(token:String):Boolean=try{JSONObject(call(token,"status").toString(Charsets.UTF_8)).optBoolean("moderator",false)}catch(c:CancellationException){throw c}catch(_:Exception){false}
    override suspend fun pending(token:String,avatar:Boolean,published:Boolean):List<ModerationItem> {
        val json=JSONObject(call(token,if(avatar)"avatars" else if(published)"comments?status=visible" else "comments").toString(Charsets.UTF_8));val rows=json.optJSONArray(if(avatar)"avatars" else "comments")?:return emptyList()
        return (0 until rows.length().coerceAtMost(50)).mapNotNull { i-> val row=rows.optJSONObject(i)?:return@mapNotNull null;val id=row.optString("id");if(!id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}",RegexOption.IGNORE_CASE)))return@mapNotNull null
            ModerationItem(id,row.optString("displayName","CINVO"),row.optString("body"),if(avatar)"Foto profil" else row.optString("provider")+" · "+row.optString("titleKey"),avatar,row.optString("status","pending")) }
    }
    override suspend fun preview(token:String,id:String):Bitmap? {val bytes=call(token,"avatars/preview?id="+URLEncoder.encode(id,"UTF-8"),image=true);return BitmapFactory.decodeByteArray(bytes,0,bytes.size)}
    override suspend fun decide(token:String,item:ModerationItem,approve:Boolean) { val action=if(item.avatar){if(approve)"approve" else "reject"}else{if(approve)"visible" else "hidden"};call(token,if(item.avatar)"avatars" else "comments",JSONObject().put("id",item.id).put("action",action)) }
}

@Composable internal fun CinvoModerationScreen(indonesian:Boolean,token:String?,onBack:()->Unit,api:ModerationTransport=LiveModerationTransport) {
    fun t(id:String,en:String)=if(indonesian)id else en
    val scope=rememberCoroutineScope();var avatars by remember{mutableStateOf(false)};var published by remember{mutableStateOf(false)};var items by remember{mutableStateOf<List<ModerationItem>>(emptyList())};var loading by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")};var revision by remember{mutableIntStateOf(0)};var choice by remember{mutableStateOf<Pair<ModerationItem,Boolean>?>(null)}
    LaunchedEffect(token,avatars,published,revision){items=emptyList();if(token==null)return@LaunchedEffect;loading=true;error="";try{items=api.pending(token,avatars,published)}catch(c:CancellationException){throw c}catch(_:Exception){error=t("Antrean tidak tersedia. Coba lagi.","Queue unavailable. Try again.")}finally{loading=false}}
    val selected=choice
    if(selected!=null) AlertDialog(onDismissRequest={if(!loading)choice=null},title={Text(if(selected.second)t("Setujui?","Approve?") else t("Tolak?","Reject?"))},text={Text(if(!selected.second&&!selected.first.avatar&&selected.first.status=="visible")t("Komentar yang sudah tayang akan disembunyikan tanpa pengembalian Coin.","A previously published comment will be hidden without a Coin refund.") else if(!selected.second&&!selected.first.avatar)t("Komentar ditolak sebelum tayang. 10 Coin dikembalikan otomatis.","A comment rejected before publication receives an automatic 10 Coin refund.") else t("Pastikan konten sudah diperiksa.","Make sure you have reviewed this content."))},confirmButton={TextButton(enabled=!loading,onClick={val current=token?:return@TextButton;loading=true;scope.launch{try{api.decide(current,selected.first,selected.second);choice=null;revision++}catch(c:CancellationException){throw c}catch(_:Exception){error=t("Tindakan gagal atau belum pasti. Muat ulang antrean.","Action failed or is uncertain. Reload the queue.");choice=null}finally{loading=false}}}){Text(t("Konfirmasi","Confirm"))}},dismissButton={TextButton(onClick={choice=null}){Text(t("Batal","Cancel"))}})
    Surface(Modifier.fillMaxSize(),color=Color(0xFF0D0B16)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().testTag("moderation-screen"),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item { Row(verticalAlignment=Alignment.CenterVertically){TextButton(onClick=onBack){Text("‹",fontSize=28.sp)};Text(t("Moderasi CINVO","CINVO moderation"),fontSize=22.sp,fontWeight=FontWeight.Bold,color=Color.White)} }
            item { Text(t("Konten menunggu pemeriksaan tim.","Content awaiting team review."),color=Color(0xFFBDB1CE)); Row {TextButton(onClick={avatars=false;published=false},enabled=!loading){Text(t("Antrean","Pending"))};TextButton(onClick={avatars=false;published=true},enabled=!loading){Text(t("Tayang","Published"))};TextButton(onClick={avatars=true;published=false},enabled=!loading){Text(t("Foto","Photos"))};TextButton(onClick={revision++},enabled=!loading){Text("↻")}} }
            if(loading)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(error.isNotEmpty())item{Text(error,color=Color(0xFFFFB4AB))}
            if(!loading&&error.isEmpty()&&items.isEmpty())item{Text(t("Belum ada konten menunggu.","No pending content."),color=Color.White)}
            items(items,key={it.id}) { item ->
                Column(Modifier.fillMaxWidth().background(Color(0xFF201A2E),RoundedCornerShape(18.dp)).padding(16.dp)) {
                    Text(item.name,color=Color.White,fontWeight=FontWeight.Bold);Text(item.detail,color=Color(0xFFBDB1CE),fontSize=12.sp);Spacer(Modifier.height(8.dp))
                    if(item.avatar){var bitmap by remember(item.id){mutableStateOf<Bitmap?>(null)};var previewError by remember(item.id){mutableStateOf(false)}
                        LaunchedEffect(item.id,token){if(token!=null)try{bitmap=api.preview(token,item.id);previewError=bitmap==null}catch(c:CancellationException){throw c}catch(_:Exception){previewError=true}}
                        val picture=bitmap;if(picture!=null)Image(picture.asImageBitmap(),contentDescription=t("Foto untuk diperiksa","Photo for review"),modifier=Modifier.size(140.dp)) else Text(if(previewError)t("Foto tidak dapat dimuat. Jangan setujui sebelum terlihat.","Photo unavailable. Do not approve before viewing.") else t("Memuat foto…","Loading photo…"),color=Color(0xFFFFC8A5))
                        Row {TextButton(enabled=!loading&&picture!=null,onClick={choice=item to true}){Text(t("Setujui","Approve"))};TextButton(enabled=!loading,onClick={choice=item to false}){Text(t("Tolak","Reject"))}}
                    }else {Text(item.body,color=Color.White);Row {if(item.status!="visible")TextButton(enabled=!loading,onClick={choice=item to true}){Text(t("Setujui","Approve"))};TextButton(enabled=!loading,onClick={choice=item to false}){Text(if(item.status=="visible")t("Sembunyikan","Hide") else t("Tolak + refund","Reject + refund"))}}}
                }
            }
        }
    }
}
