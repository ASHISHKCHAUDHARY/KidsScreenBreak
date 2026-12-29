package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinValidatorTest {
    @Test
    fun defaultPinIsAccepted() {
        assertTrue(PinValidator.matches("1234", "1234"))
    }

    @Test
    fun wrongPinIsRejected() {
        assertFalse(PinValidator.matches("1234", "1235"))
        assertFalse(PinValidator.matches("1234", "0000"))
    }

    @Test
    fun malformedPinIsRejected() {
        assertFalse(PinValidator.isWellFormed("123"))
        assertFalse(PinValidator.isWellFormed("12345"))
        assertFalse(PinValidator.isWellFormed("12a4"))
        assertFalse(PinValidator.matches("1234", "123"))
        assertFalse(PinValidator.matches("abcd", "abcd"))
    }

    @Test
    fun changedPinMustMatchExactly() {
        assertTrue(PinValidator.matches("9087", "9087"))
        assertFalse(PinValidator.matches("9087", "1234"))
    }

    @Test
    fun fifthWrongPinLocksForFiveMinutes() {
        val now = 1_000_000L
        var lockout = PinLockout()
        repeat(4) { lockout = lockout.afterFailure(now) }
        assertEquals(0L, lockout.remainingMs(now))
        lockout = lockout.afterFailure(now)
        assertEquals(5 * 60_000L, lockout.remainingMs(now))
        assertEquals(0L, lockout.remainingMs(now + 5 * 60_000L))
        assertEquals(1, lockout.afterFailure(now + 5 * 60_000L).failures)
    }
}
