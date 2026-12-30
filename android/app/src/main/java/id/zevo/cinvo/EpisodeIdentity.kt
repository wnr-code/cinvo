package id.zevo.cinvo

// ShortMax's public metadata supplies a chapter number but not a chapter ID.
// ReelShort publishes a lowercase chapter id on its book page.
// Use these only as local UI keys; never claim a number is a source chapter ID.
internal fun episodeIdentity(provider: String, originalId: String?, number: Int): String? {
    if (number < 1) return null
    if (originalId != null && originalId.matches(Regex("[0-9]+"))) return originalId
    if (originalId != null && provider == "reelshort" && originalId.matches(Regex("[a-z0-9]{5,40}"))) return originalId
    return if (provider == "shortmax" && originalId == null) number.toString() else null
}
