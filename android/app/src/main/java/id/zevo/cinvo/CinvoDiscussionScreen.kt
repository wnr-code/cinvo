package id.zevo.cinvo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

internal interface DiscussionTransport {
    suspend fun comments(session:String,provider:String?,titleKey:String?):JSONObject
    suspend fun wallet(session:String):JSONObject
    suspend fun post(session:String,id:String,provider:String,titleKey:String,body:String):JSONObject
}
private object LiveDiscussionTransport:DiscussionTransport {
    override suspend fun comments(session:String,provider:String?,titleKey:String?)=CinvoCommunityApi.comments(session,provider,titleKey)
    override suspend fun wallet(session:String)=CinvoCommunityApi.wallet(session)
    override suspend fun post(session:String,id:String,provider:String,titleKey:String,body:String)=CinvoCommunityApi.postComment(session,id,provider,titleKey,body)
}

private data class DiscussionEntry(val id:String,val name:String,val body:String,val provider:String,val titleKey:String,val coin:Boolean,val donor:String?,val publicProfileId:String?)
private val publicProfileIdPattern=Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")
private val discussionBg=Color(0xFF0D0B16)
private val discussionPanel=Color(0xFF1C182A)
private val discussionMuted=Color(0xFFB8AEC7)

/** Draft UI. Caller controls navigation and top-up; not connected to production. */
@Composable internal fun CinvoDiscussionScreen(
    indonesian:Boolean,account:CinvoAccount,provider:String?,titleKey:String?,title:String?,
    onBack:()->Unit,onLogin:()->Unit,onTopUp:()->Unit,
    onOpenThread:(String,String)->Unit={_,_->},
    transport:DiscussionTransport=LiveDiscussionTransport,
    outbox:CommentOutbox?=null
) {
    fun text(id:String,en:String)=if(indonesian)id else en
    val scope=rememberCoroutineScope();val token=account.sessionToken
    val context=LocalContext.current;val pendingStore=remember(context,outbox){outbox ?: PendingCommentStore(context)}
    var entries by remember(provider,titleKey){mutableStateOf<List<DiscussionEntry>>(emptyList())}
    var balance by remember(token){mutableStateOf<Int?>(null)}
    var loading by remember{mutableStateOf(false)};var error by remember{mutableStateOf<String?>(null)}
    var message by remember{mutableStateOf<String?>(null)};var refresh by remember{mutableIntStateOf(0)}
    var draft by rememberSaveable(provider,titleKey){mutableStateOf("")}
    var pendingId by rememberSaveable(provider,titleKey){mutableStateOf<String?>(null)}
    var pendingBody by rememberSaveable(provider,titleKey){mutableStateOf<String?>(null)}
    var confirm by remember{mutableStateOf(false)}
    var storageReady by remember(provider,titleKey){mutableStateOf(false)}
    var storageError by remember(provider,titleKey){mutableStateOf<String?>(null)}
    var storageAttempt by remember(provider,titleKey){mutableIntStateOf(0)}
    var storageWaiting by remember(provider,titleKey){mutableStateOf(false)}
    LaunchedEffect(token,provider,titleKey,storageAttempt) {
        storageReady=false;storageError=null;storageWaiting=false
        // Guests cannot submit comments. Avoid starting Android Keystore while
        // signed out: its I/O can outlive a cancelled screen and block later work.
        if(token==null || provider==null || titleKey==null)return@LaunchedEffect
        val slowNotice=launch {
            delay(8000)
            storageWaiting=true
            storageError=text("Penyimpanan aman masih disiapkan. Tunggu sebentar atau kembali nanti; Coin belum dipotong.","Secure storage is still preparing. Please wait or return later; no Coins have been charged.")
        }
        try {
            val saved=withContext(Dispatchers.IO){pendingStore.load(provider,titleKey)}
            if(saved!=null){pendingId=saved.id;pendingBody=saved.body;draft=saved.body}
            else {pendingId=null;pendingBody=null}
            storageReady=true;storageError=null;storageWaiting=false
        }catch(c:CancellationException){throw c}catch(_:Exception){storageWaiting=false;storageError=text("Penyimpanan aman tidak tersedia. Komentar belum dapat dikirim.","Secure storage is unavailable. Comments cannot be submitted.")}
        finally {slowNotice.cancel()}
    }
    fun explain(e:Exception):String = when((e as? CommunityApiException)?.status) {
        401 -> text("Sesi berakhir. Masuk kembali.","Session expired. Please sign in again.")
        409 -> text("Komentar tertunda tidak cocok dengan akun ini. Masuk dengan akun semula atau hubungi bantuan.","The pending comment does not match this account. Sign in with the original account or contact support.")
        402 -> text("Coin belum cukup. Isi Coin untuk melanjutkan.","Not enough Coins. Top up to continue.")
        429 -> text("Terlalu banyak permintaan. Tunggu sebentar.","Too many requests. Please wait.")
        else -> text("Belum bisa terhubung. Coba lagi.","Could not connect. Please try again.")
    }
    LaunchedEffect(token,provider,titleKey,refresh) {
        if(token==null){entries=emptyList();balance=null;return@LaunchedEffect}
        loading=true;error=null
        try {
            val response=transport.comments(token,provider,titleKey)
            val array=response.optJSONArray("comments")
            entries=if(array==null)emptyList() else (0 until array.length()).mapNotNull { index ->
                val item=array.optJSONObject(index) ?: return@mapNotNull null
                val id=item.optString("id");val body=item.optString("body");if(id.isBlank()||body.isBlank())return@mapNotNull null
                DiscussionEntry(id,item.optString("displayName",text("Pengguna CINVO","CINVO user")),body,item.optString("provider"),item.optString("titleKey"),item.optBoolean("coinCrown"),item.optString("donationTier").takeUnless{it.isBlank()||it=="null"},item.optString("publicProfileId").takeIf{publicProfileIdPattern.matches(it)})
            }
            balance=try {transport.wallet(token).getInt("balance")}catch(c:CancellationException){throw c}catch(_:Exception){null}
        }catch(c:CancellationException){throw c}catch(e:Exception){error=explain(e)}finally{loading=false}
    }
    fun submit() {
        val session=token ?: return;val source=provider ?: return;val key=titleKey ?: return
        if(!storageReady)return
        if(pendingId==null){pendingId=UUID.randomUUID().toString();pendingBody=draft.trim()}
        val requestId=pendingId ?: return;val body=pendingBody ?: return
        loading=true;error=null;message=null
        scope.launch {
            try {
                // Persist before the network call so a crash cannot create a new
                // request identity for a possibly successful debit.
                withContext(Dispatchers.IO){pendingStore.save(source,key,PendingComment(requestId,body))}
            }catch(c:CancellationException){throw c}catch(_:Exception){
                storageError=text("Penyimpanan aman tidak tersedia. Komentar belum dikirim.","Secure storage is unavailable. The comment was not sent.")
                storageReady=false;loading=false;return@launch
            }
            try {
                val response=transport.post(session,requestId,source,key,body)
                val commentStatus=response.optString("status")
                // Deleting after confirmed success is safe: if it fails, a retry
                // uses the same ID and the server returns the original result.
                try {withContext(Dispatchers.IO){pendingStore.remove(source,key,PendingComment(requestId,body))}}catch(c:CancellationException){throw c}catch(_:Exception){
                    message=text("Komentar tersimpan. Data antrean lokal belum dapat dibersihkan; coba lagi dengan komentar yang sama.","Comment saved. Local queue cleanup failed; retry the same comment.")
                    return@launch
                }
                pendingId=null;pendingBody=null;draft=""
                message=when(commentStatus){
                    "pending" -> text("Komentar terkirim dan menunggu moderasi.","Comment submitted and awaiting moderation.")
                    "visible" -> text("Komentar sudah ditayangkan.","Comment has been published.")
                    "hidden","deleted" -> text("Komentar sudah diproses. Periksa riwayat Coin untuk pengembalian yang berlaku.","Comment has been processed. Check Coin activity for any applicable refund.")
                    else -> text("Komentar tersimpan. Periksa kembali statusnya.","Comment saved. Check its status again.")
                };refresh++
            }catch(c:CancellationException){throw c}catch(e:Exception){
                // Never discard an uncertain request. Another account cannot
                // reuse it: the backend checks the original account and body.
                if(e is CommunityApiException && e.status in listOf(401,402,409,429)) error=explain(e)
                else error=text("Hasil pengiriman belum pasti. Coba kirim ulang komentar yang sama.","Submission status is uncertain. Retry the same comment.")
            }finally{loading=false}
        }
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(text("Kirim komentar?","Post comment?"))},text={Text(text("Komentar memakai 10 Coin dan menunggu moderasi. Nama akun akan terlihat publik. Jika ditolak sebelum tayang, 10 Coin dikembalikan. Jika sudah tayang lalu dihapus, Coin tidak dikembalikan.","This comment costs 10 Coins and awaits moderation. Your display name will be public. If rejected before publication, 10 Coins are returned. Coins are not returned if the published comment is later removed."))},confirmButton={TextButton(onClick={confirm=false;submit()}){Text(text("Kirim · 10 Coin","Post · 10 Coins"))}},dismissButton={TextButton(onClick={confirm=false}){Text(text("Batal","Cancel"))}})
    Surface(Modifier.fillMaxSize().testTag("cinvo-discussion"),color=discussionBg) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("discussion-list"),contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick=onBack,modifier=Modifier.testTag("discussion-back"),contentPadding=PaddingValues(horizontal=4.dp)){Text("‹",fontSize=28.sp,color=Color.White)}
                    Spacer(Modifier.width(8.dp));Column(Modifier.weight(1f)){
                        Text("CINVO  /  COMMUNITY",color=Color(0xFFBD9BFA),fontSize=10.sp,letterSpacing=1.2.sp,fontWeight=FontWeight.Black)
                        Text(if(title!=null)text("Diskusi drama","Story discussion") else text("Komunitas","Community"),color=Color.White,fontWeight=FontWeight.Black,fontSize=22.sp)
                    }
                }
                if(title!=null)Text(title,color=discussionMuted,fontSize=13.sp)
            }
            if(token==null) item {
                Column(Modifier.fillMaxWidth().background(discussionPanel,RoundedCornerShape(20.dp)).padding(18.dp)){
                    Text(text("Masuk untuk melihat dan ikut berdiskusi.","Sign in to view and join the discussion."),color=Color.White,fontSize=14.sp)
                    Spacer(Modifier.height(10.dp));Button(onClick=onLogin){Text(text("Masuk ke CINVO","Sign in to CINVO"))}
                }
            }
            if(token!=null && provider!=null && titleKey!=null) item {
                Column(Modifier.fillMaxWidth().background(discussionPanel,RoundedCornerShape(20.dp)).padding(16.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text(text("Bagikan pendapatmu","Share your thoughts"),modifier=Modifier.weight(1f),color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                        Text((balance?.toString()?:"—")+" Coin",color=Color(0xFFFFD589),fontSize=12.sp,fontWeight=FontWeight.Bold)
                    }
                    Spacer(Modifier.height(9.dp));OutlinedTextField(value=draft,onValueChange={if(it.length<=500)draft=it},enabled=!loading&&storageReady&&pendingId==null,modifier=Modifier.fillMaxWidth().testTag("discussion-draft"),minLines=2,maxLines=5,placeholder={Text(text("Tulis komentar yang sopan…","Write a respectful comment…"))})
                    Spacer(Modifier.height(8.dp));Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Text(text("10 Coin · nama tampil publik","10 Coins · name is public"),color=discussionMuted,fontSize=10.sp,modifier=Modifier.weight(1f))
                        TextButton(onClick=onTopUp,enabled=!loading){Text(text("Isi Coin","Top up"),color=Color(0xFFD5BAFF),fontSize=11.sp)}
                        Button(onClick={if(pendingId!=null)submit() else confirm=true},enabled=!loading&&storageReady&&(pendingId!=null||draft.isNotBlank()),modifier=Modifier.testTag("discussion-send")){Text(if(pendingId!=null)text("Coba lagi","Retry") else text("Kirim","Post"))}
                    }
                }
            }
            if(loading) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(token!=null && provider!=null && titleKey!=null && !storageReady && storageError==null) item {Text(text("Menyiapkan penyimpanan aman…","Preparing secure storage…"),color=discussionMuted,fontSize=12.sp,modifier=Modifier.testTag("discussion-storage-preparing"))}
            if(storageError!=null) item {
                Column(Modifier.fillMaxWidth().background(discussionPanel,RoundedCornerShape(16.dp)).padding(14.dp).testTag("discussion-storage-error")) {
                    Text(storageError!!,color=Color(0xFFFFB9BF),fontSize=12.sp,lineHeight=18.sp)
                    if(!storageWaiting) TextButton(onClick={storageAttempt++},modifier=Modifier.testTag("discussion-storage-retry")) {Text(text("Coba lagi","Retry"),color=Color(0xFFD5BAFF))}
                }
            }
            if(error!=null) item {Text(error!!,color=Color(0xFFFFB9BF),fontSize=12.sp,lineHeight=18.sp)}
            if(message!=null) item {Text(message!!,color=Color(0xFFB7EBD2),fontSize=12.sp)}
            if(token!=null&&!loading&&error==null&&entries.isEmpty()) item {Text(text("Belum ada komentar yang ditayangkan.","There are no published comments yet."),color=discussionMuted,fontSize=13.sp)}
            items(entries,key={it.id}) { entry ->
                Column(Modifier.fillMaxWidth().background(discussionPanel,RoundedCornerShape(18.dp)).padding(15.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        DiscussionAvatar(entry.publicProfileId,entry.name)
                        Spacer(Modifier.width(10.dp))
                        Text(entry.name,color=Color.White,fontWeight=FontWeight.Bold,fontSize=13.sp)
                        if(entry.coin)Text("  ♛",color=Color(0xFFFFD589),fontSize=15.sp)
                        if(entry.donor!=null)Text("  ✦ "+entry.donor.uppercase(),color=Color(0xFFFFB2C2),fontSize=10.sp,fontWeight=FontWeight.Bold)
                    }
                    if(provider==null)Text(entry.provider.uppercase(),color=Color(0xFFBEA6DF),fontSize=10.sp)
                    Spacer(Modifier.height(7.dp));Text(entry.body,color=Color(0xFFEDE7F4),fontSize=13.sp,lineHeight=19.sp)
                    if(provider==null && entry.provider.isNotBlank() && entry.titleKey.isNotBlank()) TextButton(onClick={onOpenThread(entry.provider,entry.titleKey)},modifier=Modifier.testTag("community-open-thread")){Text(text("Buka diskusi drama","Open story discussion"),color=Color(0xFFD5BAFF),fontSize=12.sp)}
                }
            }
        }
    }
}

/** Only the approved public-avatar endpoint is used; invalid IDs show initials. */
@Composable private fun DiscussionAvatar(publicId:String?,name:String) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue=null,key1=publicId) {
        value=if(publicId!=null && publicProfileIdPattern.matches(publicId))try {
            loadApprovedProfileAvatar(publicId)
        }catch(c:CancellationException){throw c}catch(_:Exception){null} else null
    }
    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF392D52)).testTag("discussion-avatar"),contentAlignment=Alignment.Center) {
        val photo=bitmap
        if(photo!=null)Image(photo.asImageBitmap(),contentDescription=null,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
        else Text(name.trim().take(1).uppercase().ifBlank { "•" },color=Color(0xFFE7D4FF),fontWeight=FontWeight.Bold,fontSize=14.sp)
    }
}
