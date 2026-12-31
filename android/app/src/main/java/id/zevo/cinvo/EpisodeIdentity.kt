package id.zevo.cinvo




internal fun episodeIdentity(provider: String, originalId: String?, number: Int): String? {
    if (number < 1) return null
    if (originalId != null && originalId.matches(Regex("[0-9]+"))) return originalId
    if (originalId != null && provider in listOf("reelshort", "wetv") && originalId.matches(Regex("[a-z0-9]{5,40}"))) return originalId
    return if (provider == "shortmax" && originalId == null) number.toString() else null
}
