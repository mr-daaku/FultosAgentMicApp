package com.example.link

/**
 * Exact reconnect backoff schedule: 1, 2, 4, 8, 15 seconds.
 */
class ReconnectBackoff {
    private var attempt = 0

    fun nextDelayMs(): Long {
        val idx = attempt.coerceAtMost(DELAYS_MS.lastIndex)
        attempt++
        return DELAYS_MS[idx]
    }

    fun reset() {
        attempt = 0
    }

    fun currentAttempt(): Int = attempt

    companion object {
        val DELAYS_MS = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L)
    }
}
