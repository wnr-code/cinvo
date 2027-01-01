package id.zevo.cinvo

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/** A foreground playback window stays awake; other windows retain their original flags. */
@Composable
internal fun KeepPlaybackScreenAwake(window: Window?, playbackOpen: Boolean) {
    DisposableEffect(window, playbackOpen) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val alreadySet = (window?.attributes?.flags?.and(flag) ?: 0) != 0
        if (playbackOpen) window?.addFlags(flag)
        onDispose { if (playbackOpen && !alreadySet) window?.clearFlags(flag) }
    }
}
