package com.ashish.kidsscreenbreak.core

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
}
