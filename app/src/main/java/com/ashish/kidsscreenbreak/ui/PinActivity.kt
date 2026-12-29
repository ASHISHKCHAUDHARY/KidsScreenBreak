package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Button
import android.widget.TextView
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.PinValidator
import com.ashish.kidsscreenbreak.overlay.OverlayController
import com.ashish.kidsscreenbreak.service.EyeBreakAccessibilityService
import com.ashish.kidsscreenbreak.service.MonitorService

class PinActivity : Activity() {
    private val buffer = StringBuilder()
    private lateinit var mode: String
    private lateinit var dots: TextView
    private lateinit var message: TextView
    private var firstNewPin: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MonitorService.start(this)
        setContentView(R.layout.overlay_pin)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_SETTINGS
        dots = findViewById(R.id.pinDots)
        message = findViewById(R.id.pinMessage)
        findViewById<TextView>(R.id.pinTitle).text = titleFor(mode)
        bindPad()
        render("")
        findViewById<Button>(R.id.key1).requestFocus()
    }

    override fun onBackPressed() {
        cancel()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> {
                    append(event.keyCode - KeyEvent.KEYCODE_0)
                    return true
                }
                KeyEvent.KEYCODE_DEL -> {
                    if (buffer.isNotEmpty()) buffer.deleteCharAt(buffer.length - 1)
                    render("")
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun bindPad() {
        val ids = intArrayOf(
            R.id.key0, R.id.key1, R.id.key2, R.id.key3, R.id.key4,
            R.id.key5, R.id.key6, R.id.key7, R.id.key8, R.id.key9,
        )
        ids.forEachIndexed { digit, id ->
            findViewById<Button>(id).setOnClickListener { append(digit) }
        }
        findViewById<Button>(R.id.keyClear).setOnClickListener {
            buffer.setLength(0)
            render("")
        }
        findViewById<Button>(R.id.keyCancel).setOnClickListener { cancel() }
        findViewById<Button>(R.id.keyOk).setOnClickListener { submit() }
    }

    private fun lockoutMs(): Long =
        if (mode == MODE_NEW_PIN) 0L else AppController.get(this).pinLockoutRemainingMs()

    private fun append(digit: Int) {
        if (lockoutMs() > 0L) {
            render("")
            return
        }
        if (buffer.length >= 4) return
        buffer.append(digit)
        render("")
        if (buffer.length == 4) submit()
    }

    private fun submit() {
        val pin = buffer.toString()
        if (mode == MODE_NEW_PIN) {
            submitNewPin(pin)
            return
        }
        val controller = AppController.get(this)
        val ok = when (mode) {
            MODE_PAUSE -> controller.pauseForToday(pin)
            MODE_UNLOCK, MODE_OVERRIDE -> controller.unlockAndReset(pin)
            else -> controller.grantParentGrace(pin)
        }
        if (!ok) {
            buffer.setLength(0)
            render(getString(R.string.pin_wrong))
            if (mode == MODE_GATE && lockoutMs() == 0L) {
                EyeBreakAccessibilityService.goHome()
                finish()
            }
            return
        }
        if (mode == MODE_SETTINGS) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        setResult(RESULT_OK)
        finish()
    }

    private fun submitNewPin(pin: String) {
        if (!PinValidator.isWellFormed(pin)) {
            buffer.setLength(0)
            render(getString(R.string.pin_wrong))
            return
        }
        if (firstNewPin == null) {
            firstNewPin = pin
            buffer.setLength(0)
            findViewById<TextView>(R.id.pinTitle).text = getString(R.string.set_confirm_pin, 0)
            render("")
            return
        }
        if (firstNewPin != pin) {
            firstNewPin = null
            buffer.setLength(0)
            findViewById<TextView>(R.id.pinTitle).text = getString(R.string.set_enter_new_pin, 0)
            render(getString(R.string.pin_mismatch))
            return
        }
        setResult(RESULT_OK, Intent().putExtra(EXTRA_NEW_PIN, pin))
        finish()
    }

    private fun cancel() {
        if (mode == MODE_GATE) {
            EyeBreakAccessibilityService.goHome()
        }
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun render(msg: String) {
        dots.text = "•".repeat(buffer.length).padEnd(4, '○')
        val lockout = lockoutMs()
        message.text = if (lockout > 0L) {
            getString(R.string.pin_locked, OverlayController.countdownClock(lockout))
        } else {
            msg
        }
    }

    private fun titleFor(mode: String): String = when (mode) {
        MODE_PAUSE -> getString(R.string.pin_pause)
        MODE_UNLOCK, MODE_OVERRIDE -> getString(R.string.pin_unlock)
        MODE_GATE -> getString(R.string.pin_gate)
        MODE_NEW_PIN -> getString(R.string.set_enter_new_pin, 0)
        else -> getString(R.string.pin_parent)
    }

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_NEW_PIN = "new_pin"
        const val MODE_PAUSE = "pause"
        const val MODE_UNLOCK = "unlock"
        const val MODE_OVERRIDE = "override"
        const val MODE_SETTINGS = "settings"
        const val MODE_GATE = "gate"
        const val MODE_CHANGE = "change"
        const val MODE_NEW_PIN = "new_pin"
    }
}
