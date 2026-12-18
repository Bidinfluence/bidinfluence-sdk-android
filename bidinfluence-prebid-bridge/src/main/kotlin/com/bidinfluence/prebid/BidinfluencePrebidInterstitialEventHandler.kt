package com.bidinfluence.prebid

import android.app.Activity
import android.app.Dialog
import android.os.Looper
import android.webkit.WebView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.prebid.mobile.api.exceptions.AdException
import org.prebid.mobile.rendering.bidding.data.bid.Bid
import org.prebid.mobile.rendering.bidding.interfaces.InterstitialEventHandler
import org.prebid.mobile.rendering.bidding.listeners.InterstitialEventListener
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Interstitial bridge. [requestAdWithBid] only prepares the creative.
 * [show] opens it on the current activity. Rewarded inventory stays a separate handler in v1.3.
 */
class BidinfluencePrebidInterstitialEventHandler(
    activity: Activity,
    private val placementId: String,
    private val auctionUrl: String,
    private val timeoutMs: Long = BidinfluencePrebidBannerEventHandler.DEFAULT_TIMEOUT_MS,
) : InterstitialEventHandler {

    var eventLog: ((String) -> Unit)? = null

    private val activityRef = WeakReference(activity)
    private val listenerRef = AtomicReference<InterstitialEventListener?>(null)
    private val webViewRef = AtomicReference<WebView?>(null)
    private val dialogRef = AtomicReference<Dialog?>(null)
    private val destroyed = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val directClient = DirectBidinfluenceClient(auctionUrl, timeoutMs)

    override fun setInterstitialEventListener(interstitialEventListener: InterstitialEventListener) {
        listenerRef.set(interstitialEventListener)
    }

    override fun requestAdWithBid(bid: Bid?) {
        if (destroyed.get()) return
        scope.launch {
            val targeting = BidinfluenceTargeting.from(bid)
            log("interstitial requestAdWithBid targeting=$targeting")
            val adm = resolveAdm(bid, targeting) ?: return@launch
            val activity = liveActivity() ?: return@launch
            val webView = CreativeWebView.load(activity, adm)
            webViewRef.getAndSet(webView)?.let { CreativeWebView.destroy(it) }
            if (destroyed.get()) {
                CreativeWebView.destroy(webView)
                return@launch
            }
            log("interstitial onAdServerWin")
            listenerRef.get()?.onAdServerWin()
        }
    }

    override fun show() {
        if (destroyed.get()) return
        val activity = activityRef.get()
        val webView = webViewRef.get()
        if (activity == null || activity.isFinishing || activity.isDestroyed || webView == null) {
            fail(AdException.INTERNAL_ERROR, "Nothing to show")
            return
        }
        val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setContentView(webView)
        dialog.setOnDismissListener {
            log("interstitial onAdClosed")
            listenerRef.get()?.onAdClosed()
        }
        dialogRef.getAndSet(dialog)?.dismiss()
        dialog.show()
        log("interstitial onAdDisplayed")
        listenerRef.get()?.onAdDisplayed()
    }

    override fun trackImpression() {
        log("interstitial trackImpression")
    }

    override fun destroy() {
        if (!destroyed.compareAndSet(false, true)) return
        scope.cancel()
        listenerRef.set(null)
        activityRef.clear()
        val dialog = dialogRef.getAndSet(null)
        val webView = webViewRef.getAndSet(null)
        val cleanup = {
            dialog?.setOnDismissListener(null)
            dialog?.dismiss()
            CreativeWebView.destroy(webView)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) cleanup()
        else android.os.Handler(Looper.getMainLooper()).post(cleanup)
    }

    private suspend fun resolveAdm(bid: Bid?, targeting: BidinfluenceTargeting?): String? {
        if (bid == null) {
            log("interstitial NO_BIDS, direct Bidinfluence fallback")
            return directOrFail()
        }
        if (targeting?.isBidinfluenceWin == true) {
            // TODO(v1.3): load the interstitial from Prebid Cache (hb_cache_id) and substitute ${AUCTION_PRICE}.
            log("interstitial Bidinfluence win $targeting")
            return bid.adm?.takeIf { it.isNotBlank() } ?: directOrFail()
        }
        log("interstitial onPrebidSdkWin bidder=${targeting?.bidder}")
        listenerRef.get()?.onPrebidSdkWin()
        return null
    }

    private suspend fun directOrFail(): String? {
        return try {
            directClient.fetchBannerAdm(placementId)?.takeIf { it.isNotBlank() }
                ?: run {
                    fail(AdException.NO_BIDS, "Bidinfluence returned no fill")
                    null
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

    private fun liveActivity(): Activity? {
        val activity = activityRef.get()
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            fail(AdException.INTERNAL_ERROR, "Activity is gone")
            return null
        }
        return activity
    }

    private fun fail(type: String, message: String) {
        if (destroyed.get()) return
        log("interstitial onAdFailed $type: $message")
        listenerRef.get()?.onAdFailed(AdException(type, message))
    }

    private fun log(message: String) {
        eventLog?.invoke(message)
    }
}
