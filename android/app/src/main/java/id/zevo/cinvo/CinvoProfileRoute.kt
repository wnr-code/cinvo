package id.zevo.cinvo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Only approved avatars are public. Pending uploads never use this endpoint. */
internal suspend fun loadApprovedProfileAvatar(id:String):Bitmap? = withContext(Dispatchers.IO) {
    require(id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")))
    val connection=(URL("https://cinvo.zevo.biz.id/api/v1/profile/avatar?id=$id").openConnection() as HttpURLConnection).apply {
        requestMethod="GET";connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false
    }
    try {
        val code=connection.responseCode
        if(code==404)return@withContext null
        check(code==200 && connection.contentType?.startsWith("image/webp")==true)
        val bytes=connection.inputStream.use { input ->
            val out=ByteArrayOutputStream();val buf=ByteArray(4096)
            while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=512*1024);out.write(buf,0,n)}
            out.toByteArray()
        }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size) ?: error("invalid image")
    } finally { connection.disconnect() }
}

private suspend fun loadAvatarPending(session:String):Boolean = withContext(Dispatchers.IO) {
    require(session.matches(Regex("[A-Za-z0-9_-]{43}")))
    val c=(URL("https://cinvo.zevo.biz.id/api/v1/profile/avatar/status").openConnection() as HttpURLConnection).apply {
        requestMethod="GET";connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false
        setRequestProperty("Authorization","Bearer $session");setRequestProperty("Accept","application/json")
    }
    try {
        check(c.responseCode==200)
        val text=c.inputStream.use { input ->
            val out=ByteArrayOutputStream();val buf=ByteArray(1024)
            while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8192);out.write(buf,0,n)}
            out.toString("UTF-8")
        }
        val status=org.json.JSONObject(text)
        require(status.has("pending"))
        if(status.isNull("pending"))false else {
            require(status.getString("pending") in listOf("pending","removing","removing_approved"));true
        }
    } finally {c.disconnect()}
}

