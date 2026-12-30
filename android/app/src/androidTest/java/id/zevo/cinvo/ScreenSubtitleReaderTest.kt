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
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenSubtitleReaderTest {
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
