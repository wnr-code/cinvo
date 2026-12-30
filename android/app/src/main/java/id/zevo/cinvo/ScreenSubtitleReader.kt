package id.zevo.cinvo

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

internal class ScreenSubtitleReader(sourceLanguage: String) : AutoCloseable {
    private val recognizer: TextRecognizer = when(sourceLanguage) {
        "zh" -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        "ja" -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        "ko" -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        "en", "id" -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        else -> throw IllegalArgumentException("unsupported_script")
    }
    suspend fun read(surface: SurfaceView): String {
        val frame = copyVideoFrame(surface) ?: error("video_frame_unavailable")
        try { return readFrame(frame) } finally { frame.recycle() }
    }
    suspend fun readFrame(frame: Bitmap): String {
        val top = (frame.height * 0.5).toInt()
        val region = Bitmap.createBitmap(frame, 0, top, frame.width, frame.height - top)
        try {
            val text = withContext(NonCancellable) { recognizer.process(InputImage.fromBitmap(region, 0)).await().text.trim().take(1000) }
            currentCoroutineContext().ensureActive()
            return text
        } finally { if (region !== frame) region.recycle() }
    }
    override fun close() = recognizer.close()
}

internal suspend fun copyVideoFrame(surface: SurfaceView): Bitmap? = withContext(Dispatchers.Main.immediate) {
    if (surface.width <= 0 || surface.height <= 0 || !surface.holder.surface.isValid) return@withContext null
    val scale = minOf(1f, 720f / maxOf(surface.width, surface.height))
    val bitmap = Bitmap.createBitmap(maxOf(1, (surface.width * scale).toInt()), maxOf(1, (surface.height * scale).toInt()), Bitmap.Config.ARGB_8888)
    suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(surface, bitmap, { result ->
                if (!continuation.isActive || result != PixelCopy.SUCCESS) {
                    bitmap.recycle()
                    if (continuation.isActive) continuation.resume(null)
                } else continuation.resume(bitmap) { _, image, _ -> image?.recycle() }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) { bitmap.recycle(); if (continuation.isActive) continuation.resume(null) }
    }
}
