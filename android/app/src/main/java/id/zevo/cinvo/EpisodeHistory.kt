package id.zevo.cinvo

import android.content.Context

internal class EpisodeHistory(context:Context) {
    private val prefs=context.applicationContext.getSharedPreferences("cinvo_episode_history",Context.MODE_PRIVATE)
    fun started(provider:String,series:String):Set<String> = prefs.getStringSet("$provider:$series",emptySet())?.toSet() ?: emptySet()
    fun last(provider:String,series:String):String? = prefs.getString("last:$provider:$series",null)
    @Synchronized fun record(provider:String,series:String,episode:String) {
        if(provider.isBlank() || series.isBlank() || episode.isBlank()) return
        val key="$provider:$series"
        val values=started(provider,series)+episode
        prefs.edit().putStringSet(key,values).putString("last:$key",episode).apply()
    }
}
