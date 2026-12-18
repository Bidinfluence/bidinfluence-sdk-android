package com.bidinfluence.omsdk

import android.content.Context
import java.util.concurrent.atomic.AtomicReference

/**
 * Picks a real OM SDK session only when the certified partner AAR is on the classpath.
 * Otherwise the publisher gets [NoOpOmidSessionManager] and nothing crashes.
 */
object OmidSessions {
    private val cached = AtomicReference<OmidSessionManager?>(null)

    fun create(context: Context): OmidSessionManager {
        cached.get()?.let { return it }
        val created = RealOmidSessionManager.tryCreate(context) ?: NoOpOmidSessionManager()
        return if (cached.compareAndSet(null, created)) created else cached.get()!!
    }
}
