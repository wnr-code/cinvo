package id.zevo.cinvo



internal class FrameWatchdog(private val secondsBeforeWarning: Int = 30) {
    private var waitingSeconds = 0
    fun tick(foreground: Boolean, playbackRequested: Boolean, renderedFrame: Boolean): Boolean {
        if (renderedFrame) { waitingSeconds = 0; return false }
        if (foreground && playbackRequested) waitingSeconds++
        return waitingSeconds >= secondsBeforeWarning
    }
}
