package id.zevo.cinvo

import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    @Test fun emptyQueryShowsAll() = assertTrue(matchesQuery("   ", "Moonlit Promise"))
    @Test fun caseInsensitiveAndTrimmed() = assertTrue(matchesQuery("  tokYO  ", "Tokyo in Spring"))
    @Test fun checksGenreToo() = assertTrue(matchesQuery("drama", "After the Rain", "Drama"))
    @Test fun unmatchedQueryIsRejected() = assertFalse(matchesQuery("Thailand", "Korea", "Romansa"))
}
