package id.zevo.cinvo

// ShortMax's public metadata supplies a chapter number but not a chapter ID.
// Use the number only as a local UI key; never claim it is a source chapter ID.
internal fun episodeIdentity(provider: String, originalId: String?, number: Int): String? {
    if (number < 1) return null
    if (originalId != null && originalId.matches(Regex("[0-9]+"))) return originalId
    return if (provider == "shortmax" && originalId == null) number.toString() else null
}
