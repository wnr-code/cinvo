package id.zevo.cinvo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Private, device-only metadata. Never stores video URLs, audio, transcripts, or account data. */
internal data class LibraryEntry(val provider:String, val id:String, val title:String, val sourceUrl:String, val coverUrl:String?, val episode:Int = 0)
internal class LocalLibrary(context:Context) {
    private val prefs = context.applicationContext.getSharedPreferences("cinvo_library",Context.MODE_PRIVATE)
    fun read(key:String): List<LibraryEntry> {
        require(key=="saved" || key=="history")
        return try {
            val data=JSONArray(prefs.getString(key,"[]")); (0 until minOf(data.length(),100)).mapNotNull { i ->
                val o=data.optJSONObject(i) ?: return@mapNotNull null
                val provider=o.optString("provider");val id=o.optString("id");val title=o.optString("title");val source=o.optString("source")
                if(provider !in setOf("netshort","flickreels","moboreels","sereal","shortmax","reelshort") || id.isBlank() || id.length>100 || title.isBlank() || title.length>240 || !source.startsWith("https://") || source.length>500) return@mapNotNull null
                LibraryEntry(provider,id,title,source,o.optString("cover").takeIf{it.startsWith("https://")&&it.length<=1000},o.optInt("episode").coerceIn(0,10000))
            }.distinctBy { it.provider+":"+it.id }
        } catch (_:Exception) { emptyList() }
    }
    @Synchronized fun add(key:String,entry:LibraryEntry) {
        val entries=(listOf(entry)+read(key).filterNot{it.provider==entry.provider&&it.id==entry.id}).take(100)
        val array=JSONArray();entries.forEach { e -> array.put(JSONObject().put("provider",e.provider).put("id",e.id).put("title",e.title).put("source",e.sourceUrl).put("cover",e.coverUrl ?: "").put("episode",e.episode)) }
        prefs.edit().putString(key,array.toString()).apply()
    }
    @Synchronized fun remove(key:String,provider:String,id:String) {
        val entries=read(key).filterNot{it.provider==provider&&it.id==id}
        val array=JSONArray();entries.forEach { e -> array.put(JSONObject().put("provider",e.provider).put("id",e.id).put("title",e.title).put("source",e.sourceUrl).put("cover",e.coverUrl ?: "").put("episode",e.episode)) }
        prefs.edit().putString(key,array.toString()).apply()
    }
}
