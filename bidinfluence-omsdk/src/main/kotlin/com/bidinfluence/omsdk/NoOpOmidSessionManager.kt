package com.bidinfluence.omsdk

import android.view.View
import android.webkit.WebView

/** Default session. Every method returns without touching WebView, player, or the IAB classes. */
class NoOpOmidSessionManager : OmidSessionManager {
    override val isActive: Boolean = false

    override suspend fun startHtmlDisplaySession(webView: WebView, contentUrl: String?) = Unit

    override suspend fun startVideoSession(progress: PlaybackProgress, vastXml: String) = Unit

    override fun impressionOccurred() = Unit

    override fun mediaStart(durationSeconds: Float, volume: Float) = Unit

    override fun firstQuartile() = Unit

    override fun midpoint() = Unit

    override fun thirdQuartile() = Unit

    override fun complete() = Unit

    override fun skipped() = Unit

    override fun addFriendlyObstruction(view: View, purpose: OmidObstruction) = Unit

    override fun destroy() = Unit
}
