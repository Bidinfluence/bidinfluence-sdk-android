package com.bidinfluence.prebid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Direct Bidinfluence request used when Prebid returns no bid or the auction times out.
 * This does not call into the legacy SDK, so the core public API stays unchanged.
 */
internal class DirectBidinfluenceClient(
    private val auctionUrl: String,
    private val timeoutMs: Long,
) {
    suspend fun fetchBannerAdm(placementId: String): String? = withContext(Dispatchers.IO) {
        withTimeout(timeoutMs) {
            val connection = (URL(auctionUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs.toInt()
                readTimeout = timeoutMs.toInt()
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                // TODO(v1.3): replace this minimal OpenRTB body with the shared SDK request builder.
                val request = JSONObject()
                    .put("id", "direct-$placementId")
                    .put("imp", org.json.JSONArray().put(JSONObject().put("id", placementId)))
                connection.outputStream.use { it.write(request.toString().toByteArray()) }
                if (connection.responseCode !in 200..299) return@withTimeout null
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                parseAdm(body)
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun parseAdm(body: String): String? {
        val seatbid = JSONObject(body).optJSONArray("seatbid") ?: return null
        if (seatbid.length() == 0) return null
        val bids = seatbid.getJSONObject(0).optJSONArray("bid") ?: return null
        if (bids.length() == 0) return null
        return bids.getJSONObject(0).optString("adm").takeIf { it.isNotBlank() }
    }
}
