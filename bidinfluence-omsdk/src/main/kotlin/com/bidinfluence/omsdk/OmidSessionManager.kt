package com.bidinfluence.omsdk

import android.view.View
import android.webkit.WebView

/**
 * Optional IAB OM SDK session. Publishers that do not ship the certified AAR get [NoOpOmidSessionManager].
 */
interface OmidSessionManager {
    val isActive: Boolean

    suspend fun startHtmlDisplaySession(webView: WebView, contentUrl: String?)

    suspend fun startVideoSession(progress: PlaybackProgress, vastXml: String)

    fun impressionOccurred()

    fun mediaStart(durationSeconds: Float, volume: Float)

    fun firstQuartile()

    fun midpoint()

    fun thirdQuartile()

    fun complete()

    fun skipped()

    fun addFriendlyObstruction(view: View, purpose: OmidObstruction)

    fun destroy()
}

enum class OmidObstruction {
    CLOSE_AD,
    VIDEO_CONTROLS,
}

/** Host-provided playback clock so this module does not require Media3 for display-only apps. */
interface PlaybackProgress {
    fun positionMs(): Long
    fun durationMs(): Long
    fun addListener(listener: ProgressListener)
    fun removeListener(listener: ProgressListener)

    fun interface ProgressListener {
        fun onProgress()
    }
}
