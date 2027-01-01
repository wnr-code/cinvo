package id.zevo.cinvo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal class CommunityApiException(val status:Int,val code:String):Exception(code)

/** CINVO-only backend transport. Credentials remain in Authorization headers. */
internal object CinvoCommunityApi {
    private const val BASE="https://cinvo.zevo.biz.id"
    private suspend fun call(path:String,method:String,session:String,body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO) {
        require(path.startsWith("/api/v1/") && !path.contains("\r") && !path.contains("\n"))
        require(session.matches(Regex("[A-Za-z0-9_-]{43}")))
        val connection=(URL(BASE+path).openConnection() as HttpURLConnection).apply {
            requestMethod=method;connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false
            setRequestProperty("Authorization","Bearer $session");setRequestProperty("Accept","application/json")
        }
        try {
            if(body!=null){
                val bytes=body.toString().toByteArray(Charsets.UTF_8)
                check(bytes.size<=4096);connection.doOutput=true
                connection.setRequestProperty("Content-Type","application/json");connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use{it.write(bytes)}
            }
            val status=connection.responseCode
            val stream=if(status in 200..299)connection.inputStream else connection.errorStream
            val result=stream?.use { input ->
                val out=ByteArrayOutputStream();val buf=ByteArray(4096)
                while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=131072);out.write(buf,0,n)}
                out.toString("UTF-8")
            }.orEmpty()
            val json=try{JSONObject(result)}catch(_:Exception){JSONObject()}
            if(status !in 200..299)throw CommunityApiException(status,json.optString("error","unavailable"))
            json
        } finally {connection.disconnect()}
    }
    suspend fun wallet(session:String):JSONObject=call("/api/v1/coin/account","GET",session)
    suspend fun createOrder(session:String,id:String,pack:String):JSONObject=call("/api/v1/coin/orders","POST",session,JSONObject().put("id",id).put("package",pack))
    suspend fun orderStatus(session:String,id:String):JSONObject=call("/api/v1/coin/orders/status?id="+URLEncoder.encode(id,"UTF-8"),"GET",session)
    suspend fun myProfile(session:String):JSONObject=call("/api/v1/profile/me","GET",session)
    suspend fun saveProfile(session:String,name:String,cover:String):JSONObject=call("/api/v1/profile/me","PUT",session,JSONObject().put("displayName",name).put("coverId",cover))
    suspend fun badges(session:String):JSONObject=call("/api/v1/profile/badges","GET",session)
    suspend fun comments(session:String,provider:String?=null,titleKey:String?=null):JSONObject {
        require((provider==null)==(titleKey==null))
        val suffix=if(provider==null)"" else "?provider="+URLEncoder.encode(provider,"UTF-8")+"&title="+URLEncoder.encode(titleKey!!,"UTF-8")
        return call("/api/v1/comments"+suffix,"GET",session)
    }
    suspend fun postComment(session:String,id:String,provider:String,titleKey:String,body:String):JSONObject=
        call("/api/v1/comments","POST",session,JSONObject().put("id",id).put("provider",provider).put("titleKey",titleKey).put("body",body))
}
