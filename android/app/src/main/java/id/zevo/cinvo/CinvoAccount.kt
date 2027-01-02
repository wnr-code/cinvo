package id.zevo.cinvo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class CinvoProfile(val displayName:String,val expiresAt:Long)
// Compose must observe the session separately from the public profile. A login
// may start inside the wallet, whose screen otherwise cannot see a plain field change.
internal class CinvoSessionState { var token:String? by mutableStateOf(null) }
internal class CinvoAccount(private val appContext:Context, private val sessionState:CinvoSessionState=CinvoSessionState()) {
    var profile by mutableStateOf<CinvoProfile?>(null); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    private var accessToken:String?
        get()=sessionState.token
        set(value) { sessionState.token=value }
    val sessionToken:String? get()=accessToken
    @Suppress("DEPRECATION")
    private fun prefs():android.content.SharedPreferences {
        val context=appContext.applicationContext
        val key=MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(context,"cinvo_account_session",key,EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    private suspend fun request(method:String,token:String):Pair<Int,JSONObject?> = withContext(Dispatchers.IO) {
        val c=(URL("https://cinvo.zevo.biz.id/api/v1/account/session").openConnection() as HttpURLConnection).apply {
            requestMethod=method;connectTimeout=10000;readTimeout=20000;useCaches=false;instanceFollowRedirects=false
            setRequestProperty("Authorization","Bearer $token");setRequestProperty("Accept","application/json")
            if(method=="POST") {setRequestProperty("X-CINVO-Google-Avatar","1");doOutput=true;setFixedLengthStreamingMode(0)}
        }
        try {
            if(method=="POST") c.outputStream.use { }
            val code=c.responseCode
            if(code !in 200..299) return@withContext code to null
            val text=c.inputStream.use { input ->
                val out=java.io.ByteArrayOutputStream();val buf=ByteArray(1024)
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=8192);out.write(buf,0,n)}
                out.toString("UTF-8")
            }
            code to JSONObject(text)
        } finally { c.disconnect() }
    }
    suspend fun restore() {
        busy=true;error=null
        try {
            val saved=withContext(Dispatchers.IO) {prefs().getString("session",null)} ?: return
            val (code,body)=request("GET",saved)
            if(code==401){withContext(Dispatchers.IO) {prefs().edit().remove("session").commit()};accessToken=null;profile=null;return}
            check(code==200 && body!=null)
            accessToken=saved;profile=CinvoProfile(body.getString("displayName"),body.getLong("expiresAt"))
        } catch(c:CancellationException) {throw c} catch(_:Exception) { if(profile?.expiresAt?.let { it<=System.currentTimeMillis()/1000L }==true){accessToken=null;profile=null};error="restore_failed" } finally {busy=false}
    }
    suspend fun signIn(activityContext:Context) {
        if(BuildConfig.RATING_GOOGLE_WEB_CLIENT_ID.isEmpty()){error="not_configured";return}
        busy=true;error=null
        try {
            val option=GetSignInWithGoogleOption.Builder(BuildConfig.RATING_GOOGLE_WEB_CLIENT_ID).build()
            val credRequest=GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential=CredentialManager.create(activityContext).getCredential(activityContext,credRequest).credential
            check(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            val idToken=GoogleIdTokenCredential.createFrom(credential.data).idToken
            val (code,body)=request("POST",idToken);check(code==200 && body!=null)
            val token=body.getString("session");check(token.matches(Regex("[A-Za-z0-9_-]{43}")))
            val saved=withContext(Dispatchers.IO) {prefs().edit().putString("session",token).commit()};check(saved)
            accessToken=token;profile=CinvoProfile(body.getString("displayName"),body.getLong("expiresAt"))
        } catch(c:CancellationException) {throw c}
          catch(_:androidx.credentials.exceptions.GetCredentialCancellationException) {error="cancelled"}
          catch(_:Exception) {error="login_failed"} finally {busy=false}
    }
    suspend fun signOut() {
        busy=true;error=null
        val token=accessToken
        var revoked=true
        try {if(token!=null) revoked=request("DELETE",token).first in 200..299} catch(c:CancellationException){throw c} catch(_:Exception) {revoked=false}
        try {withContext(Dispatchers.IO) {check(prefs().edit().remove("session").commit())}}catch(c:CancellationException){throw c}catch(_:Exception) {revoked=false}
        accessToken=null;profile=null;if(!revoked)error="logout_unconfirmed";busy=false
    }
}
