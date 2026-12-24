package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.GridLayout
import android.widget.TextView
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.NtfyAlerts

class TopicActivity : Activity() {
    private val buffer = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_topic)
        buffer.append(NtfyAlerts.sanitizeTopic(intent.getStringExtra(EXTRA_TOPIC).orEmpty()))
        val keys = findViewById<GridLayout>(R.id.topicKeys)
        val chars = ('a'..'z') + ('0'..'9') + listOf('-')
        chars.forEach { ch ->
            val button = Button(this).apply {
                text = ch.toString()
                setBackgroundResource(R.drawable.btn_tv)
                setTextColor(resources.getColor(R.color.text))
                isFocusable = true
                setOnClickListener {
                    if (buffer.length < 64) buffer.append(ch)
                    render()
                }
            }
            keys.addView(button)
        }
        findViewById<Button>(R.id.topicBackspace).setOnClickListener {
            if (buffer.isNotEmpty()) buffer.deleteCharAt(buffer.length - 1)
            render()
        }
        findViewById<Button>(R.id.topicSave).setOnClickListener {
            setResult(RESULT_OK, Intent().putExtra(EXTRA_TOPIC, NtfyAlerts.sanitizeTopic(buffer.toString())))
            finish()
        }
        render()
        keys.getChildAt(0)?.requestFocus()
    }

    private fun render() {
        findViewById<TextView>(R.id.topicValue).text =
            buffer.toString().ifBlank { getString(R.string.ntfy_topic_empty) }
    }

    companion object {
        const val EXTRA_TOPIC = "topic"
    }
}
