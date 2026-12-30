package id.zevo.cinvo

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/** Fixed, hash-pinned official model archives. No video data is sent with these downloads. */
internal enum class SpeechLanguage(val archive: String, val sha256: String) {
    ENGLISH("vosk-model-small-en-us-0.15", "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
    CHINESE("vosk-model-small-cn-0.22", "3af8b0e7e0f835ae9d414ce5df580237a3cfb08d586c9fbbb0f7ff29ad5b14ba")
}

internal object OfflineSpeechModel {
    private val mutex = Mutex()
    private const val MAX_ZIP_BYTES = 60_000_000L
    private const val MAX_EXPANDED_BYTES = 250_000_000L
    private const val MAX_FILES = 250

    /** Must be called only after explicit user action; incomplete installs are never marked ready. */
    suspend fun prepare(context: Context, language: SpeechLanguage, onProgress: (Long, Long) -> Unit = { _, _ -> }): File = mutex.withLock {
        withContext(Dispatchers.IO) {
            val root = File(context.filesDir, "speech-models").apply { mkdirs() }
            val installed = File(root, language.archive)
            val marker = File(installed, ".installed-sha256")
            if (marker.isFile && marker.readText() == language.sha256 && File(installed, "am/final.mdl").isFile) return@withContext installed
            val archive = File(root, language.archive + ".partial.zip")
            val tmp = File(root, language.archive + ".partial")
            tmp.deleteRecursively(); archive.delete()
            try {
                val connection = URL("https://alphacephei.com/vosk/models/${language.archive}.zip").openConnection() as HttpURLConnection
                connection.connectTimeout = 20000; connection.readTimeout = 30000; connection.instanceFollowRedirects = false
                try {
                    check(connection.responseCode == 200) { "model_download_failed" }
                    val digest = MessageDigest.getInstance("SHA-256")
                    val total = connection.contentLengthLong.coerceAtLeast(0L)
                    var lastReported = 0L
                    var count = 0L
                    connection.inputStream.use { input -> archive.outputStream().use { output ->
                        val buffer = ByteArray(32768)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer); if (n < 0) break
                            count += n; check(count <= MAX_ZIP_BYTES) { "model_too_large" }
                            digest.update(buffer, 0, n); output.write(buffer, 0, n)
                            if(count-lastReported >= 262144 || (total>0 && count==total)) { onProgress(count,total);lastReported=count }
                        }
                    } }
                    val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                    check(actual == language.sha256) { "model_integrity_error" }
                } finally { connection.disconnect() }
                check(tmp.mkdirs())
                var bytes = 0L; var files = 0
                ZipInputStream(archive.inputStream().buffered()).use { zip ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val entry = zip.nextEntry ?: break
                        val prefix = language.archive + "/"
                        check(entry.name == language.archive + "/" || entry.name.startsWith(prefix)) { "invalid_model_archive" }
                        val relative = entry.name.removePrefix(prefix)
                        if (entry.name == prefix) continue
                        val out = File(tmp, relative)
                        check(out.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) { "invalid_model_path" }
                        if (entry.isDirectory) { check(out.isDirectory || out.mkdirs()); continue }
                        files++; check(files <= MAX_FILES) { "model_too_many_files" }
                        out.parentFile?.let { check(it.isDirectory || it.mkdirs()) }
                        out.outputStream().use { target ->
                            val buffer = ByteArray(32768)
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = zip.read(buffer); if (n < 0) break
                                bytes += n; check(bytes <= MAX_EXPANDED_BYTES) { "model_expanded_too_large" }
                                target.write(buffer, 0, n)
                            }
                        }
                    }
                }
                check(File(tmp, "am/final.mdl").isFile) { "invalid_model_archive" }
                File(tmp, ".installed-sha256").writeText(language.sha256)
                installed.deleteRecursively(); check(tmp.renameTo(installed)) { "model_install_failed" }
                installed
            } finally { archive.delete(); tmp.deleteRecursively() }
        }
    }
}

/** Consumes sequential 16-bit mono PCM frames; callers must serialize access and close it. */
internal class OfflineSpeechRecognizer(modelDir: File, private val sampleRate: Int = 16000) : AutoCloseable {
    private val model = Model(modelDir.absolutePath)
    private fun newRecognizer() = Recognizer(model, sampleRate.toFloat()).also { it.setWords(true) }
    private var recognizer = try { newRecognizer() } catch (e: Exception) { model.close(); throw e }
    private var totalFrames = 0L
    private var segmentStart = 0L
    private val segmentFrames = sampleRate * 3

    /** Short independent windows bound native recognizer state. Captions can split at window boundaries. */
    fun accept(pcm: ShortArray): List<SpeechResult> {
        val result = mutableListOf<SpeechResult>()
        var offset = 0
        while (offset < pcm.size) {
            val remaining = segmentFrames - (totalFrames - segmentStart).toInt()
            val count = minOf(remaining, pcm.size - offset)
            val chunk = pcm.copyOfRange(offset, offset + count)
            if (recognizer.acceptWaveForm(chunk, chunk.size)) parse(recognizer.result)?.let(result::add)
            offset += count; totalFrames += count
            if (totalFrames - segmentStart == segmentFrames.toLong()) {
                parse(recognizer.finalResult)?.let(result::add)
                recognizer.close()
                segmentStart = totalFrames
                recognizer = newRecognizer()
            }
        }
        return result
    }
    fun finish(): SpeechResult? = parse(recognizer.finalResult)
    override fun close() { try { recognizer.close() } finally { model.close() } }

    private fun parse(json: String): SpeechResult? {
        val obj = JSONObject(json)
        val words = obj.optJSONArray("result") ?: return null
        val text = obj.optString("text").trim()
        if (text.isEmpty() || words.length() == 0) return null
        val first = words.optJSONObject(0) ?: return null
        val last = words.optJSONObject(words.length() - 1) ?: return null
        val start = first.optDouble("start", -1.0); val end = last.optDouble("end", -1.0)
        if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start || end > 36000) return null
        val base = segmentStart * 1000 / sampleRate
        return SpeechResult(base + (start * 1000).toLong(), base + (end * 1000).toLong(), text)
    }
}
internal data class SpeechResult(val startMs: Long, val endMs: Long, val text: String)
