package com.ashish.eyebreaktv.core

object DisplayActive {
    const val STATE_UNKNOWN = 0
    const val STATE_OFF = 1
    const val STATE_ON = 2
    const val STATE_DOZE = 3
    const val STATE_DOZE_SUSPEND = 4

    fun isActive(interactive: Boolean, displayState: Int, dreaming: Boolean): Boolean =
        interactive && displayState == STATE_ON && !dreaming
}
