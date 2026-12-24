package com.ashish.kidsscreenbreak.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.ashish.kidsscreenbreak.AppController

class EyeBreakAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        MonitorService.start(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isBlank()) return
        val controller = AppController.get(this)
        if (controller.shouldGate(pkg)) {
            MonitorService.showGate(this)
        }
        if (!com.ashish.kidsscreenbreak.core.ReportLogic.isTransientOverlay(pkg)) {
            controller.foregroundPackage = pkg
        }
    }

    override fun onInterrupt() {
        // No spoken feedback to interrupt.
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var instance: EyeBreakAccessibilityService? = null

        fun goHome() {
            instance?.performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }
}
