package id.zevo.cinvo

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class GlobalTrend(val provider:String,val id:String)
internal object GlobalTrending {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val lock=Any()
    private val patterns=mapOf("netshort" to "[0-9]{1,30}","flickreels" to "[0-9]{1,30}","moboreels" to "[0-9]{6,21}","sereal" to "[0-9]{9,21}","shortmax" to "[0-9]{1,30}","reelshort" to "[0-9a-fA-F]{24}","wetv" to "[a-zA-Z0-9]{8,40}")
    private fun valid(provider:String,id:String)=patterns[provider]?.let { id.matches(Regex(it)) }==true
    fun enabled(context:Context)=context.applicationContext.getSharedPreferences("cinvo_privacy",Context.MODE_PRIVATE).getBoolean("share_trending",true)
    fun setEnabled(context:Context,value:Boolean) {context.applicationContext.getSharedPreferences("cinvo_privacy",Context.MODE_PRIVATE).edit().putBoolean("share_trending",value).apply()}
    fun record(context:Context,provider:String,id:String) {
        if(!valid(provider,id) || !enabled(context))return
        val app=context.applicationContext
        val allowed=synchronized(lock) {
            val prefs=app.getSharedPreferences("cinvo_trending_throttle_v2",Context.MODE_PRIVATE)
            val key="$provider:$id";val now=System.currentTimeMillis();val last=prefs.getLong(key,0L)
            if(last>0 && now-last in 0 until 3600000L) false else {prefs.edit().putLong(key,now).apply();true}
        }
        if(!allowed)return
        scope.launch {
            if(!enabled(app))return@launch
            var connection:HttpURLConnection?=null
            try {
                connection=(URL("https://cinvo.zevo.biz.id/api/v1/trending/record").openConnection() as HttpURLConnection).apply {
                    requestMethod="POST";connectTimeout=5000;readTimeout=7000;instanceFollowRedirects=false;doOutput=true
                    setRequestProperty("Content-Type","application/json")
                }
                val data=JSONObject().put("provider",provider).put("id",id).toString().toByteArray(Charsets.UTF_8)
                connection.outputStream.use {it.write(data)}
                connection.responseCode
            } catch (_:Exception) {} finally {connection?.disconnect()}
        }
    }
    internal fun parse(payload:String):List<GlobalTrend> {
        val rows=JSONObject(payload).optJSONArray("items") ?: return emptyList()
        return (0 until minOf(rows.length(),50)).mapNotNull { i ->
            val row=rows.optJSONObject(i) ?: return@mapNotNull null
            val provider=row.optString("provider");val id=row.optString("originalId")
            if(valid(provider,id) && row.optLong("plays",0)>0) GlobalTrend(provider,id) else null
        }.distinctBy {it.provider+":"+it.id}
    }
    suspend fun load():List<GlobalTrend>? = withContext(Dispatchers.IO) {
        var connection:HttpURLConnection?=null
        try {
            connection=(URL("https://cinvo.zevo.biz.id/api/v1/trending").openConnection() as HttpURLConnection).apply {
                connectTimeout=5000;readTimeout=7000;instanceFollowRedirects=false;requestMethod="GET";setRequestProperty("Accept","application/json")
            }
            if(connection.responseCode!=200)return@withContext null
            val text=connection.inputStream.bufferedReader().use {it.readText()}
            if(text.length>50000)return@withContext null
            parse(text)
        }catch (_:Exception){null}finally{connection?.disconnect()}
    }
}
