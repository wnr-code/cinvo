package id.zevo.cinvo

import android.os.Handler
import android.os.Looper
import android.webkit.WebView

internal class WeTVMonitor(private val onState: (WeTVPlaybackState) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var view: WebView? = null
    private var generation = 0
    private val poll = object : Runnable {
        override fun run() {
            val target = view ?: return
            val current = generation
            target.evaluateJavascript(WeTVEngine.snapshotScript) { result ->
                if (generation == current && view === target) WeTVEngine.parseSnapshot(result)?.let(onState)
            }
            handler.postDelayed(this, 5000)
        }
    }
    fun start(target: WebView) {
        stop()
        view = target
        handler.post(poll)
    }
    fun stop() {
        generation++
        handler.removeCallbacks(poll)
        view = null
    }
}
