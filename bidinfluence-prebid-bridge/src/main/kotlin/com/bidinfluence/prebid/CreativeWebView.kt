package com.bidinfluence.prebid

import android.app.Activity
import android.view.ViewGroup
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object CreativeWebView {
    suspend fun load(activity: Activity, adm: String): WebView = withContext(Dispatchers.Main.immediate) {
        WebView(activity).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            loadDataWithBaseURL("https://ssp-bcc-ads.com/", adm, "text/html", "UTF-8", null)
        }
    }

    fun destroy(webView: WebView?) {
        if (webView == null) return
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.destroy()
    }
}
