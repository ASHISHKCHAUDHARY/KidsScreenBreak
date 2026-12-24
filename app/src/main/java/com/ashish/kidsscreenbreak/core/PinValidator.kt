package com.ashish.kidsscreenbreak.core

object PinValidator {
    fun isWellFormed(pin: String): Boolean =
        pin.length == 4 && pin.all { it in '0'..'9' }

    fun matches(expected: String, entered: String): Boolean =
        isWellFormed(expected) && isWellFormed(entered) && expected == entered
}
