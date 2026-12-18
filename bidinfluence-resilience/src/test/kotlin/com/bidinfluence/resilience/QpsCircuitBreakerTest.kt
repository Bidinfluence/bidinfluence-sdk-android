package com.bidinfluence.resilience

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong

class QpsCircuitBreakerTest {

    private val clock = AtomicLong(0L)

    @Test
    fun closedOpensAfterThreeFailuresThenHalfOpenThenClosed() {
        val breaker = breaker(network = true)

        assertEquals(QpsCircuitBreaker.State.CLOSED, breaker.state)
        assertTrue(breaker.beforeRequest() is QpsCircuitBreaker.Gate.Allow)

        breaker.recordFailure()
        breaker.recordFailure()
        assertEquals(QpsCircuitBreaker.State.CLOSED, breaker.state)

        breaker.recordFailure()
        assertEquals(QpsCircuitBreaker.State.OPEN, breaker.state)
        assertEquals(
            QpsCircuitBreaker.Reason.OPEN,
            (breaker.beforeRequest() as QpsCircuitBreaker.Gate.Skipped).reason,
        )

        clock.addAndGet(5_000L)
        assertTrue(breaker.beforeRequest() is QpsCircuitBreaker.Gate.Allow)
        assertEquals(QpsCircuitBreaker.State.HALF_OPEN, breaker.state)

        breaker.recordSuccess()
        assertEquals(QpsCircuitBreaker.State.CLOSED, breaker.state)
        assertTrue(breaker.beforeRequest() is QpsCircuitBreaker.Gate.Allow)
    }

    @Test
    fun halfOpenFailureUsesTheNextPause() {
        val breaker = breaker(network = true)
        repeat(3) { breaker.recordFailure() }
        clock.addAndGet(5_000L)
        breaker.beforeRequest()
        breaker.recordFailure()

        assertEquals(QpsCircuitBreaker.State.OPEN, breaker.state)
        clock.addAndGet(14_999L)
        assertTrue(breaker.beforeRequest() is QpsCircuitBreaker.Gate.Skipped)
        clock.addAndGet(1L)
        assertTrue(breaker.beforeRequest() is QpsCircuitBreaker.Gate.Allow)
        assertEquals(QpsCircuitBreaker.State.HALF_OPEN, breaker.state)
    }

    @Test
    fun missingNetworkSkipsWithoutOpeningTheBreaker() {
        val breaker = breaker(network = false)
        val gate = breaker.beforeRequest()

        assertEquals(QpsCircuitBreaker.Reason.NO_NETWORK, (gate as QpsCircuitBreaker.Gate.Skipped).reason)
        assertEquals(QpsCircuitBreaker.State.CLOSED, breaker.state)
    }

    private fun breaker(network: Boolean) = QpsCircuitBreaker(
        clock = clock::get,
        networkValidated = { network },
    )
}
