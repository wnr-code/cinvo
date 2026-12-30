package id.zevo.cinvo

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

internal object WhisperSpeechModel {
    private const val EXPECTED_BYTES = 77691713L
    private const val URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/80da2d8/ggml-tiny.bin"
    fun installed(context: Context): Boolean = File(context.filesDir, "speech-models/${SpeechLanguage.AUTO.archive}").let {
        it.isFile && it.length() == EXPECTED_BYTES && File(it.path + ".sha256").takeIf(File::isFile)?.readText() == SpeechLanguage.AUTO.sha256
    }
    suspend fun prepare(context: Context, onProgress: (Long, Long) -> Unit): File = withContext(Dispatchers.IO) {
        val root = File(context.filesDir, "speech-models").apply { mkdirs() }
        val file = File(root, SpeechLanguage.AUTO.archive)
        if (installed(context)) return@withContext file
        val partial = File(root, file.name + ".partial")
        val marker = File(file.path + ".sha256")
        partial.delete()
        try {
            var url = java.net.URL(URL)
            var connection: HttpURLConnection? = null
            try {
                for (redirect in 0..5) {
                    check(url.protocol == "https" && url.userInfo == null && (url.port == -1 || url.port == 443))
                    check(url.host == "huggingface.co" || url.host.endsWith(".hf.co") || url.host.endsWith(".xethub.hf.co"))
                    val current = url.openConnection() as HttpURLConnection
                    current.instanceFollowRedirects = false; current.connectTimeout = 20000; current.readTimeout = 30000
                    val status = current.responseCode
                    if (status in 300..399) {
                        val location = current.getHeaderField("Location") ?: error("model_redirect_missing")
                        val next = java.net.URL(url, location)
                        current.disconnect(); url = next
                    } else { check(status == 200); connection = current; break }
                }
                val conn = connection ?: error("model_redirect_limit")
                val digest = MessageDigest.getInstance("SHA-256")
                var count = 0L
                var last = 0L
                conn.inputStream.use { input -> partial.outputStream().use { output ->
                    val buffer = ByteArray(32768)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer); if (n < 0) break
                        count += n; check(count <= EXPECTED_BYTES)
                        output.write(buffer, 0, n); digest.update(buffer, 0, n)
                        if (count - last >= 262144 || count == EXPECTED_BYTES) { onProgress(count, EXPECTED_BYTES); last = count }
                    }
                } }
                check(count == EXPECTED_BYTES)
                val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                check(hash == SpeechLanguage.AUTO.sha256)
                marker.delete(); file.delete(); check(partial.renameTo(file))
                marker.writeText(hash)
                file
            } finally { connection?.disconnect() }
        } finally { partial.delete() }
    }
}
