package id.zevo.cinvo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinvoProviderAccessTest {
    @Test fun guestCanOnlyOpenMoboReels() {
        assertFalse(cinvoProviderLocked("moboreels",false))
        listOf("wetv","reelshort","shortmax","netshort","flickreels","sereal").forEach { assertTrue(cinvoProviderLocked(it,false)) }
    }
    @Test fun verifiedCinvoAccountUnlocksSupportedSources() {
        listOf("moboreels","wetv","reelshort","shortmax","netshort","flickreels","sereal").forEach { assertFalse(cinvoProviderLocked(it,true)) }
    }
}
