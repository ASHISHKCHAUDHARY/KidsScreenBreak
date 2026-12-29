package com.ashish.kidsscreenbreak.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.RemoteTvMessage
import com.ashish.kidsscreenbreak.core.TimeFmt
import com.ashish.kidsscreenbreak.ui.LockActivity
import com.ashish.kidsscreenbreak.ui.PinActivity
import com.ashish.kidsscreenbreak.util.PermissionHelper

class OverlayController(context: Context) {
    private val appContext = context.applicationContext
    private val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val inflater = LayoutInflater.from(appContext)
    private val handler = Handler(Looper.getMainLooper())
    private val controller = AppController.get(appContext)

    private var lockView: View? = null
    private var warnView: View? = null
    private var pinView: View? = null
    private var pinBuffer = StringBuilder()
    private var pinMode: String = PinActivity.MODE_GATE
    private var hideWarnRunnable: Runnable? = null
    private val remoteMessages = RemoteMessageOverlay(appContext) { }

    fun showLock() {
        runOnMain {
            if (!PermissionHelper.canDrawOverlays(appContext)) {
                startLockActivity()
                return@runOnMain
            }
            if (lockView != null) {
                refreshLockNow()
                return@runOnMain
            }
            val view = inflater.inflate(R.layout.overlay_lock, null)
            view.findViewById<Button>(R.id.btnParentOverride).setOnClickListener {
                showPin(PinActivity.MODE_OVERRIDE)
            }
            view.findViewById<Button>(R.id.btnMessageParents).setOnClickListener {
                openMessageParentsFromLock()
            }
            view.isFocusableInTouchMode = true
            view.setOnKeyListener { _, keyCode, event ->
                event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK
            }
            if (addOverlay(view, lockParams())) {
                lockView = view
                view.requestFocus()
                view.findViewById<Button>(R.id.btnParentOverride).requestFocus()
                refreshLockNow()
                remoteMessages.bringToFront()
            } else {
                startLockActivity()
            }
        }
    }

    fun refreshLock() {
        runOnMain { refreshLockNow() }
    }

    fun hideLock() {
        runOnMain {
            removeView(lockView)
            lockView = null
            // Called every tick while unlocked, so keep the Settings gate PIN open.
            if (pinMode != PinActivity.MODE_GATE) hidePinNow()
            LockActivity.finishIfShowing()
        }
    }

    fun showWarning(minutes: Int) {
        runOnMain {
            hideWarningNow()
            val text = if (minutes <= 1) {
                appContext.getString(R.string.warn_one)
            } else {
                appContext.getString(R.string.warn_five)
            }
            val view = inflater.inflate(R.layout.overlay_warning, null)
            view.findViewById<TextView>(R.id.warningText).text = text
            val shown = PermissionHelper.canDrawOverlays(appContext) && addOverlay(view, warnParams())
            if (shown) {
                warnView = view
                val hide = Runnable { hideWarningNow() }
                hideWarnRunnable = hide
                handler.postDelayed(hide, WARNING_MS)
            } else {
                Toast.makeText(appContext, text, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun hideWarning() {
        runOnMain { hideWarningNow() }
    }

    fun showPin(mode: String) {
        runOnMain {
            pinMode = mode
            if (!PermissionHelper.canDrawOverlays(appContext)) {
                startPinActivity(mode)
                return@runOnMain
            }
            if (pinView != null) return@runOnMain
            pinBuffer = StringBuilder()
            val view = object : FrameLayout(appContext) {
                override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                    if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                        if (event.action == KeyEvent.ACTION_DOWN) cancelPin()
                        return true
                    }
                    return super.dispatchKeyEvent(event)
                }
            }
            inflater.inflate(R.layout.overlay_pin, view, true)
            bindPinPad(view)
            if (addOverlay(view, pinParams())) {
                pinView = view
                view.findViewById<Button>(R.id.key1).requestFocus()
                remoteMessages.bringToFront()
            } else {
                startPinActivity(mode)
            }
        }
    }

    fun hidePin() {
        runOnMain { hidePinNow() }
    }

    fun isPinShowing(): Boolean = pinView != null

    fun showRemoteMessage(message: RemoteTvMessage) {
        remoteMessages.enqueue(message)
    }

    fun currentRemoteMessage(): RemoteTvMessage? = remoteMessages.current()

    fun acknowledgeRemoteMessage() {
        remoteMessages.acknowledge()
    }

    fun hideRemoteMessages() {
        remoteMessages.hideAll()
    }

    fun pauseLockForMessageParents() {
        runOnMain {
            removeView(lockView)
            lockView = null
        }
    }

    private fun openMessageParentsFromLock() {
        controller.markMessageParentsVisible(true)
        pauseLockForMessageParents()
        val intent = Intent(appContext, com.ashish.kidsscreenbreak.ui.MessageParentsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    private fun refreshLockNow() {
        val view = lockView ?: return
        val state = controller.state
        val now = controller.now()
        val left = (state.lockUntilEpochMs - now).coerceAtLeast(0L)
        view.findViewById<TextView>(R.id.lockCountdown).text = countdownClock(left)
        view.findViewById<TextView>(R.id.lockUnlockAt).text =
            appContext.getString(R.string.unlocks_at, TimeFmt.twelveHour(state.lockUntilEpochMs, controller.tz()))
    }

    private fun hideWarningNow() {
        hideWarnRunnable?.let { handler.removeCallbacks(it) }
        hideWarnRunnable = null
        removeView(warnView)
        warnView = null
    }

    private fun hidePinNow() {
        removeView(pinView)
        pinView = null
        pinBuffer = StringBuilder()
    }

    private fun bindPinPad(view: View) {
        val keys = listOf(
            R.id.key0, R.id.key1, R.id.key2, R.id.key3, R.id.key4,
            R.id.key5, R.id.key6, R.id.key7, R.id.key8, R.id.key9,
        )
        keys.forEachIndexed { digit, id ->
            view.findViewById<Button>(id).setOnClickListener { appendDigit(view, digit) }
        }
        view.findViewById<Button>(R.id.keyClear).setOnClickListener {
            pinBuffer = StringBuilder()
            renderPin(view, "")
        }
        view.findViewById<Button>(R.id.keyCancel).setOnClickListener { cancelPin() }
        view.findViewById<Button>(R.id.keyOk).setOnClickListener { submitPin(view) }
        view.isFocusableInTouchMode = true
        view.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                    appendDigit(view, keyCode - KeyEvent.KEYCODE_0)
                    true
                }
                KeyEvent.KEYCODE_DEL -> {
                    if (pinBuffer.isNotEmpty()) pinBuffer.deleteCharAt(pinBuffer.length - 1)
                    renderPin(view, "")
                    true
                }
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                    if (pinBuffer.length == 4) submitPin(view)
                    false
                }
                else -> false
            }
        }
        renderPin(view, "")
    }

