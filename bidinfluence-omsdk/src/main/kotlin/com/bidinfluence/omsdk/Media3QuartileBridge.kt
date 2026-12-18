@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.bidinfluence.omsdk

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Adapts Media3 playback to [PlaybackProgress]. Quartile callbacks are delivered on Main.
 * Load this class only from the fullVideo artifact; it references ExoPlayer.
 */
class Media3QuartileBridge(
    private val player: ExoPlayer,
) : PlaybackProgress, Player.Listener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val listeners = LinkedHashSet<PlaybackProgress.ProgressListener>()

    init {
        player.addListener(this)
    }

    override fun positionMs(): Long = player.currentPosition

    override fun durationMs(): Long = player.duration.coerceAtLeast(0L)

    override fun addListener(listener: PlaybackProgress.ProgressListener) {
        listeners.add(listener)
    }

    override fun removeListener(listener: PlaybackProgress.ProgressListener) {
        listeners.remove(listener)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        scope.launch(Dispatchers.Main.immediate) {
            listeners.toList().forEach { it.onProgress() }
        }
    }

    fun release() {
        player.removeListener(this)
        scope.cancel()
        listeners.clear()
    }
}
