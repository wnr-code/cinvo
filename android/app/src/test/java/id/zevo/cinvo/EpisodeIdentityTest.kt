package id.zevo.cinvo

import org.junit.Assert.*
import org.junit.Test

class EpisodeIdentityTest {
    @Test fun shortmaxNumberIsOnlyALocalKeyWhenSourceIdMissing() {
        assertEquals("8", episodeIdentity("shortmax", null, 8))
        assertNull(episodeIdentity("shortmax", null, 0))
        assertNull(episodeIdentity("shortmax", "bogus", 8))
    }
    @Test fun otherProvidersStillRequireRealSourceId() {
        assertEquals("181419", episodeIdentity("flickreels", "181419", 10))
        assertNull(episodeIdentity("flickreels", null, 10))
        assertNull(episodeIdentity("netshort", null, 1))
    }
}
