package id.zevo.cinvo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameWatchdogTest {
    @Test fun warningOnlyAfterActivePlaybackAndClearsOnFrame() {
        val watchdog = FrameWatchdog(secondsBeforeWarning = 3)
        assertFalse(watchdog.tick(false, true, false))
        assertFalse(watchdog.tick(true, false, false))
        assertFalse(watchdog.tick(true, true, false))
        assertFalse(watchdog.tick(true, true, false))
        assertTrue(watchdog.tick(true, true, false))
        assertFalse(watchdog.tick(true, true, true))
        assertFalse(watchdog.tick(true, true, false))
    }
}
