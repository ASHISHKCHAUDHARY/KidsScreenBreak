package com.ashish.kidsscreenbreak.util

import android.util.Log
import com.ashish.kidsscreenbreak.core.NtfyAlerts
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object NtfyClient {
    private val executor = Executors.newSingleThreadExecutor()
    private const val TAG = "EyeBreakNtfy"

    fun send(
        topic: String,
        title: String,
        body: String,
        priority: String? = null,
        onResult: ((Boolean, String) -> Unit)? = null,
    ) {
        if (!NtfyAlerts.isValidTopic(topic)) {
            onResult?.invoke(false, "Set a valid ntfy topic first")
            return
        }
        if (body.isBlank()) {
            onResult?.invoke(false, "Message is empty")
            return
        }
        val payload = body.toByteArray(Charsets.UTF_8)
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(NtfyAlerts.topicUrl(topic)).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    doOutput = true
                    setFixedLengthStreamingMode(payload.size)
                    setRequestProperty("Title", title)
                    setRequestProperty("X-Title", title)
                    setRequestProperty("X-Tags", NtfyAlerts.OUT_TAG)
                    if (!priority.isNullOrBlank()) {
                        setRequestProperty("Priority", priority)
                        setRequestProperty("X-Priority", priority)
                    }
                    setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                }
                connection.outputStream.use { it.write(payload) }
                val code = connection.responseCode
                if (code in 200..299) {
                    onResult?.invoke(true, "Test alert sent!")
                } else {
                    onResult?.invoke(false, "ntfy HTTP $code")
                }
            } catch (e: Exception) {
                Log.w(TAG, "ntfy send failed", e)
                onResult?.invoke(false, e.message ?: "Network error")
            } finally {
                connection?.disconnect()
            }
        }
    }
}
