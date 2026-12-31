package id.zevo.cinvo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class WeeklyTrendItem(val entry:LibraryEntry,val plays:Int,val lastPlayed:Long)
internal class WeeklyTrending(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("cinvo_weekly_trending",Context.MODE_PRIVATE)
    private fun entries(now:Long):List<Pair<LibraryEntry,Long>> = try {
        val data=JSONArray(prefs.getString("events","[]"))
        (0 until minOf(data.length(),1000)).mapNotNull { i ->
            val o=data.optJSONObject(i) ?: return@mapNotNull null
            val time=o.optLong("time",0);val provider=o.optString("provider");val id=o.optString("id");val title=o.optString("title");val url=o.optString("source")
            if(time<now-7L*24*60*60*1000 || time>now || provider !in setOf("netshort","flickreels","moboreels","sereal","shortmax","reelshort","wetv") || id.isBlank() || id.length>100 || title.isBlank() || title.length>240 || !url.startsWith("https://") || url.length>500) null
            else LibraryEntry(provider,id,title,url,o.optString("cover").takeIf{it.startsWith("https://") && it.length<=1000}) to time
        }
    } catch (_:Exception) { emptyList() }
    @Synchronized fun record(entry:LibraryEntry,now:Long=System.currentTimeMillis()) {
        val data=JSONArray()
        (listOf(entry to now)+entries(now)).take(1000).forEach { (value,time) ->
            data.put(JSONObject().put("provider",value.provider).put("id",value.id).put("title",value.title).put("source",value.sourceUrl).put("cover",value.coverUrl ?: "").put("time",time))
        }
        prefs.edit().putString("events",data.toString()).apply()
    }
    fun ranked(now:Long=System.currentTimeMillis()):List<WeeklyTrendItem> = entries(now).groupBy { it.first.provider+":"+it.first.id }.values.map { group ->
        val latest=group.maxBy { it.second }
        WeeklyTrendItem(latest.first,group.size,latest.second)
    }.sortedWith(compareByDescending<WeeklyTrendItem>{it.plays}.thenByDescending{it.lastPlayed})
}
