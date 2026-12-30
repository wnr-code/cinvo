package id.zevo.cinvo

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GeneratedCaptionTranslatorTest {
    @Test fun addsTranslationAtOriginalTimes() = runBlocking {
        val timeline = CaptionTimeline(); val session = timeline.reset()
        val translator = GeneratedCaptionTranslator(timeline) { "  Selamat pagi  " }
        assertTrue(translator.accept(session, 500, 1700, "Good morning"))
        assertEquals("Selamat pagi", timeline.at(500)?.text)
        assertNull(timeline.at(1700))
    }
    @Test fun dropsLateResultAfterEpisodeChanges() = runBlocking {
        val timeline = CaptionTimeline(); val session = timeline.reset()
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val translator = GeneratedCaptionTranslator(timeline) { entered.complete(Unit); release.await(); "Lama" }
        val pending = async { translator.accept(session, 0, 1000, "Old") }
        entered.await(); timeline.reset(); release.complete(Unit)
        assertFalse(pending.await()); assertNull(timeline.at(0))
    }
    @Test fun rejectsBadInputBeforeInferenceAndEmptyResult() = runBlocking {
        val timeline = CaptionTimeline(); val session = timeline.reset(); var calls = 0
        val translator = GeneratedCaptionTranslator(timeline) { calls++; "  " }
        assertFalse(translator.accept(session, 0, 0, "hello"))
        assertFalse(translator.accept(session, 0, 100, ""))
        assertEquals(0, calls)
        assertFalse(translator.accept(session, 0, 100, "hello")); assertNull(timeline.at(50))
    }
}
