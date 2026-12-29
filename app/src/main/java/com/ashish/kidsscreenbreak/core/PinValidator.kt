package com.ashish.kidsscreenbreak.core

object PinValidator {
    fun isWellFormed(pin: String): Boolean =
        pin.length == 4 && pin.all { it in '0'..'9' }

    fun matches(expected: String, entered: String): Boolean =
        isWellFormed(expected) && isWellFormed(entered) && expected == entered
}

data class PinLockout(val failures: Int = 0, val lockedUntilMs: Long = 0L) {
    fun remainingMs(nowMs: Long): Long = (lockedUntilMs - nowMs).coerceIn(0L, LOCKOUT_MS)

    fun afterFailure(nowMs: Long): PinLockout {
        val next = failures + 1
        return if (next >= MAX_ATTEMPTS) PinLockout(0, nowMs + LOCKOUT_MS) else PinLockout(next)
    }

    companion object {
        const val MAX_ATTEMPTS = 5
        const val LOCKOUT_MS = 5 * 60_000L
    }
}
