package id.zevo.cinvo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeTVQualityTest {
    @Test fun onlyExplicit720ChangesTheDefault() {
        assertEquals("480",WeTVQuality.preference(""))
        assertEquals("480",WeTVQuality.preference("1080"))
        assertEquals("480",WeTVQuality.preference("auto"))
        assertEquals("720",WeTVQuality.preference("720"))
        assertTrue(WeTVQuality.documentScript("480").contains("'txp-history-definition','hd'"))
        assertTrue(WeTVQuality.documentScript("720").contains("'txp-history-definition','shd'"))
    }
}
