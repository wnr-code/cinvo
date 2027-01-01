package id.zevo.cinvo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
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
    RatingOption("easy","Mudah digunakan","Easy to use"),
    RatingOption("design","Tampilan menarik","Appealing design"),
    RatingOption("selection","Banyak pilihan cerita","Many stories to choose from"),
    RatingOption("smooth","Pemutaran lancar","Smooth playback"),
    RatingOption("slow","Aplikasi lambat","App is slow"),
    RatingOption("playback","Video sulit diputar","Problems playing videos"),
    RatingOption("subtitle","Subtitle atau terjemahan bermasalah","Subtitle or translation problems"),
    RatingOption("missing","Konten yang dicari tidak tersedia","Content I wanted was unavailable")
)
private data class MyRating(val stars:Int,val choices:Set<String>)

private object RatingApi {
    private const val endpoint="https://cinvo.zevo.biz.id/api/v1/ratings/me"
    suspend fun call(method:String,token:String,body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO) {
        val c=(URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod=method;connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false
            setRequestProperty("Authorization","Bearer $token")
            setRequestProperty("Accept","application/json")
        }
        try {
            if(body!=null) {
                val bytes=body.toString().toByteArray(Charsets.UTF_8)
                c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            check(c.responseCode in 200..299) { "rating_request_failed" }
            val data=c.inputStream.use { stream ->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(1024)
                while(true) {val n=stream.read(buf);if(n<0)break;check(out.size()+n<=8192);out.write(buf,0,n)}
                out.toString("UTF-8")
            }
            JSONObject(data)
        } finally {c.disconnect()}
    }
    suspend fun load(token:String):MyRating? {
        val obj=call("GET",token).optJSONObject("rating") ?: return null
        val choices=obj.optJSONArray("choices") ?: JSONArray()
        return MyRating(obj.getInt("stars"),(0 until choices.length()).map { choices.getString(it) }.toSet())
    }
    suspend fun save(token:String,stars:Int,choices:Set<String>) {
        call("PUT",token,JSONObject().put("stars",stars).put("choices",JSONArray(choices.sorted())))
    }
}

/** Google token remains in memory, is sent only to CINVO over HTTPS, and is never persisted. */
@Composable internal fun RatingDialog(indonesian:Boolean,onClose:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var token by remember { mutableStateOf<String?>(null) }
    var stars by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val configured=BuildConfig.RATING_GOOGLE_WEB_CLIENT_ID.isNotEmpty()
    fun text(id:String,en:String)=if(indonesian)id else en
    fun fail() { status=text("Proses belum berhasil. Periksa koneksi, akun Google, dan coba lagi.","Could not complete the request. Check your connection and Google account, then retry.") }
    if(confirmDelete) {
        AlertDialog(onDismissRequest={confirmDelete=false},title={Text(text("Hapus rating?","Delete rating?"))},text={Text(text("Rating dan pilihan pengalaman Anda akan dihapus.","Your rating and selected experiences will be deleted."))},
            confirmButton={TextButton(onClick={confirmDelete=false;val current=token ?: return@TextButton;busy=true;scope.launch { try {RatingApi.call("DELETE",current);stars=0;selected=emptySet();status=text("Rating dihapus.","Rating deleted.")}catch(c:CancellationException){throw c}catch(_:Exception){fail()}finally{busy=false} }}){Text(text("Hapus","Delete"))}},
            dismissButton={TextButton(onClick={confirmDelete=false}){Text(text("Batal","Cancel"))}})
    }
    AlertDialog(
        modifier=Modifier.testTag("rating-dialog"),
        onDismissRequest={if(!busy)onClose()},
        title={Text(text("Rating CINVO","Rate CINVO"))},
        text={Column(Modifier.fillMaxWidth().heightIn(max=460.dp).verticalScroll(rememberScrollState())) {
            if(!configured) Text(text("Rating Google belum dikonfigurasi. Silakan coba lagi setelah tersedia.","Google ratings are not configured yet. Please try again when available."))
            else if(token==null) {
                Text(text("Masuk menggunakan akun Google untuk memberi atau mengubah rating di CINVO. CINVO tidak menyimpan kata sandi Google Anda.","Sign in with Google to give or change your CINVO rating. CINVO does not store your Google password."))
                Spacer(Modifier.height(8.dp))
                Text(text("Pilihan pengalaman dan bintang disimpan tanpa komentar bebas. Satu rating per akun.","Your stars and selected experiences are stored without free-text comments. One rating per account."))
                TextButton(enabled=!busy,onClick={
                    busy=true;status=""
                    scope.launch {
                        try {
                            val option=GetSignInWithGoogleOption.Builder(BuildConfig.RATING_GOOGLE_WEB_CLIENT_ID).build()
                            val request=GetCredentialRequest.Builder().addCredentialOption(option).build()
                            val result=CredentialManager.create(context).getCredential(context,request)
                            val credential=result.credential
                            check(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                            val idToken=GoogleIdTokenCredential.createFrom(credential.data).idToken
                            val existing=RatingApi.load(idToken)
                            token=idToken;stars=existing?.stars ?: 0;selected=existing?.choices ?: emptySet()
                        }catch(c:CancellationException){throw c}catch(_:Exception){fail()}finally{busy=false}
                    }
                },modifier=Modifier.testTag("rating-google-signin")){Text(text("Masuk dengan Google","Sign in with Google"))}
            } else {
                Text(text("Pilih bintang dan pengalaman Anda.","Choose your stars and experiences."))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.testTag("rating-stars")) {
                    (1..5).forEach { n ->
                        Text(if(n<=stars) "★" else "☆",fontSize=32.sp,modifier=Modifier.clickable(enabled=!busy){stars=n}.semantics {contentDescription="$n ${if(indonesian) "bintang" else "stars"}"}.testTag("rating-star-$n"))
                    }
                }
                ratingOptions.forEach { option ->
                    Row(Modifier.fillMaxWidth().clickable(enabled=!busy){selected=if(option.id in selected)selected-option.id else selected+option.id},horizontalArrangement=Arrangement.Start) {
                        Checkbox(checked=option.id in selected,onCheckedChange=null,enabled=!busy)
                        Text(if(indonesian)option.idText else option.enText,modifier=Modifier.weight(1f))
                    }
                }
                TextButton(enabled=!busy,onClick={confirmDelete=true},modifier=Modifier.testTag("rating-delete")){Text(text("Hapus rating saya","Delete my rating"))}
            }
            if(busy) {Spacer(Modifier.height(8.dp));CircularProgressIndicator()}
            if(status.isNotEmpty()) {Spacer(Modifier.height(8.dp));Text(status)}
        }},
        confirmButton={if(token!=null)TextButton(enabled=!busy && stars in 1..5,onClick={
            val current=token ?: return@TextButton;busy=true;status=""
            scope.launch {try {RatingApi.save(current,stars,selected);status=text("Rating tersimpan.","Rating saved.")}catch(c:CancellationException){throw c}catch(_:Exception){fail()}finally{busy=false}}
        },modifier=Modifier.testTag("rating-save")){Text(text("Simpan","Save"))}},
        dismissButton={TextButton(enabled=!busy,onClick=onClose){Text(text("Tutup","Close"))}}
    )
}
