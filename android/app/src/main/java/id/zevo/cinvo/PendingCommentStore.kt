package id.zevo.cinvo

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

internal data class PendingComment(val id:String,val body:String)

internal interface CommentOutbox {
    fun load(provider:String,titleKey:String):PendingComment?
    fun save(provider:String,titleKey:String,comment:PendingComment)
    fun remove(provider:String,titleKey:String,expected:PendingComment)
}

/** Local durable outbox; never stores the CINVO session or payment credentials. */
internal class PendingCommentStore(context:Context):CommentOutbox {
    private val app=context.applicationContext
    companion object { private val lock=Any() }
    @Suppress("DEPRECATION")
    private fun prefs():android.content.SharedPreferences {
        val key=MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(app,"cinvo_pending_comments",key,EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    private fun key(provider:String,titleKey:String):String {
        val bytes=(provider+"\u0000"+titleKey).toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(bytes,Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }
    override fun load(provider:String,titleKey:String):PendingComment? = synchronized(lock) {
        val raw=prefs().getString(key(provider,titleKey),null) ?: return@synchronized null
        val obj=JSONObject(raw)
        val id=obj.getString("id");val body=obj.getString("body")
        require(id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")))
        require(body.isNotBlank() && body.length<=1000)
        PendingComment(id,body)
    }
    override fun save(provider:String,titleKey:String,comment:PendingComment) = synchronized(lock) {
        val existing=load(provider,titleKey)
        check(existing==null || existing==comment) { "A different comment is already pending" }
        val value=JSONObject().put("id",comment.id).put("body",comment.body).toString()
        check(prefs().edit().putString(key(provider,titleKey),value).commit())
    }
    override fun remove(provider:String,titleKey:String,expected:PendingComment) = synchronized(lock) {
        check(load(provider,titleKey)==expected) { "Pending comment changed" }
        check(prefs().edit().remove(key(provider,titleKey)).commit())
    }
}
