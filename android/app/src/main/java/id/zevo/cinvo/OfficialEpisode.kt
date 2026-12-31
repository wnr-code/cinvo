package id.zevo.cinvo

import java.net.URI

internal fun officialEpisodeUrl(provider: String, sourceUrl: String, seriesId: String, episodeId: String, number: Int): String? {
    if (number !in 1..10000 || sourceUrl.length > 1500) return null
    val source = try { URI(sourceUrl) } catch (_: Exception) { return null }
    if (source.scheme != "https" || source.userInfo != null || source.port != -1 || source.rawQuery != null || source.rawFragment != null) return null
    val path = source.path ?: return null
    return when (provider) {
        "shortmax" -> {
            if (source.host != "www.shorttv.live") return null
            val match = Regex("^/(?:id/)?drama/([^/\\\\?#%\\p{Cntrl}]{1,400})-([0-9]{1,30})/?$").matchEntire(path) ?: return null
            if (match.groupValues[2] != seriesId) return null
            val rawPath = source.rawPath.trimEnd('/').replaceFirst("/drama/", "/episode/")
            "https://www.shorttv.live$rawPath-$number"
        }
        "reelshort" -> {
            if (source.host != "www.reelshort.com") return null
            val match = Regex("^/(id/)?movie/([0-9a-f]{24})/?$", RegexOption.IGNORE_CASE).matchEntire(path) ?: return null
            if (!match.groupValues[2].equals(seriesId, ignoreCase=true) || !episodeId.matches(Regex("[a-z0-9]{5,40}", RegexOption.IGNORE_CASE))) return null
            val prefix = if (match.groupValues[1].isNotEmpty()) "/id" else ""
            "https://www.reelshort.com$prefix/episodes/episode-$number-show-$seriesId-$episodeId"
        }
        else -> null
    }
}

internal fun useOfficialEpisode(provider:String,locked:Boolean?,officialUrl:String?):Boolean = provider=="reelshort" && locked!=false && officialUrl!=null
