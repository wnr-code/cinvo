package id.zevo.cinvo

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WhisperNativeTest {
    @Test fun nativeEngineLoadsAndRejectsMissingModel() {
        assertEquals(0L, WhisperNative.open("/does-not-exist/ggml-tiny.bin"))
    }
}
