package id.zevo.cinvo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class OfficialEpisodeTest {
    @Test fun constructsOfficialShortmaxEpisodeWithSameIdentity() {
        val url="https://www.shorttv.live/id/drama/dubbingmenghilang-di-laut-68989"
        assertEquals("https://www.shorttv.live/id/episode/dubbingmenghilang-di-laut-68989-3", officialEpisodeUrl("shortmax",url,"68989","3",3))
        assertNull(officialEpisodeUrl("shortmax",url,"123","3",3))
        assertNull(officialEpisodeUrl("shortmax",url,"68989","0",0))
        assertNull(officialEpisodeUrl("shortmax",url.replace("www.shorttv.live","evil.test"),"68989","3",3))
        assertNull(officialEpisodeUrl("shortmax",url+"?x=1","68989","3",3))
        assertNull(officialEpisodeUrl("shortmax","https://www.shorttv.live/id/drama/a%2Fb-68989","68989","3",3))
    }
    @Test fun constructsOnlyOfficialReelshortEpisodeWithValidatedIds() {
        val id="6b2bb723fb1585af5c0f6de4"
        val url="https://www.reelshort.com/id/movie/$id"
        assertEquals("https://www.reelshort.com/id/episodes/episode-1-show-$id-s9nc6lxdj4",officialEpisodeUrl("reelshort",url,id,"s9nc6lxdj4",1))
        assertNull(officialEpisodeUrl("reelshort",url,id,"../escape",1))
        assertNull(officialEpisodeUrl("reelshort",url,id,"s9nc6lxdj4",10001))
        assertNull(officialEpisodeUrl("reelshort",url,"0123456789abcdef01234567","s9nc6lxdj4",1))
        assertNull(officialEpisodeUrl("reelshort",url.replace("www.reelshort.com","evil.test"),id,"s9nc6lxdj4",1))
    }
    @Test fun unknownAndLockedReelshortEpisodesOpenOfficialPlayerWithoutAssumingAccess() {
        val url="https://www.reelshort.com/id/episodes/example"
        assertTrue(useOfficialEpisode("reelshort",null,url))
        assertTrue(useOfficialEpisode("reelshort",true,url))
        assertFalse(useOfficialEpisode("reelshort",false,url))
        assertFalse(useOfficialEpisode("reelshort",null,null))
        assertFalse(useOfficialEpisode("shortmax",null,url))
    }
}
