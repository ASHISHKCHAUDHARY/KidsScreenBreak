package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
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
        findViewById<Button>(R.id.btnSpeak).setOnClickListener { speak() }
        findViewById<Button>(R.id.btnSendCustom).setOnClickListener {
            send(findViewById<EditText>(R.id.customMessage).text?.toString().orEmpty())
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

    @Deprecated("TV speech flow uses startActivityForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_SPEECH || resultCode != RESULT_OK) return
        val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (spoken.isBlank()) return
        findViewById<EditText>(R.id.customMessage).setText(spoken)
        findViewById<Button>(R.id.btnSendCustom).requestFocus()
    }

    private fun speak() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.message_speak))
        }
        if (intent.resolveActivity(packageManager) == null) {
            Toast.makeText(this, KidMessages.NO_VOICE, Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivityForResult(intent, REQ_SPEECH)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, KidMessages.NO_VOICE, Toast.LENGTH_LONG).show()
        }
    }

    private fun send(raw: String) {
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
            if (ok) Toast.makeText(this, KidMessages.SENT, Toast.LENGTH_SHORT).show()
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

    companion object {
        private const val REQ_SPEECH = 71
    }
}