/** Draft route; no implicit public-profile or photo creation. */
@Composable internal fun CinvoProfileRoute(indonesian:Boolean,account:CinvoAccount,onBack:()->Unit,onLogin:()->Unit) {
    fun t(id:String,en:String)=if(indonesian)id else en
    val token=account.sessionToken
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var state by remember(token) { mutableStateOf(ProfileEditorState(busy=true)) }
    var publicId by remember(token) { mutableStateOf<String?>(null) }
    var avatarAvailable by remember(token) { mutableStateOf(false) }
    var photoPending by remember(token) { mutableStateOf<Boolean?>(null) }
    var loadError by remember(token) { mutableStateOf<String?>(null) }
    var reload by remember(token) { mutableIntStateOf(0) }
    var message by remember(token) { mutableStateOf<String?>(null) }
    var askPhotoConsent by remember(token) { mutableStateOf(false) }
    val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val session=token
        if(uri!=null && session!=null)scope.launch {
            state=state.copy(busy=true,error=null)
            try {
                val image=prepareProfileImage(context.contentResolver,uri)
                CinvoCommunityApi.uploadAvatar(session,image)
                photoPending=true
                message=t("Foto dikirim dan menunggu moderasi. Foto baru belum tampil publik.","Photo submitted for moderation. It is not public yet.")
            } catch(c:CancellationException){throw c} catch(e:Exception){
                photoPending=if((e as? CommunityApiException)?.code=="avatar_pending")true else try {loadAvatarPending(session)}catch(c:CancellationException){throw c}catch(_:Exception){null}
                message=if(photoPending==true)t("Ada foto yang sedang diproses atau menunggu moderasi.","A photo is processing or awaiting moderation.") else t("Hasil unggah belum dapat dipastikan. Periksa kembali sebelum mencoba lagi.","Upload status could not be confirmed. Check before retrying.")
            } finally {state=state.copy(busy=false)}
        }
    }
    LaunchedEffect(token,reload) {
        if(token==null){state=ProfileEditorState();return@LaunchedEffect}
        state=ProfileEditorState(busy=true);loadError=null
        try {
            val result=CinvoCommunityApi.myProfile(token)
            val profile=result.getJSONObject("profile")
            publicId=profile.optString("publicId").takeIf {it.isNotBlank()&&it!="null"}
            avatarAvailable=result.optBoolean("avatarUploadAvailable",false)
            var current=ProfileEditorState(displayName=profile.getString("displayName"),coverId=profile.getString("coverId"))
            try {
                val badges=CinvoCommunityApi.badges(token)
                current=current.copy(coinCrown=badges.optBoolean("coinCrown"),donationTier=badges.optJSONObject("donation")?.optString("tier")?.takeIf{it in listOf("bronze","silver","gold")})
            } catch(c:CancellationException){throw c} catch(_:Exception) { /* badges are optional, not a reason to block editing */ }
            val id=publicId
            photoPending=if(avatarAvailable)try {loadAvatarPending(token)}catch(c:CancellationException){throw c}catch(_:Exception){null} else null
            if(id!=null && avatarAvailable)try { current=current.copy(avatar=loadApprovedProfileAvatar(id)?.asImageBitmap()) }
            catch(c:CancellationException){throw c} catch(_:Exception) { /* keep avatar placeholder */ }
            state=current
        } catch(c:CancellationException){throw c} catch(_:Exception){
            loadError=t("Profil belum dapat dimuat. Coba lagi sebelum menyimpan.","Could not load your profile. Retry before saving.")
            state=state.copy(busy=false)
        }
    }
    if(token==null){
        AlertDialog(onDismissRequest=onBack,title={Text(t("Masuk ke CINVO","Sign in to CINVO"))},text={Text(t("Masuk untuk mengelola profil publik.","Sign in to manage your public profile."))},confirmButton={TextButton(onClick=onLogin){Text(t("Masuk","Sign in"))}},dismissButton={TextButton(onClick=onBack){Text(t("Kembali","Back"))}})
        return
    }
    if(loadError!=null){
        AlertDialog(onDismissRequest=onBack,title={Text(t("Profil belum tersedia","Profile unavailable"))},text={Text(loadError!!)},confirmButton={TextButton(onClick={reload++}){Text(t("Coba lagi","Retry"))}},dismissButton={TextButton(onClick=onBack){Text(t("Kembali","Back"))}})
        return
    }
    Column(Modifier.fillMaxSize()) {
      if(avatarAvailable && photoPending==true) Text(t("Foto sedang diproses atau menunggu moderasi.","Photo processing or awaiting moderation."),modifier=Modifier.padding(start=20.dp,end=20.dp,top=28.dp),color=androidx.compose.ui.graphics.Color.White)
      Box(Modifier.weight(1f)) {
    CinvoProfileEditor(indonesian,state,onBack=onBack,onName={name -> if(name.codePointCount(0,name.length)<=60)state=state.copy(displayName=name,error=null)},onCover={state=state.copy(coverId=it)},onChooseAvatar={
        when {
            publicId==null -> message=t("Simpan profil terlebih dahulu sebelum memilih foto.","Save your profile before choosing a photo.")
            !avatarAvailable -> message=t("Unggah foto belum tersedia.","Photo upload is not available yet.")
            photoPending==true -> message=t("Masih ada foto yang diproses atau menunggu moderasi.","A photo is processing or awaiting moderation.")
            photoPending==null -> message=t("Status foto belum dapat diperiksa. Kembali dan buka profil lagi sebelum mengunggah.","Photo status could not be checked. Reopen your profile before uploading.")
            else -> askPhotoConsent=true
        }
    },onSave={
        val name=state.displayName.trim();val cover=state.coverId
        if(name.isNotBlank())scope.launch {
            state=state.copy(busy=true,error=null)
            try {
                val result=CinvoCommunityApi.saveProfile(token,name,cover).getJSONObject("profile")
                publicId=result.getString("publicId")
                state=state.copy(displayName=result.getString("displayName"),coverId=result.getString("coverId"))
                message=t("Profil publik disimpan.","Public profile saved.")
            } catch(c:CancellationException){throw c} catch(_:Exception){state=state.copy(error=t("Profil belum dapat disimpan. Coba lagi.","Could not save profile. Try again."))}
            finally {state=state.copy(busy=false)}
        }
    })
      }
    }
    if(askPhotoConsent)AlertDialog(onDismissRequest={askPhotoConsent=false},title={Text(t("Foto profil publik","Public profile photo"))},text={Text(t("Foto yang disetujui akan terlihat publik di CINVO. Foto dikirim untuk moderasi terlebih dahulu.","An approved photo will be public on CINVO. The photo is submitted for moderation first."))},confirmButton={TextButton(onClick={askPhotoConsent=false;photoPicker.launch("image/*")}){Text(t("Pilih foto","Choose photo"))}},dismissButton={TextButton(onClick={askPhotoConsent=false}){Text(t("Batal","Cancel"))}})
    if(message!=null)AlertDialog(onDismissRequest={message=null},text={Text(message!!)},confirmButton={TextButton(onClick={message=null}){Text(t("Tutup","Close"))}})
}
