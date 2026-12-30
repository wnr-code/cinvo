package id.zevo.cinvo

import org.junit.Assert.*
import org.junit.Test

class CaptionTimelineTest {
    @Test fun correctBoundariesAndSeek() {
        val t = CaptionTimeline(); val session = t.reset()
        assertTrue(t.add(session, GeneratedCaption(1000, 2000, "  Halo  ")))
        assertNull(t.at(999)); assertEquals("Halo", t.at(1000)?.text)
        assertEquals("Halo", t.at(1999)?.text); assertNull(t.at(2000))
        assertEquals("Halo", t.at(1500)?.text)
    }
    @Test fun staleSessionCannotLeakIntoAnotherEpisode() {
        val t = CaptionTimeline(); val a = t.reset()
        t.add(a, GeneratedCaption(0, 1000, "Lama")); val b = t.reset()
        assertNull(t.at(100)); assertFalse(t.add(a, GeneratedCaption(0, 1000, "Terlambat")))
        assertTrue(t.add(b, GeneratedCaption(0, 1000, "Baru"))); assertEquals("Baru", t.at(100)?.text)
    }
    @Test fun rejectsInvalidAndBoundsMemory() {
        val t = CaptionTimeline(2); val s = t.reset()
        assertFalse(t.add(s, GeneratedCaption(-1, 10, "a")))
        assertFalse(t.add(s, GeneratedCaption(0, 0, "a")))
        assertFalse(t.add(s, GeneratedCaption(0, 1, "  ")))
        assertFalse(t.add(s, GeneratedCaption(0, 1, "x".repeat(1001))))
        t.add(s, GeneratedCaption(0, 10, "a")); t.add(s, GeneratedCaption(10, 20, "b")); t.add(s, GeneratedCaption(20, 30, "c"))
        assertNull(t.at(0)); assertEquals("b", t.at(10)?.text); assertEquals("c", t.at(20)?.text)
    }
    @Test fun handlesReplacementAndOverlaps() {
        val t = CaptionTimeline(); val s = t.reset()
        t.add(s, GeneratedCaption(0, 30, "first")); t.add(s, GeneratedCaption(10, 20, "second"))
        t.add(s, GeneratedCaption(10, 20, "updated"))
        assertEquals("updated", t.at(15)?.text); assertEquals("first", t.at(25)?.text)
    }
}
