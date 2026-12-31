package id.zevo.cinvo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeTVEngineTest {
    @Test fun validatesOfficialEpisodePagesWithoutAcceptingOtherHosts() {
        assertTrue(WeTVEngine.validPage("https://wetv.vip/id/play/vtj6oydkwttx1pa/g4103s8wz5f"))
        assertTrue(WeTVEngine.validPage("https://wetv.vip/en/fullplay/vtj6oydkwttx1pa"))
        assertFalse(WeTVEngine.validPage("https://wetv.vip.evil.test/id/play/vtj6oydkwttx1pa"))
        assertFalse(WeTVEngine.validPage("https://wetv.vip@evil.test/id/play/vtj6oydkwttx1pa"))
        assertFalse(WeTVEngine.validPage("http://wetv.vip/id/play/vtj6oydkwttx1pa"))
        assertFalse(WeTVEngine.validPage("https://wetv.vip/id/play/vtj6oydkwttx1pa/../other"))
    }
    @Test fun parsesOnlyBoundedAndAnonymousPlayerState() {
        val state=WeTVEngine.parseSnapshot("\"blob|playing|720|1280|4|0|2|1\"")!!
        assertEquals("blob",state.source)
        assertEquals("playing",state.status)
        assertEquals(1,state.activeSubtitles)
        assertNull(WeTVEngine.parseSnapshot("\"blob|playing|720|1280|4|0|1|2\""))
        assertNull(WeTVEngine.parseSnapshot("\"https://secret.test|playing|720|1280|4|0|0|0\""))
        assertNull(WeTVEngine.parseSnapshot("\"blob|error|720|1280|4|999|0|0\""))
        assertNull(WeTVEngine.parseSnapshot(null))
    }
}
