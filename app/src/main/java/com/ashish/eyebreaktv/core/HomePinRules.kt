package com.ashish.eyebreaktv.core

object HomePinRules {
    fun pauseRequiresPin(): Boolean = true

    fun startKidsModeRequiresPin(): Boolean = false

    fun unlockRequiresPin(parentModeOn: Boolean): Boolean = !parentModeOn

    fun settingsRequiresPin(): Boolean = true
}
