package com.ashish.kidsscreenbreak.util

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.view.Display
import com.ashish.kidsscreenbreak.core.DisplayActive

object ScreenProbe {
    @Volatile
    var dreaming: Boolean = false

    fun isActive(context: Context): Boolean {
        val interactive = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)
        val displayState = display?.state ?: Display.STATE_UNKNOWN
        return DisplayActive.isActive(interactive, displayState, dreaming)
    }
}
