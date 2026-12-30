package id.zevo.cinvo

internal object WhisperNative {
    init { System.loadLibrary("cinvo_speech") }
    external fun open(path: String): Long
    external fun close(ptr: Long)
    external fun transcribe(ptr: Long, samples: FloatArray, language: String): Array<String>?
}
