package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.KidMessages
import com.ashish.kidsscreenbreak.service.MonitorService

class MessageParentsActivity : Activity() {
    private lateinit var controller: AppController
    private var lastSendAtMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_message_parents)
        controller = AppController.get(this)
        MonitorService.start(this)
        findViewById<Button>(R.id.btnMessageBack).setOnClickListener { finish() }
        val presetIds = intArrayOf(R.id.preset0, R.id.preset1, R.id.preset2, R.id.preset3, R.id.preset4)
        presetIds.forEachIndexed { index, id ->
            val button = findViewById<Button>(id)
            button.text = KidMessages.PRESETS[index]
            button.setOnClickListener { send(KidMessages.PRESETS[index]) }
        }
        val input = findViewById<EditText>(R.id.customMessage)
        findViewById<Button>(R.id.btnSendCustom).setOnClickListener {
            send(input.text?.toString().orEmpty(), input)
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEND) return@setOnEditorActionListener false
            send(input.text?.toString().orEmpty(), input)
            false
        }
        input.setOnKeyListener { _, keyCode, event ->
            val target = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> R.id.preset0
                KeyEvent.KEYCODE_DPAD_RIGHT -> R.id.btnSendCustom
                else -> return@setOnKeyListener false
            }
            if (event.action == KeyEvent.ACTION_DOWN) findViewById<Button>(target).requestFocus()
            true
        }
        findViewById<Button>(R.id.preset0).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        controller.markMessageParentsVisible(true)
    }

    override fun onDestroy() {
        controller.markMessageParentsVisible(false)
        super.onDestroy()
    }

    private fun send(raw: String, input: EditText? = null) {
        val now = controller.now()
        if (now - lastSendAtMs < KidMessages.COOLDOWN_MS) return
        if (KidMessages.isBlank(raw)) {
            showStatus(KidMessages.BLANK, ok = false)
            return
        }
        val config = controller.state.config
        if (!config.ntfyEnabled || config.ntfyTopic.isBlank()) {
            showStatus(KidMessages.NOT_SETUP, ok = false)
            return
        }
        lastSendAtMs = now
        controller.sendKidMessage(raw) { ok, message ->
            showStatus(message, ok)
            if (ok) {
                if (input?.text?.toString() == raw) input.setText("")
                Toast.makeText(this, KidMessages.SENT, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showStatus(message: String, ok: Boolean) {
        val status = findViewById<TextView>(R.id.messageStatus)
        status.text = message
        status.setTextColor(
            @Suppress("DEPRECATION")
            resources.getColor(if (ok) R.color.ok else R.color.danger),
        )
    }
}
