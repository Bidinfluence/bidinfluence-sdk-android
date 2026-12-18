package com.bidinfluence.resilience

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock

/**
 * Client-side circuit breaker. No validated network skips the HTTP call.
 * Three timeouts or 5xx responses in a row open the breaker for 5s, then 15s, then 45s.
 * The next call after the pause is a single HALF_OPEN probe.
 */
class QpsCircuitBreaker(
    private val clock: () -> Long,
    private val networkValidated: () -> Boolean,
    private val failureThreshold: Int = 3,
    private val pausesMs: LongArray = longArrayOf(5_000L, 15_000L, 45_000L),
) {
    enum class State { CLOSED, OPEN, HALF_OPEN }

    sealed class Gate {
        data object Allow : Gate()
        data class Skipped(val reason: Reason) : Gate()
    }

    enum class Reason { NO_NETWORK, OPEN }

    var state: State = State.CLOSED
        private set

    private var consecutiveFailures = 0
    private var openUntilMs = 0L
    private var pauseIndex = 0
    private val lock = Any()

    fun beforeRequest(): Gate {
        if (!networkValidated()) return Gate.Skipped(Reason.NO_NETWORK)
        synchronized(lock) {
            return when (state) {
                State.CLOSED -> Gate.Allow
                State.HALF_OPEN -> Gate.Skipped(Reason.OPEN)
                State.OPEN -> {
                    if (clock() < openUntilMs) {
                        Gate.Skipped(Reason.OPEN)
                    } else {
                        state = State.HALF_OPEN
                        Gate.Allow
                    }
                }
            }
        }
    }

    fun recordSuccess() {
        synchronized(lock) {
            consecutiveFailures = 0
            pauseIndex = 0
            openUntilMs = 0L
            state = State.CLOSED
        }
    }

    fun recordFailure() {
        synchronized(lock) {
            consecutiveFailures += 1
            if (state == State.HALF_OPEN || consecutiveFailures >= failureThreshold) {
                val pause = pausesMs[pauseIndex.coerceAtMost(pausesMs.lastIndex)]
                pauseIndex = (pauseIndex + 1).coerceAtMost(pausesMs.lastIndex)
                consecutiveFailures = 0
                openUntilMs = clock() + pause
                state = State.OPEN
            }
        }
    }
}

object QpsGuards {
    fun create(context: Context): QpsCircuitBreaker = QpsCircuitBreaker(
        clock = { SystemClock.elapsedRealtime() },
        networkValidated = { hasValidatedNetwork(context) },
    )

    private fun hasValidatedNetwork(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
