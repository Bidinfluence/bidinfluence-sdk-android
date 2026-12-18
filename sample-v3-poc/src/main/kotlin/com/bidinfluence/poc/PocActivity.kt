package com.bidinfluence.poc

import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.bidinfluence.diagnostics.SdkDoctorV2
import com.bidinfluence.omsdk.OmidSessions
import com.bidinfluence.resilience.QpsCircuitBreaker
import com.bidinfluence.resilience.QpsGuards
import com.bidinfluence.resilience.SafeAdWebViewClient
import com.bidinfluence.resilience.TopicsSignalProvider
import com.bidinfluence.resilience.WebViewPool
import com.bidinfluence.omsdk.registerFriendlyObstructions
import com.bidinfluence.prebid.BidinfluencePrebidBannerEventHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import org.json.JSONObject
import org.prebid.mobile.AdSize
import org.prebid.mobile.rendering.bidding.data.bid.Bid
import org.prebid.mobile.rendering.bidding.listeners.BannerEventListener
import java.net.HttpURLConnection
import java.net.URL

/**
 * Publisher-shaped sample. About fifteen lines wire the bridge; OMID is one factory call.
 * Start [mock_bidinfluence_ssp.py] and point an emulator at http://10.0.2.2:8765.
 */
class PocActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var logView: TextView
    private lateinit var slot: FrameLayout
    private var handler: BidinfluencePrebidBannerEventHandler? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_poc)
        logView = findViewById(R.id.poc_log)
        slot = findViewById(R.id.poc_banner_slot)
        val root = findViewById<View>(R.id.poc_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val omid = OmidSessions.create(this)
        log("OMID session: ${omid::class.java.simpleName} active=${omid.isActive}")

        findViewById<Button>(R.id.poc_load).setOnClickListener { loadAuction() }
        findViewById<Button>(R.id.poc_nobid).setOnClickListener { loadNoBid() }
        findViewById<Button>(R.id.poc_doctor).setOnClickListener {
            val report = SdkDoctorV2(this).run().format()
            log(report)
        }
        findViewById<Button>(R.id.poc_bad_ad).setOnClickListener { showBadAd() }
        findViewById<Button>(R.id.poc_webview).setOnClickListener { benchmarkWebViews() }
        findViewById<Button>(R.id.poc_qps).setOnClickListener { runQpsCheck() }
        WebViewPool.warmUp(this)
    }

    private fun loadAuction() {
        scope.launch {
            log("POST $AUCTION_URL")
            val body = withContext(Dispatchers.IO) { post(AUCTION_URL, """{"id":"poc"}""") }
            log("auction body ${body.take(180)}")
            val bidJson = JSONObject(body)
                .getJSONArray("seatbid").getJSONObject(0)
                .getJSONArray("bid").getJSONObject(0)
            deliver(Bid.fromJSONObject(bidJson))
        }
    }

    private fun loadNoBid() {
        log("Prebid NO_BIDS -> direct Bidinfluence fallback")
        deliver(null)
    }

    private fun deliver(bid: Bid?) {
        handler?.destroy()
        val next = BidinfluencePrebidBannerEventHandler(
            activity = this,
            placementId = "23090",
            adSize = AdSize(320, 50),
            auctionUrl = AUCTION_URL,
        )
        next.eventLog = { message -> log(message) }
        next.setBannerEventListener(object : BannerEventListener {
            override fun onPrebidSdkWin() {
                log("listener onPrebidSdkWin")
            }

            override fun onAdServerWin(view: View) {
                log("listener onAdServerWin")
                slot.removeAllViews()
                slot.addView(view)
                val webView = view as? WebView ?: return
                val session = OmidSessions.create(this@PocActivity)
                scope.launch {
                    session.startHtmlDisplaySession(webView, "https://ssp-bcc-ads.com/")
                    session.impressionOccurred()
                    log("OMID html session started (${session::class.java.simpleName})")
                }
                val close = View(this@PocActivity)
                registerFriendlyObstructions(session, slot, close)
            }

            override fun onAdFailed(exception: org.prebid.mobile.api.exceptions.AdException) {
                log("listener onAdFailed ${exception.message}")
            }

            override fun onAdClicked() = log("listener onAdClicked")

            override fun onAdClosed() = log("listener onAdClosed")
        })
        handler = next
        next.requestAdWithBid(bid)
    }

    private fun post(url: String, json: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 4_000
            readTimeout = 4_000
            setRequestProperty("Content-Type", "application/json")
        }
        return try {
            connection.outputStream.use { it.write(json.toByteArray()) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            stream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun showBadAd() {
        scope.launch {
            val adm = withContext(Dispatchers.IO) {
                runCatching { post("$AUCTION_URL?bad_ad=1", """{"id":"bad"}""") }.getOrNull()
            }
            val html = adm?.let { body ->
                runCatching {
                    JSONObject(body).getJSONArray("seatbid").getJSONObject(0)
                        .getJSONArray("bid").getJSONObject(0).getString("adm")
                }.getOrNull()
            } ?: SafeAdWebViewClient.BAD_AD_HTML
            log(if (adm != null) "bad-ad adm from mock" else "bad-ad local creative (mock not running)")
            val webView = WebView(this@PocActivity)
            val guard = SafeAdWebViewClient { url -> log("BLOCKED_AUTO_REDIRECT $url") }
            webView.webViewClient = guard
            webView.setOnTouchListener(guard.touchListener)
            webView.settings.javaScriptEnabled = true
            slot.removeAllViews()
            slot.addView(webView)
            webView.loadDataWithBaseURL("https://ssp-bcc-ads.com/", html, "text/html", "UTF-8", null)
        }
    }

    private fun benchmarkWebViews() {
        scope.launch {
            val cold = measureLoad(WebView(this@PocActivity))
            WebViewPool.warmUp(this@PocActivity)
            suspendUntilIdle()
            val warmView = WebViewPool.acquire(this@PocActivity)
            val warm = measureLoad(warmView)
            log("Cold WebView ${cold}ms | Warm WebView ${warm}ms")
            WebViewPool.release(warmView)
        }
    }

    private suspend fun measureLoad(webView: WebView): Long = suspendCancellableCoroutine { cont ->
        val started = SystemClock.elapsedRealtime()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                if (cont.isActive) cont.resume(SystemClock.elapsedRealtime() - started)
            }
        }
        webView.loadDataWithBaseURL(null, "<html><body>poc</body></html>", "text/html", "utf-8", null)
    }

    private suspend fun suspendUntilIdle() = suspendCancellableCoroutine { cont ->
        Looper.getMainLooper().queue.addIdleHandler {
            if (cont.isActive) cont.resume(Unit)
            false
        }
    }

    private fun runQpsCheck() {
        val live = QpsGuards.create(this)
        log("QPS live gate=${live.beforeRequest()} state=${live.state}")
        val simulated = QpsCircuitBreaker(clock = { 0L }, networkValidated = { true })
        repeat(3) { simulated.recordFailure() }
        log("QPS after 3 failures state=${simulated.state} gate=${simulated.beforeRequest()}")
        val topics = TopicsSignalProvider(this)
        log("Topics payload ${topics.toOpenRtbUserData()}")
    }

    private fun log(message: String) {
        Log.d(TAG, message)
        logView.append(message + "\n")
    }

    override fun onDestroy() {
        handler?.destroy()
        handler = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BidinfluenceV3Poc"
        // TODO(v1.3): replace with the publisher Prebid Server account and the production Bidinfluence endpoint.
        private const val AUCTION_URL = "http://10.0.2.2:8765/openrtb2/auction"
    }
}
