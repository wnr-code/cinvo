package id.zevo.cinvo

import java.net.URI

internal class OfficialEpisodeNavigation(private val provider: String, initialUrl: String) {
    private var episode = identity(initialUrl)

    fun movedToEpisode(url: String): Boolean {
        val next = identity(url) ?: return false
        if (next == episode) return false
        episode = next
        return true
    }

    private fun identity(value: String): String? {
        val uri = try { URI(value) } catch (_: Exception) { return null }
        if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return null
        val path = uri.path ?: return null
        return when (provider) {
            "wetv" -> {
                if (uri.host != "wetv.vip") return null
                val match=Regex("^/(?:id/|en/)?(?:play|fullplay)/([a-z0-9]{8,40})/([a-z0-9]{8,40})(?:-[^/]*)?/?$",RegexOption.IGNORE_CASE).matchEntire(path) ?: return null
                match.groupValues[1].lowercase()+":"+match.groupValues[2].lowercase()
            }
            "reelshort" -> if (uri.host == "www.reelshort.com" && Regex("^/(?:id/)?episodes/episode-[0-9]+-[^/]{1,240}/?$",RegexOption.IGNORE_CASE).matches(path)) path.trimEnd('/').lowercase() else null
            "shortmax" -> if (uri.host == "www.shorttv.live" && Regex("^/(?:id/)?episode/[^/]{1,400}-[0-9]+/?$",RegexOption.IGNORE_CASE).matches(path)) path.trimEnd('/').lowercase() else null
            else -> null
        }
    }
}
