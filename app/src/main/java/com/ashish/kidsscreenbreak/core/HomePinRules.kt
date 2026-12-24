package com.ashish.kidsscreenbreak.core

object HomePinRules {
    fun pauseRequiresPin(): Boolean = true

    fun startKidsModeRequiresPin(): Boolean = false

    fun unlockRequiresPin(parentModeOn: Boolean): Boolean = !parentModeOn

    fun settingsRequiresPin(): Boolean = true
}
