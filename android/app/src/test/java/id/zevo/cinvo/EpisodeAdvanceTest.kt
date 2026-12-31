package id.zevo.cinvo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeAdvanceTest {
    @Test fun advancesOnlyFromCurrentSettledPage() {
        assertEquals(2, nextEpisodePage(1, 1, 1, 4, false))
        assertNull(nextEpisodePage(1, 2, 2, 4, false))
        assertNull(nextEpisodePage(1, 1, 2, 4, false))
        assertNull(nextEpisodePage(1, 1, 1, 4, true))
    }
    @Test fun doesNotAdvancePastLastOrInvalidPage() {
        assertNull(nextEpisodePage(3, 3, 3, 4, false))
        assertNull(nextEpisodePage(-1, -1, -1, 4, false))
        assertNull(nextEpisodePage(0, 0, 0, 0, false))
    }
}
