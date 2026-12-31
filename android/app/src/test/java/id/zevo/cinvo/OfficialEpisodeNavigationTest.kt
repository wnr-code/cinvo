package id.zevo.cinvo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialEpisodeNavigationTest {
    @Test fun detectsWeTVEpisodeChangesWithoutTreatingSlugsOrQueriesAsChanges() {
        val nav=OfficialEpisodeNavigation("wetv","https://wetv.vip/id/play/870uyol5lt02ide/a4102y7l6np-EP01")
        assertFalse(nav.movedToEpisode("https://wetv.vip/id/play/870uyol5lt02ide/a4102y7l6np?lang=id"))
        assertFalse(nav.movedToEpisode("https://evil.test/id/play/870uyol5lt02ide/t4102tkc4gf"))
        assertFalse(nav.movedToEpisode("https://wetv.vip/id/channel/10336"))
        assertTrue(nav.movedToEpisode("https://wetv.vip/id/play/870uyol5lt02ide/t4102tkc4gf-EP02"))
        assertFalse(nav.movedToEpisode("https://wetv.vip/id/play/870uyol5lt02ide/t4102tkc4gf"))
    }
    @Test fun detectsEpisodeNavigationForBothArchivedWebPlayers() {
        val reel=OfficialEpisodeNavigation("reelshort","https://www.reelshort.com/id/movie/6b2bb723fb1585af5c0f6de4")
        assertTrue(reel.movedToEpisode("https://www.reelshort.com/id/episodes/episode-1-show-6b2bb723fb1585af5c0f6de4-s9nc6lxdj4"))
        assertFalse(reel.movedToEpisode("https://www.reelshort.com/id/episodes/episode-1-show-6b2bb723fb1585af5c0f6de4-s9nc6lxdj4?x=2"))
        assertTrue(reel.movedToEpisode("https://www.reelshort.com/id/episodes/episode-2-show-6b2bb723fb1585af5c0f6de4-e3caftjci7"))
        val short=OfficialEpisodeNavigation("shortmax","https://www.shorttv.live/drama/example-123")
        assertTrue(short.movedToEpisode("https://www.shorttv.live/episode/example-123-1"))
        assertTrue(short.movedToEpisode("https://www.shorttv.live/episode/example-123-2"))
        assertFalse(short.movedToEpisode("https://www.shorttv.live.evil.test/episode/example-123-3"))
    }
}
