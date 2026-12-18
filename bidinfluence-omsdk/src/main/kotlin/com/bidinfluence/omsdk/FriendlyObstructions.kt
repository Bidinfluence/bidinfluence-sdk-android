package com.bidinfluence.omsdk

import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams

/**
 * Registers the close, skip, and mute controls as OMID friendly obstructions and keeps
 * the close button below the status bar and display cutout.
 */
fun registerFriendlyObstructions(
    session: OmidSessionManager,
    root: View,
    closeButton: View,
    skipButton: View? = null,
    muteButton: View? = null,
) {
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
        val extra = (16 * root.resources.displayMetrics.density).toInt()
        closeButton.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = bars.top + extra
            marginEnd = bars.right + extra
        }
        insets
    }
    ViewCompat.requestApplyInsets(root)
    session.addFriendlyObstruction(closeButton, OmidObstruction.CLOSE_AD)
    skipButton?.let { session.addFriendlyObstruction(it, OmidObstruction.VIDEO_CONTROLS) }
    muteButton?.let { session.addFriendlyObstruction(it, OmidObstruction.VIDEO_CONTROLS) }
}
