package id.zevo.cinvo

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PlaybackWindowTest {
    @get:Rule val compose = createComposeRule()
    @Test fun keepAwakeOnlyWhileWatchingAndPreserveExistingFlag() {
        val flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        var watching by mutableStateOf(false)
        lateinit var window: Window
        compose.setContent {
            window=(LocalContext.current as Activity).window
            KeepPlaybackScreenAwake(window,watching)
        }
        compose.runOnIdle { window.clearFlags(flag); watching=true }
        compose.runOnIdle { assertTrue(window.attributes.flags and flag != 0); watching=false }
        compose.runOnIdle { assertFalse(window.attributes.flags and flag != 0); window.addFlags(flag); watching=true }
        compose.runOnIdle { assertTrue(window.attributes.flags and flag != 0); watching=false }
        compose.runOnIdle { assertTrue(window.attributes.flags and flag != 0); window.clearFlags(flag) }
    }
}

@RunWith(AndroidJUnit4::class)
class PlaybackRotationTest {
    @Test fun rotationKeepsTheActivityAndPipRequiresEligibilityAndActivePlayback() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val original=AtomicReference<MainActivity>()
            scenario.onActivity { activity ->
                original.set(activity)
                activity.pipAllowed=false;activity.pipPlaying=true
                assertFalse(activity.tryEnterDonorPip())
                activity.pipAllowed=true;activity.pipPlaying=false
                assertFalse(activity.tryEnterDonorPip())
                activity.pipAllowed=false
                activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
            val deadline=SystemClock.elapsedRealtime()+15000
            var landscape=false
            while(!landscape && SystemClock.elapsedRealtime()<deadline) {
                scenario.onActivity { activity ->
                    assertSame("Rotation must not recreate the player Activity", original.get(), activity)
                    landscape=activity.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
                }
                if(!landscape)Thread.sleep(100)
            }
            assertTrue("The emulator did not rotate to landscape",landscape)
            scenario.onActivity { it.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
    }
}
