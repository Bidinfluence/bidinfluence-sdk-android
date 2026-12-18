package com.bidinfluence.resilience

import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.atomic.AtomicLong

/**
 * Blocks navigations that were not started by a recent user tap.
 * Auto-redirects fire [onBlockedRedirect] and are logged as BLOCKED_AUTO_REDIRECT.
 */
class SafeAdWebViewClient(
    private val tapWindowMs: Long = DEFAULT_TAP_WINDOW_MS,
    private val onBlockedRedirect: (String) -> Unit = {},
) : WebViewClient() {

    private val lastTapElapsedMs = AtomicLong(0L)

    val touchListener: View.OnTouchListener = View.OnTouchListener { _, event ->
        if (event.action == MotionEvent.ACTION_DOWN) {
            lastTapElapsedMs.set(SystemClock.elapsedRealtime())
        }
        false
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        return intercept(request.url?.toString().orEmpty())
    }

    @Deprecated("Kept for API 24 WebView")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = intercept(url)

    private fun intercept(url: String): Boolean {
        val lastTap = lastTapElapsedMs.get()
        val sinceTap = if (lastTap == 0L) Long.MAX_VALUE else SystemClock.elapsedRealtime() - lastTap
        if (sinceTap > tapWindowMs) {
            Log.i(TAG, "BLOCKED_AUTO_REDIRECT $url")
            onBlockedRedirect(url)
            return true
        }
        return false
    }

    companion object {
        const val TAG = "SafeAdWebView"
        const val DEFAULT_TAP_WINDOW_MS = 1_500L

        const val BAD_AD_HTML: String = """
            <!doctype html><html><body>
            <div id="ad">Bad-ad probe</div>
            <script>
            setTimeout(function () {
              window.location = "https://play.google.com/store/apps/details?id=com.bad.ad";
            }, 500);
            </script>
            </body></html>
        """
    }
}
