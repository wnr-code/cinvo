package id.zevo.cinvo

internal fun matchesQuery(query: String, vararg fields: String): Boolean {
    val normalized = query.trim()
    return normalized.isEmpty() || fields.any { it.contains(normalized, ignoreCase = true) }
}
