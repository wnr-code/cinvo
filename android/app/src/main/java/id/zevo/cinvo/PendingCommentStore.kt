package id.zevo.cinvo

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

internal data class PendingComment(val id:String,val body:String)

/** Local durable outbox; never stores the CINVO session or payment credentials. */
internal class PendingCommentStore(context:Context) {
    private val app=context.applicationContext
    @Suppress("DEPRECATION")
    private fun prefs():android.content.SharedPreferences {
        val key=MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(app,"cinvo_pending_comments",key,EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    private fun key(provider:String,titleKey:String):String {
        val bytes=(provider+"\u0000"+titleKey).toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(bytes,Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }
    fun load(provider:String,titleKey:String):PendingComment? {
        val raw=prefs().getString(key(provider,titleKey),null) ?: return null
        val obj=JSONObject(raw)
        val id=obj.getString("id");val body=obj.getString("body")
        require(id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")))
        require(body.isNotBlank() && body.length<=1000)
        return PendingComment(id,body)
    }
    fun save(provider:String,titleKey:String,comment:PendingComment) {
        val value=JSONObject().put("id",comment.id).put("body",comment.body).toString()
        check(prefs().edit().putString(key(provider,titleKey),value).commit())
    }
    fun remove(provider:String,titleKey:String) { check(prefs().edit().remove(key(provider,titleKey)).commit()) }
}
