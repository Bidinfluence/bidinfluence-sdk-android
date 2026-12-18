package com.bidinfluence.resilience

import android.app.Activity
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.concurrent.atomic.AtomicReference

/**
 * One pre-warmed WebView. [acquire] rebinds it to the current Activity.
 * [release] points the wrapper back at the application context so the Activity can be collected.
 */
object WebViewPool {
    private val slot = AtomicReference<WebView?>(null)

    fun warmUp(context: Context) {
        val app = context.applicationContext
        Looper.getMainLooper().queue.addIdleHandler {
            if (slot.get() == null) {
                slot.compareAndSet(null, create(app))
            }
            false
        }
    }

    fun acquire(activity: Activity): WebView {
        checkMainThread()
        val pooled = slot.getAndSet(null)
        if (pooled != null) {
            (pooled.context as? MutableContextWrapper)?.setBaseContext(activity)
            return pooled
        }
        return create(activity)
    }

    fun release(webView: WebView) {
        checkMainThread()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.webViewClient = WebViewClient()
        webView.setOnTouchListener(null)
        webView.loadUrl("about:blank")
        val wrapper = webView.context as? MutableContextWrapper
        val app = webView.context.applicationContext
        if (wrapper != null && app != null && slot.get() == null) {
            wrapper.setBaseContext(app)
            if (!slot.compareAndSet(null, webView)) {
                webView.destroy()
            }
        } else {
            webView.destroy()
        }
    }

    private fun create(context: Context): WebView {
        val base = context as? MutableContextWrapper ?: MutableContextWrapper(context)
        return WebView(base).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
        }
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "WebViewPool must run on the main thread" }
    }
}
