package com.bidinfluence.omsdk

import android.content.Context
import android.util.Log
import android.view.View
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Reflection wrapper around the IAB OM SDK. The AAR is not on Maven Central; IAB ships it
 * after partner certification and renames the package to `com.iab.omid.library.bidinfluence`.
 *
 * Equivalent calls, invoked only when those classes exist:
 * ```
 * Omid.activate(context)
 * val partner = Partner.createPartner("Bidinfluence", version)
 * val config = AdSessionConfiguration.createAdSessionConfiguration(owner, creative, impression, isolate, error)
 * val html = AdSessionContext.createHtmlAdSessionContext(partner, webView, contentUrl, "")
 * val session = AdSession.createAdSession(config, html)
 * session.start()
 * AdEvents.createAdEvents(session).impressionOccurred()
 * MediaEvents.createMediaEvents(session).start(duration, volume)
 * ```
 */
class RealOmidSessionManager private constructor(
    private val context: Context,
) : OmidSessionManager {

    override val isActive: Boolean = true

    private val started = AtomicBoolean(false)
    private val sessionRef = AtomicReference<Any?>(null)
    private val adEventsRef = AtomicReference<Any?>(null)
    private val mediaEventsRef = AtomicReference<Any?>(null)

    override suspend fun startHtmlDisplaySession(webView: WebView, contentUrl: String?) {
        withContext(Dispatchers.Main) {
            if (!started.compareAndSet(false, true)) return@withContext
            activate()
            val partner = callStatic(PARTNER, "createPartner", PARTNER_NAME, sdkVersion())
            val config = displayConfiguration()
            val htmlContext = callStatic(
                SESSION_CONTEXT,
                "createHtmlAdSessionContext",
                partner,
                webView,
                contentUrl,
                "",
            )
            open(config, htmlContext, media = false)
        }
    }

    override suspend fun startVideoSession(progress: PlaybackProgress, vastXml: String) {
        withContext(Dispatchers.Main) {
            if (!started.compareAndSet(false, true)) return@withContext
            activate()
            val partner = callStatic(PARTNER, "createPartner", PARTNER_NAME, sdkVersion())
            // TODO(v1.3): create a javascript AdSessionContext from the VAST AdVerifications node.
            val config = videoConfiguration()
            val verification = emptyList<Any>()
            val videoContext = callStatic(
                SESSION_CONTEXT,
                "createNativeAdSessionContext",
                partner,
                null,
                verification,
                vastXml,
                "",
            )
            open(config, videoContext, media = true)
            QuartileWatcher(progress, this@RealOmidSessionManager).start()
        }
    }

    override fun impressionOccurred() {
        invoke(adEventsRef.get(), "impressionOccurred")
    }

    override fun mediaStart(durationSeconds: Float, volume: Float) {
        invoke(mediaEventsRef.get(), "start", durationSeconds, volume)
    }

    override fun firstQuartile() {
        invoke(mediaEventsRef.get(), "firstQuartile")
    }

    override fun midpoint() {
        invoke(mediaEventsRef.get(), "midpoint")
    }

    override fun thirdQuartile() {
        invoke(mediaEventsRef.get(), "thirdQuartile")
    }

    override fun complete() {
        invoke(mediaEventsRef.get(), "complete")
    }

    override fun skipped() {
        invoke(mediaEventsRef.get(), "skipped")
    }

    override fun addFriendlyObstruction(view: View, purpose: OmidObstruction) {
        val session = sessionRef.get() ?: return
        val purposeEnum = enumValue(PURPOSE, purpose.name)
        session.javaClass.methods.firstOrNull {
            it.name == "addFriendlyObstruction" && it.parameterTypes.size == 3
        }?.invoke(session, view, purposeEnum, null)
    }

    override fun destroy() {
        invoke(sessionRef.getAndSet(null), "finish")
        adEventsRef.set(null)
        mediaEventsRef.set(null)
        started.set(false)
    }

    private fun activate() {
        callStatic(OMID, "activate", context.applicationContext)
    }

    private fun open(config: Any?, context: Any?, media: Boolean) {
        val session = callStatic(SESSION, "createAdSession", config, context)
        sessionRef.set(session)
        invoke(session, "start")
        adEventsRef.set(callStatic(AD_EVENTS, "createAdEvents", session))
        if (media) {
            mediaEventsRef.set(callStatic(MEDIA_EVENTS, "createMediaEvents", session))
        }
    }

    private fun displayConfiguration(): Any? = sessionConfiguration("HTML_DISPLAY", "BEGIN_TO_RENDER")

    private fun videoConfiguration(): Any? = sessionConfiguration("VIDEO", "BEGIN_TO_RENDER")

    private fun sessionConfiguration(creative: String, impression: String): Any? {
        val owner = enumValue(OWNER, "NATIVE")
        val creativeType = enumValue(CREATIVE, creative)
        val impressionType = enumValue(IMPRESSION, impression)
        return callStatic(
            SESSION_CONFIG,
            "createAdSessionConfiguration",
            creativeType,
            impressionType,
            owner,
            owner,
            false,
        )
    }

    private fun sdkVersion(): String = "1.0.0"

    private fun callStatic(className: String, method: String, vararg args: Any?): Any? {
        val type = Class.forName(className)
        val match = type.methods.firstOrNull { candidate ->
            candidate.name == method && candidate.parameterTypes.size == args.size
        } ?: return null
        return match.invoke(null, *args)
    }

    private fun invoke(target: Any?, method: String, vararg args: Any?) {
        if (target == null) return
        val match = target.javaClass.methods.firstOrNull { candidate ->
            candidate.name == method && candidate.parameterTypes.size == args.size
        } ?: return
        match.invoke(target, *args)
    }

    private fun enumValue(className: String, constant: String): Any {
        val type = Class.forName(className)
        val constants = type.enumConstants ?: error("Not an enum: $className")
        return constants.first { (it as Enum<*>).name == constant }
    }

    private class QuartileWatcher(
        private val progress: PlaybackProgress,
        private val session: OmidSessionManager,
    ) : PlaybackProgress.ProgressListener {
        private val fired = AtomicBooleanArrayCompat()

        fun start() {
            progress.addListener(this)
        }

        override fun onProgress() {
            val duration = progress.durationMs()
            if (duration <= 0L) return
            val ratio = progress.positionMs().toFloat() / duration.toFloat()
            if (fired.mark(0) && ratio >= 0f) session.mediaStart(duration / 1000f, 1f)
            if (ratio >= 0.25f && fired.mark(1)) session.firstQuartile()
            if (ratio >= 0.50f && fired.mark(2)) session.midpoint()
            if (ratio >= 0.75f && fired.mark(3)) session.thirdQuartile()
            if (ratio >= 0.99f && fired.mark(4)) session.complete()
        }
    }

    private class AtomicBooleanArrayCompat {
        private val flags = BooleanArray(5)

        fun mark(index: Int): Boolean {
            if (flags[index]) return false
            flags[index] = true
            return true
        }
    }

    companion object {
        private const val TAG = "BidinfluenceOmid"
        private const val PARTNER_NAME = "Bidinfluence"
        private const val PACKAGE = "com.iab.omid.library.bidinfluence"
        private const val OMID = "$PACKAGE.Omid"
        private const val PARTNER = "$PACKAGE.adsession.Partner"
        private const val SESSION = "$PACKAGE.adsession.AdSession"
        private const val SESSION_CONFIG = "$PACKAGE.adsession.AdSessionConfiguration"
        private const val SESSION_CONTEXT = "$PACKAGE.adsession.AdSessionContext"
        private const val AD_EVENTS = "$PACKAGE.adsession.AdEvents"
        private const val MEDIA_EVENTS = "$PACKAGE.adsession.media.MediaEvents"
        private const val OWNER = "$PACKAGE.adsession.Owner"
        private const val CREATIVE = "$PACKAGE.adsession.CreativeType"
        private const val IMPRESSION = "$PACKAGE.adsession.ImpressionType"
        private const val PURPOSE = "$PACKAGE.adsession.FriendlyObstructionPurpose"

        fun tryCreate(context: Context): RealOmidSessionManager? {
            return try {
                Class.forName(OMID)
                RealOmidSessionManager(context.applicationContext)
            } catch (missing: ClassNotFoundException) {
                Log.i(TAG, "IAB OM SDK is not on the classpath. Using the no-op session.")
                null
            } catch (error: Throwable) {
                Log.w(TAG, "OM SDK failed to load: ${error.message}")
                null
            }
        }
    }
}
