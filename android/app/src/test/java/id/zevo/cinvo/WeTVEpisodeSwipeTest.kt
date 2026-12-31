package id.zevo.cinvo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeTVEpisodeSwipeTest {
    @Test fun recognizesVerticalGesturesButNotControlOrHorizontalGestures() {
        assertEquals(1,weTVEpisodeSwipe(10f,-200f,400f,800f,1f))
        assertEquals(-1,weTVEpisodeSwipe(-10f,200f,400f,800f,1f))
        assertNull(weTVEpisodeSwipe(200f,-220f,400f,800f,1f))
        assertNull(weTVEpisodeSwipe(0f,-60f,400f,800f,1f))
        assertNull(weTVEpisodeSwipe(0f,-200f,790f,800f,1f))
        assertNull(weTVEpisodeSwipe(0f,-200f,20f,800f,1f))
    }
}
