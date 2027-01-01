package id.zevo.cinvo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Records a choice to leave checkout; it does not cancel the provider QR. */
internal suspend fun leaveCoinCheckout(session:String,id:String):JSONObject=withContext(Dispatchers.IO) {
    require(session.matches(Regex("[A-Za-z0-9_-]{43}")))
    val body=JSONObject().put("id",id).toString().toByteArray(Charsets.UTF_8)
    val c=(URL("https://cinvo.zevo.biz.id/api/v1/coin/orders/leave").openConnection() as HttpURLConnection).apply {
        requestMethod="POST";connectTimeout=10000;readTimeout=20000;instanceFollowRedirects=false;useCaches=false;doOutput=true
        setRequestProperty("Authorization","Bearer $session");setRequestProperty("Accept","application/json");setRequestProperty("Content-Type","application/json");setFixedLengthStreamingMode(body.size)
    }
    try {
        c.outputStream.use{it.write(body)}
        val status=c.responseCode
        val bytes=(if(status in 200..299)c.inputStream else c.errorStream)?.use{stream->
            val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(1024);while(true){val n=stream.read(buffer);if(n<0)break;check(out.size()+n<=8192);out.write(buffer,0,n)};out.toByteArray()
        } ?: ByteArray(0)
        val data=try{JSONObject(bytes.toString(Charsets.UTF_8))}catch(_:Exception){JSONObject()}
        if(status !in 200..299)throw CommunityApiException(status,data.optString("error",if(data.optString("status")=="PAID")"already_paid" else "unavailable"))
        check(data.optString("status")=="LEFT_IN_APP" && !data.optBoolean("providerCancellationConfirmed",true))
        data
    } finally {c.disconnect()}
}
