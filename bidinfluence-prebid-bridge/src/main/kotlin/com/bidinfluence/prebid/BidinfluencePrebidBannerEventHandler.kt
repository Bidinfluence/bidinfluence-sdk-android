package com.bidinfluence.prebid

import android.app.Activity
import android.os.Looper
import android.webkit.WebView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.prebid.mobile.AdSize
import org.prebid.mobile.api.exceptions.AdException
import org.prebid.mobile.rendering.bidding.data.bid.Bid
import org.prebid.mobile.rendering.bidding.interfaces.BannerEventHandler
import org.prebid.mobile.rendering.bidding.listeners.BannerEventListener
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Prebid rendering bridge for a Bidinfluence banner.
 * A null bid, a non-Bidinfluence bidder, or a direct-request timeout falls back to a Bidinfluence call.
 */
class BidinfluencePrebidBannerEventHandler(
    activity: Activity,
    private val placementId: String,
    private val adSize: AdSize,
    private val auctionUrl: String,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) : BannerEventHandler {

    var eventLog: ((String) -> Unit)? = null

    private val activityRef = WeakReference(activity)
    private val listenerRef = AtomicReference<BannerEventListener?>(null)
    private val webViewRef = AtomicReference<WebView?>(null)
    private val destroyed = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val directClient = DirectBidinfluenceClient(auctionUrl, timeoutMs)

    override fun getAdSizeArray(): Array<AdSize> = arrayOf(adSize)

    override fun setBannerEventListener(bannerViewListener: BannerEventListener) {
        listenerRef.set(bannerViewListener)
    }

    override fun requestAdWithBid(bid: Bid?) {
        if (destroyed.get()) return
        scope.launch {
            val targeting = BidinfluenceTargeting.from(bid)
            log("banner requestAdWithBid targeting=$targeting")
            val adm = resolveAdm(bid, targeting)
            if (destroyed.get()) return@launch
            if (adm == null) return@launch
            val activity = activityRef.get()
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                fail(AdException.INTERNAL_ERROR, "Activity is gone")
                return@launch
            }
            val webView = CreativeWebView.load(activity, adm)
            webViewRef.getAndSet(webView)?.let { CreativeWebView.destroy(it) }
            if (destroyed.get()) {
                CreativeWebView.destroy(webView)
                return@launch
            }
            log("banner onAdServerWin")
            listenerRef.get()?.onAdServerWin(webView)
        }
    }

    override fun trackImpression() {
        log("banner trackImpression")
    }

    override fun destroy() {
        if (!destroyed.compareAndSet(false, true)) return
        scope.cancel()
        listenerRef.set(null)
        activityRef.clear()
        val webView = webViewRef.getAndSet(null)
        val cleanup = { CreativeWebView.destroy(webView) }
        if (Looper.myLooper() == Looper.getMainLooper()) cleanup()
        else android.os.Handler(Looper.getMainLooper()).post(cleanup)
    }

    private suspend fun resolveAdm(bid: Bid?, targeting: BidinfluenceTargeting?): String? {
        if (bid == null) {
            log("banner NO_BIDS, direct Bidinfluence fallback")
            return directOrFail()
        }
        if (targeting?.isBidinfluenceWin == true) {
            // TODO(v1.3): GET Prebid Cache with hb_cache_id. Inline adm is the PoC stand-in.
            log("banner Bidinfluence win ${targeting}")
            return bid.adm?.takeIf { it.isNotBlank() } ?: directOrFail()
        }
        log("banner onPrebidSdkWin bidder=${targeting?.bidder}")
        listenerRef.get()?.onPrebidSdkWin()
        return null
    }

    private suspend fun directOrFail(): String? {
        return try {
            val adm = directClient.fetchBannerAdm(placementId)
            if (adm.isNullOrBlank()) {
                fail(AdException.NO_BIDS, "Bidinfluence returned no fill")
                null
            } else {
                adm
            }
        } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
            fail(AdException.SERVER_ERROR, "Bidinfluence direct request timed out")
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            fail(AdException.INTERNAL_ERROR, error.message ?: "direct request failed")
            null
        }
    }

    private fun fail(type: String, message: String) {
        if (destroyed.get()) return
        log("banner onAdFailed $type: $message")
        listenerRef.get()?.onAdFailed(AdException(type, message))
    }

    private fun log(message: String) {
        eventLog?.invoke(message)
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 1_500L
    }
}
