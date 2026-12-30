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
    @Test fun wetvEpisodeIdIsUsedOnlyWhenPublished() {
        assertEquals("l4103rt0xw1", episodeIdentity("wetv", "l4103rt0xw1", 1))
        assertNull(episodeIdentity("wetv", "bad id", 1))
        assertNull(episodeIdentity("wetv", null, 1))
    }
    @Test fun reelshortChapterIdIsUsedOnlyWhenPublished() {
        assertEquals("1lt3lbe4xg", episodeIdentity("reelshort", "1lt3lbe4xg", 1))
        assertNull(episodeIdentity("reelshort", "Not-An-Id!", 1))
        assertNull(episodeIdentity("reelshort", null, 1))
    }
}
