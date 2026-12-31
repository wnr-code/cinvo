package id.zevo.cinvo

import org.junit.Assert.*
import org.junit.Test

class WeTVDisplayModeTest {
    @Test fun desktopAgentRetainsInstalledChromiumVersionWithoutMobileMarker() {
        val result=WeTVDisplayMode.desktopUserAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.6778.81 Mobile Safari/537.36")
        assertTrue(result!!.contains("Chrome/131.0.6778.81"))
        assertFalse(result.contains("Mobile"))
        assertFalse(result.contains("Android"))
    }
    @Test fun missingChromiumVersionDoesNotInventOne() {
        assertNull(WeTVDisplayMode.desktopUserAgent("unknown"))
    }
}
