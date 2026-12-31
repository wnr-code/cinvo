package id.zevo.cinvo

internal object WeTVDisplayMode {
    fun desktopUserAgent(mobileUserAgent: String): String? {
        val version=Regex("Chrome/([0-9]+(?:\\.[0-9]+){0,3})").find(mobileUserAgent)?.groupValues?.getOrNull(1) ?: return null
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }
}
