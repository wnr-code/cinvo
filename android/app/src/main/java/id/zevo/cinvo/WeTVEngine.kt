package id.zevo.cinvo

import java.net.URI

internal data class WeTVPlaybackState(val source: String, val status: String, val width: Int, val height: Int, val ready: Int, val error: Int, val subtitleTracks: Int, val activeSubtitles: Int)

internal object WeTVEngine {
    fun validPage(value: String): Boolean {
        if (value.length > 2000) return false
        val uri = try { URI(value) } catch (_: Exception) { return false }
        val path = uri.path ?: return false
        return uri.scheme == "https" && uri.host == "wetv.vip" && uri.userInfo == null && uri.port == -1 && uri.fragment == null && Regex("^/(?:id/|en/)?(?:play|fullplay)/[a-z0-9]{8,40}(?:/[^/]{1,200})?/?$", RegexOption.IGNORE_CASE).matches(path)
    }

    fun parseSnapshot(raw: String?): WeTVPlaybackState? {
        val parts = raw?.removeSurrounding("\"")?.split('|') ?: return null
        if (parts.size != 8 || parts[0] !in setOf("none", "blob", "https", "other") || parts[1] !in setOf("missing", "loading", "playing", "paused", "ended", "error")) return null
        val numbers = parts.drop(2).map { it.toIntOrNull() ?: return null }
        if (numbers[0] !in 0..16384 || numbers[1] !in 0..16384 || numbers[2] !in 0..4 || numbers[3] !in 0..4 || numbers[4] !in 0..1000 || numbers[5] !in 0..numbers[4]) return null
        return WeTVPlaybackState(parts[0], parts[1], numbers[0], numbers[1], numbers[2], numbers[3], numbers[4], numbers[5])
    }

    val snapshotScript = """(() => { const v=document.querySelector('video'); if(!v)return 'none|missing|0|0|0|0|0|0'; const src=v.currentSrc||''; const kind=src.startsWith('blob:')?'blob':src.startsWith('https:')?'https':src?'other':'none'; const state=v.error?'error':v.ended?'ended':v.paused?'paused':v.readyState<2?'loading':'playing'; const tracks=Array.from(v.textTracks||[]); return [kind,state,v.videoWidth||0,v.videoHeight||0,v.readyState||0,v.error?.code||0,tracks.length,tracks.filter(t=>t.mode==='showing').length].join('|'); })()"""
}