    private fun appendDigit(view: View, digit: Int) {
        if (controller.pinLockoutRemainingMs() > 0L) {
            renderPin(view, "")
            return
        }
        if (pinBuffer.length >= 4) return
        pinBuffer.append(digit)
        renderPin(view, "")
        if (pinBuffer.length == 4) submitPin(view)
    }

    private fun renderPin(view: View, message: String) {
        val dots = "•".repeat(pinBuffer.length).padEnd(4, '○')
        view.findViewById<TextView>(R.id.pinDots).text = dots
        val lockout = controller.pinLockoutRemainingMs()
        view.findViewById<TextView>(R.id.pinMessage).text = if (lockout > 0L) {
            appContext.getString(R.string.pin_locked, countdownClock(lockout))
        } else {
            message
        }
    }

    private fun submitPin(view: View) {
        val pin = pinBuffer.toString()
        val ok = when (pinMode) {
            PinActivity.MODE_OVERRIDE, PinActivity.MODE_UNLOCK -> controller.unlockAndReset(pin)
            PinActivity.MODE_PAUSE -> controller.pauseForToday(pin)
            else -> controller.grantParentGrace(pin)
        }
        if (ok) {
            hidePinNow()
        } else {
            pinBuffer = StringBuilder()
            renderPin(view, appContext.getString(R.string.pin_wrong))
            if (pinMode == PinActivity.MODE_GATE && controller.pinLockoutRemainingMs() == 0L) {
                hidePinNow()
                com.ashish.kidsscreenbreak.service.EyeBreakAccessibilityService.goHome()
            }
        }
    }

    private fun cancelPin() {
        val mode = pinMode
        hidePinNow()
        if (mode == PinActivity.MODE_GATE) {
            com.ashish.kidsscreenbreak.service.EyeBreakAccessibilityService.goHome()
        }
    }

    private fun addOverlay(view: View, params: WindowManager.LayoutParams): Boolean {
        for (type in overlayTypes()) {
            params.type = type
            try {
                wm.addView(view, params)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun removeView(view: View?) {
        if (view == null) return
        try {
            wm.removeView(view)
        } catch (_: Exception) {
        }
    }

    private fun overlayTypes(): IntArray {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intArrayOf(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        } else {
            @Suppress("DEPRECATION")
            intArrayOf(
                WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT,
                WindowManager.LayoutParams.TYPE_TOAST,
            )
        }
    }

    private fun lockParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayTypes().first(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }
    }

    private fun warnParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayTypes().first(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 40
            y = 40
        }
    }

    private fun pinParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayTypes().first(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
    }

    private fun startLockActivity() {
        val intent = Intent(appContext, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        appContext.startActivity(intent)
    }

    private fun startPinActivity(mode: String) {
        val intent = Intent(appContext, PinActivity::class.java)
            .putExtra(PinActivity.EXTRA_MODE, mode)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
    }

    companion object {
        const val WARNING_MS = 14_000L

        fun countdownClock(ms: Long): String {
            val totalSec = ((ms + 999) / 1000).coerceAtLeast(0)
            val minutes = totalSec / 60
            val seconds = totalSec % 60
            return String.format("%d:%02d", minutes, seconds)
        }
    }
}
