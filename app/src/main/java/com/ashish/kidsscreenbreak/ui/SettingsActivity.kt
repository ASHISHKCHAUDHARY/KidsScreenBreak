package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.EyeBreakConfig
import com.ashish.kidsscreenbreak.core.NtfyAlerts
import com.ashish.kidsscreenbreak.core.PinValidator
import com.ashish.kidsscreenbreak.core.TimeFmt
import com.ashish.kidsscreenbreak.util.PermissionHelper

class SettingsActivity : Activity() {
    private lateinit var controller: AppController
    private var config: EyeBreakConfig = EyeBreakConfig()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        controller = AppController.get(this)
        config = controller.state.config
        bindRows()
        findViewById<Button>(R.id.rowLimit).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        bindPermissions()
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    @Deprecated("TV remote flow uses startActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQ_NEW_PIN -> {
                val pin = data?.getStringExtra(PinActivity.EXTRA_NEW_PIN).orEmpty()
                if (PinValidator.isWellFormed(pin)) {
                    config = config.copy(pin = pin)
                    save()
                    refresh()
                }
            }
            REQ_TOPIC -> {
                val topic = NtfyAlerts.sanitizeTopic(data?.getStringExtra(TopicActivity.EXTRA_TOPIC).orEmpty())
                config = config.copy(ntfyTopic = topic)
                save()
                refresh()
            }
        }
    }

    private fun bindRows() {
        stepper(R.id.rowLimit, { config = config.copy(watchLimitMinutes = (config.watchLimitMinutes - 5).coerceAtLeast(5)) }) {
            config = config.copy(watchLimitMinutes = (config.watchLimitMinutes + 5).coerceAtMost(240))
        }
        stepper(R.id.rowBreak, { config = config.copy(breakDurationMinutes = (config.breakDurationMinutes - 5).coerceAtLeast(5)) }) {
            config = config.copy(breakDurationMinutes = (config.breakDurationMinutes + 5).coerceAtMost(180))
        }
        stepper(R.id.rowStart, {
            config = config.copy(activeStartMinutes = (config.activeStartMinutes - 30).coerceAtLeast(0))
        }) {
            config = config.copy(activeStartMinutes = (config.activeStartMinutes + 30).coerceAtMost(config.activeEndMinutes - 30))
        }
        stepper(R.id.rowEnd, {
            config = config.copy(activeEndMinutes = (config.activeEndMinutes - 30).coerceAtLeast(config.activeStartMinutes + 30))
        }) {
            config = config.copy(activeEndMinutes = (config.activeEndMinutes + 30).coerceAtMost(24 * 60))
        }
        findViewById<Button>(R.id.rowLockSettings).setOnClickListener {
            config = config.copy(lockSettings = !config.lockSettings)
            refresh()
        }
        findViewById<Button>(R.id.rowLockPlay).setOnClickListener {
            config = config.copy(lockPlayStore = !config.lockPlayStore)
            refresh()
        }
        findViewById<Button>(R.id.rowChangePin).setOnClickListener {
            startActivityForResult(
                Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_NEW_PIN),
                REQ_NEW_PIN,
            )
        }
        findViewById<Button>(R.id.rowNtfyEnabled).setOnClickListener {
            val enabled = !config.ntfyEnabled
            val topic = if (enabled && config.ntfyTopic.isBlank()) NtfyAlerts.generateTopic() else config.ntfyTopic
            config = config.copy(ntfyEnabled = enabled, ntfyTopic = topic)
            refresh()
        }
        findViewById<Button>(R.id.rowNtfyTopic).setOnClickListener {
            startActivityForResult(
                Intent(this, TopicActivity::class.java).putExtra(TopicActivity.EXTRA_TOPIC, config.ntfyTopic),
                REQ_TOPIC,
            )
        }
        findViewById<Button>(R.id.rowNtfyGenerate).setOnClickListener {
            config = config.copy(ntfyTopic = NtfyAlerts.generateTopic())
            refresh()
        }
        findViewById<Button>(R.id.rowNtfyTest).setOnClickListener {
            save()
            controller.sendTestAlert { _, message ->
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
        findViewById<Button>(R.id.rowNtfyBreakStart).setOnClickListener {
            config = config.copy(ntfyOnBreakStart = !config.ntfyOnBreakStart)
            refresh()
        }
        findViewById<Button>(R.id.rowNtfyBreakEnd).setOnClickListener {
            config = config.copy(ntfyOnBreakEnd = !config.ntfyOnBreakEnd)
            refresh()
        }
        findViewById<Button>(R.id.rowNtfyOverride).setOnClickListener {
            config = config.copy(ntfyOnOverride = !config.ntfyOnOverride)
            refresh()
        }
        findViewById<Button>(R.id.rowTestWarning).setOnClickListener {
            save()
            controller.previewWarning()
        }
        findViewById<Button>(R.id.rowTestLock).setOnClickListener {
            save()
            controller.triggerTestLock()
            finish()
        }
        findViewById<Button>(R.id.rowSave).setOnClickListener {
            save()
            finish()
        }
        findViewById<TextView>(R.id.permOverlay).setOnClickListener {
            startActivity(PermissionHelper.overlaySettingsIntent(this))
        }
        findViewById<TextView>(R.id.permA11y).setOnClickListener {
            startActivity(PermissionHelper.accessibilitySettingsIntent())
        }
        findViewById<TextView>(R.id.permUsage).setOnClickListener {
            startActivity(PermissionHelper.usageAccessIntent())
        }
        refresh()
        bindPermissions()
    }

    private fun stepper(id: Int, dec: () -> Unit, inc: () -> Unit) {
        val row = findViewById<Button>(id)
        row.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    dec(); refresh(); true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    inc(); refresh(); true
                }
                else -> false
            }
        }
        row.setOnClickListener {
            inc(); refresh()
        }
    }

    private fun save() {
        controller.updateConfig(config)
    }

    private fun refresh() {
        findViewById<Button>(R.id.rowLimit).text = getString(R.string.set_limit, config.watchLimitMinutes)
        findViewById<Button>(R.id.rowBreak).text = getString(R.string.set_break, config.breakDurationMinutes)
        findViewById<Button>(R.id.rowStart).text = getString(R.string.set_start, TimeFmt.clockHm(config.activeStartMinutes))
        findViewById<Button>(R.id.rowEnd).text = getString(R.string.set_end, TimeFmt.clockHm(config.activeEndMinutes))
        findViewById<Button>(R.id.rowLockSettings).text = getString(R.string.set_lock_settings, onOff(config.lockSettings))
        findViewById<Button>(R.id.rowLockPlay).text = getString(R.string.set_lock_play, onOff(config.lockPlayStore))
        findViewById<Button>(R.id.rowChangePin).text = getString(R.string.set_change_pin)
        findViewById<Button>(R.id.rowNtfyEnabled).text = getString(R.string.ntfy_enable, onOff(config.ntfyEnabled))
        val topicLabel = config.ntfyTopic.ifBlank { getString(R.string.ntfy_topic_empty) }
        findViewById<Button>(R.id.rowNtfyTopic).text = getString(R.string.ntfy_topic, topicLabel)
        findViewById<Button>(R.id.rowNtfyBreakStart).text = getString(R.string.ntfy_break_start, onOff(config.ntfyOnBreakStart))
        findViewById<Button>(R.id.rowNtfyBreakEnd).text = getString(R.string.ntfy_break_end, onOff(config.ntfyOnBreakEnd))
        findViewById<Button>(R.id.rowNtfyOverride).text = getString(R.string.ntfy_override, onOff(config.ntfyOnOverride))
        findViewById<TextView>(R.id.settingsHint).text = getString(R.string.settings_hint)
    }

    private fun bindPermissions() {
        bindPerm(R.id.permOverlay, R.string.perm_overlay, PermissionHelper.canDrawOverlays(this))
        bindPerm(R.id.permA11y, R.string.perm_a11y_full, PermissionHelper.isAccessibilityEnabled(this))
        bindPerm(R.id.permUsage, R.string.perm_usage, PermissionHelper.hasUsageAccess(this))
        bindAdmin()
    }

    private fun bindPerm(id: Int, label: Int, enabled: Boolean) {
        val view = findViewById<TextView>(id)
        val state = if (enabled) getString(R.string.perm_on) else getString(R.string.perm_off_open)
        view.text = getString(R.string.perm_line, getString(label), state)
        view.setBackgroundResource(if (enabled) R.drawable.badge_ok else R.drawable.badge_off)
    }

    private fun bindAdmin() {
        val admin = findViewById<TextView>(R.id.permAdmin)
        if (!PermissionHelper.isDeviceAdminSupported(this)) {
            admin.text = getString(R.string.perm_admin_unsupported)
            admin.isFocusable = false
            admin.isClickable = false
            admin.setOnClickListener(null)
            return
        }
        val on = PermissionHelper.isAdminActive(this)
        admin.text = getString(
            R.string.perm_line,
            getString(R.string.perm_admin),
            if (on) getString(R.string.perm_on) else getString(R.string.perm_off_open),
        )
        admin.isFocusable = !on
        admin.isClickable = !on
        admin.setOnClickListener {
            if (!PermissionHelper.isAdminActive(this)) {
                startActivity(PermissionHelper.adminIntent(this))
            }
        }
    }

    private fun onOff(value: Boolean) = if (value) getString(R.string.perm_on) else getString(R.string.perm_off)

    companion object {
        private const val REQ_NEW_PIN = 41
        private const val REQ_TOPIC = 42
    }
}
