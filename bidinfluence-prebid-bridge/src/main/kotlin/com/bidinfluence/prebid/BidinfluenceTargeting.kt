package com.bidinfluence.prebid

import org.prebid.mobile.rendering.bidding.data.bid.Bid

/**
 * Header-bidding keys Prebid copies onto the winning bid.
 * `hb_bidder=bidinfluence` means this bridge should render the creative.
 */
data class BidinfluenceTargeting(
    val priceBucket: String?,
    val cacheId: String?,
    val bidder: String?,
) {
    val isBidinfluenceWin: Boolean
        get() = bidder.equals(BIDINFLUENCE, ignoreCase = true) && !cacheId.isNullOrBlank()

    override fun toString(): String =
        "hb_pb=$priceBucket hb_cache_id=$cacheId hb_bidder=$bidder"

    companion object {
        const val BIDINFLUENCE = "bidinfluence"
        private const val KEY_PB = "hb_pb"
        private const val KEY_CACHE = "hb_cache_id"
        private const val KEY_BIDDER = "hb_bidder"

        fun from(bid: Bid?): BidinfluenceTargeting? {
            val targeting = bid?.prebid?.targeting ?: return null
            val cacheFromExt = bid.prebid?.cache?.bids?.cacheId?.takeIf { it.isNotBlank() }
            return BidinfluenceTargeting(
                priceBucket = targeting[KEY_PB],
                cacheId = targeting[KEY_CACHE]?.takeIf { it.isNotBlank() } ?: cacheFromExt,
                bidder = targeting[KEY_BIDDER],
            )
        }
    }
}
