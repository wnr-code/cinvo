package id.zevo.cinvo

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject

internal data class PendingCoinOrder(val id:String,val packageId:String)

/** One unresolved Coin order per device, stored before a payment request. */
internal class PendingCoinOrderStore(context:Context) {
    private val app=context.applicationContext
    companion object { private val lock=Any() }
    @Suppress("DEPRECATION")
    private fun prefs():android.content.SharedPreferences {
        val key=MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        return EncryptedSharedPreferences.create(app,"cinvo_pending_coin",key,EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }
    fun load():PendingCoinOrder? = synchronized(lock) {
        val raw=prefs().getString("order",null) ?: return@synchronized null
        val obj=JSONObject(raw);val id=obj.getString("id");val pack=obj.getString("package")
        require(id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")))
        require(pack in setOf("test","mini","basic","plus"))
        PendingCoinOrder(id,pack)
    }
    fun save(order:PendingCoinOrder) = synchronized(lock) {
        val existing=load()
        check(existing==null || existing==order) { "A different order is already pending" }
        require(order.id.matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")))
        require(order.packageId in setOf("test","mini","basic","plus"))
        check(prefs().edit().putString("order",JSONObject().put("id",order.id).put("package",order.packageId).toString()).commit())
    }
    fun remove(expected:PendingCoinOrder) = synchronized(lock) {
        check(load()==expected) { "Pending order changed" }
        check(prefs().edit().remove("order").commit())
    }
}
