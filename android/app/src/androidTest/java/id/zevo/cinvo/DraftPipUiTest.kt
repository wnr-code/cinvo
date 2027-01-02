package id.zevo.cinvo

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Isolated instrumentation: PiP changes the foreground activity on the device. */
class DraftPipUiTest {
    @Test fun pipRequestRequiresAllowedPlayingAndSupportedDevice() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(android.os.Build.VERSION.SDK_INT>=26 && context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.pipAllowed=false;activity.pipPlaying=true
                assertFalse("Non-donor must not enter PiP",activity.tryEnterDonorPip())
                activity.pipAllowed=true;activity.pipPlaying=false
                assertFalse("Paused player must not enter PiP",activity.tryEnterDonorPip())
                activity.pipAllowed=true;activity.pipPlaying=true
                assertTrue("Supported playing donor request should enter PiP",activity.tryEnterDonorPip())
            }
        }
    }
}
