package id.zevo.cinvo

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext


internal suspend fun transcribeEpisodeAudio(
    mediaUrl: String,
    modelDir: File,
    engine: SpeechLanguage = SpeechLanguage.ENGLISH,
    spokenLanguage: String = "auto",
    onSpeech: suspend (SpeechResult) -> Unit
) = withContext(Dispatchers.IO) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    var recognizer: SpeechRecognizer? = null
    try {
        extractor.setDataSource(mediaUrl, emptyMap())
        val index = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("audio_track_unavailable")
        extractor.selectTrack(index)
        val format = extractor.getTrackFormat(index)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: error("audio_format_unavailable")
        val decoder = MediaCodec.createDecoderByType(mime).also { codec = it }
        decoder.configure(format, null, null, 0); decoder.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false; var outputDone = false
        var channels = 0; var sampleRate = 0; var encoding = AudioFormat.ENCODING_PCM_16BIT
        var originMs: Long? = null
        while (!outputDone) {
            coroutineContext.ensureActive()
            if (!inputDone) {
                val inputId = decoder.dequeueInputBuffer(10_000)
                if (inputId >= 0) {
                    val input = decoder.getInputBuffer(inputId) ?: error("audio_decode_failed")
                    input.clear()
                    val count = extractor.readSampleData(input, 0)
                    if (count < 0) {
                        decoder.queueInputBuffer(inputId, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        val timeUs = extractor.sampleTime.coerceAtLeast(0)
                        check(timeUs <= 3_600_000_000L) { "episode_too_long" }
                        decoder.queueInputBuffer(inputId, 0, count, timeUs, 0)
                        extractor.advance()
                    }
                }
            }
            when (val outId = decoder.dequeueOutputBuffer(info, 10_000)) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val outFormat = decoder.outputFormat
                    channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    encoding = if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                    check(channels in 1..8 && sampleRate in 16000..48000 && encoding in listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_FLOAT)) { "audio_format_unsupported" }
                    check(recognizer == null) { "audio_format_changed" }
                    recognizer = if (engine == SpeechLanguage.AUTO) WhisperSpeechRecognizer(modelDir, sampleRate, spokenLanguage) else OfflineSpeechRecognizer(modelDir, sampleRate)
                }
                in 0..Int.MAX_VALUE -> {
                    try {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val audio = recognizer ?: error("audio_format_unavailable")
                            val buffer = decoder.getOutputBuffer(outId) ?: error("audio_decode_failed")
                            buffer.position(info.offset); buffer.limit(info.offset + info.size); buffer.order(ByteOrder.nativeOrder())
                            val bytesPerSample = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val frames = info.size / (channels * bytesPerSample)
                            check(frames <= 262144) { "audio_buffer_too_large" }
                            val mono = ShortArray(frames)
                            for (frame in 0 until frames) {
                                var sum = 0.0
                                repeat(channels) { sum += if (bytesPerSample == 4) buffer.float.coerceIn(-1f, 1f) * 32767.0 else buffer.short.toDouble() }
                                mono[frame] = (sum / channels).toInt().coerceIn(-32768, 32767).toShort()
                            }
                            if (originMs == null) originMs = (info.presentationTimeUs / 1000).coerceAtLeast(0)
                            audio.accept(mono).forEach { onSpeech(it.copy(startMs = it.startMs + originMs!!, endMs = it.endMs + originMs!!)) }
                        }
                        outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    } finally { decoder.releaseOutputBuffer(outId, false) }
                }
            }
        }
        recognizer?.finish()?.forEach { onSpeech(it.copy(startMs = it.startMs + (originMs ?: 0), endMs = it.endMs + (originMs ?: 0))) }
    } finally {
        recognizer?.close()
        try { codec?.stop() } catch (_: Exception) { }
        codec?.release(); extractor.release()
    }
}
