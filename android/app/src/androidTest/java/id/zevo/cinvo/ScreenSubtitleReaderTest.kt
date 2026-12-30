package id.zevo.cinvo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.mlkit.common.MlKitException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenSubtitleReaderTest {
    @Test fun copiesSurfaceAndTranslatesDetectedText() = runBlocking {
        val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
        val ready = java.util.concurrent.CountDownLatch(1)
        lateinit var surface: android.view.SurfaceView
        scenario.onActivity { activity ->
            surface = android.view.SurfaceView(activity)
            surface.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                override fun surfaceCreated(holder: android.view.SurfaceHolder) = Unit
                override fun surfaceDestroyed(holder: android.view.SurfaceHolder) = Unit
                override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                    val canvas = holder.lockCanvas() ?: return
                    try {
                        canvas.drawColor(Color.BLACK)
                        val paint = Paint().apply { color=Color.WHITE; textSize=64f; isAntiAlias=true }
                        canvas.drawText("GOOD MORNING", 30f, height * .8f, paint)
                    } finally { holder.unlockCanvasAndPost(canvas) }
                    ready.countDown()
                }
            })
            activity.setContentView(surface)
        }
        val reader = ScreenSubtitleReader("en")
        val translator = LocalCaptionTranslator("en", "id")
        try {
            assertTrue("Surface unavailable",ready.await(30,java.util.concurrent.TimeUnit.SECONDS))
            reader.prepare(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext)
            val detected = reader.read(surface)
            assertTrue("Surface text not recognized: $detected", detected.contains("GOOD",ignoreCase=true))
            translator.prepare(wifiOnly=false)
            val translated = translator.translate(detected)
            assertTrue(translated.isNotBlank())
            assertNotEquals(detected,translated)
        } finally { reader.close(); translator.close(); scenario.close() }
    }

    @Test fun recognizesTextFromTheLowerHalfOfVideoFrame() = runBlocking {
        val frame = Bitmap.createBitmap(720, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        canvas.drawColor(Color.BLACK)
        val paint = Paint().apply { color=Color.WHITE; textSize=64f; isAntiAlias=true }
        canvas.drawText("GOOD MORNING", 80f, 360f, paint)
        val reader = ScreenSubtitleReader("en")
        try {
            reader.prepare(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext)
            val text = withTimeout(180000) {
                while (true) {
                    try { return@withTimeout reader.readFrame(frame) }
                    catch (e: MlKitException) { if (e.errorCode != MlKitException.UNAVAILABLE) throw e; delay(3000) }
                }
                @Suppress("UNREACHABLE_CODE") ""
            }
            assertTrue("Text not detected: $text", text.contains("GOOD", ignoreCase=true))
        } finally { reader.close(); frame.recycle() }
    }
}
