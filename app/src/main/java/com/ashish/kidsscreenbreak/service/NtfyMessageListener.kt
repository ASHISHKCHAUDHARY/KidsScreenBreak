package com.ashish.kidsscreenbreak.service

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.core.NtfyAlerts
import com.ashish.kidsscreenbreak.core.RemoteInboxSession
import com.ashish.kidsscreenbreak.core.RemoteTvMessage
import com.ashish.kidsscreenbreak.data.PrefsStore
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class NtfyMessageListener(
    context: android.content.Context,
    private val onMessage: (RemoteTvMessage) -> Unit,
) {
    private val appContext = context.applicationContext
    private val store = PrefsStore(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Object()

    @Volatile
    private var running = false

    @Volatile
    private var connection: HttpURLConnection? = null

    @Volatile
    private var activeTopic: String = ""

    @Volatile
    private var pendingWake = false

    private var worker: Thread? = null

    fun start() {
        if (running) return
        running = true
        worker = Thread({ loop() }, "eyebreak-ntfy-listen").also {
            it.isDaemon = true
            it.start()
        }
    }

    fun stop() {
        running = false
        disconnect()
        synchronized(lock) { lock.notifyAll() }
        worker?.interrupt()
        worker = null
        activeTopic = ""
    }

    fun nudge() {
        pendingWake = true
        disconnect()
        synchronized(lock) { lock.notifyAll() }
    }

    fun sync() {
        val config = AppController.get(appContext).state.config
        val topic = NtfyAlerts.sanitizeTopic(config.ntfyTopic)
        val want = config.ntfyEnabled && NtfyAlerts.isValidTopic(topic)
        if (!want || (activeTopic.isNotBlank() && topic != activeTopic)) {
            disconnect()
            synchronized(lock) { lock.notifyAll() }
        }
    }

    private fun loop() {
        var backoffIndex = 0
        var forceLiveOnly = false
        while (running) {
            val config = AppController.get(appContext).state.config
            val topic = NtfyAlerts.sanitizeTopic(config.ntfyTopic)
            if (!config.ntfyEnabled || !NtfyAlerts.isValidTopic(topic)) {
                activeTopic = ""
                waitMs(1_000L)
                continue
            }
            if (topic != activeTopic) {
                activeTopic = topic
                forceLiveOnly = false
                backoffIndex = 0
            }
            val seen = store.loadNtfySeen(topic)
            val lastId = seen.first
            val since = if (!forceLiveOnly && lastId.isNotBlank()) lastId else ""
            val session = RemoteInboxSession(
                seenIds = seen.second,
                freshConnectStartedAtMs = if (since.isBlank()) System.currentTimeMillis() else null,
            )
            var connected = false
            try {
                val conn = open(topic, since)
                connection = conn
                val code = conn.responseCode
                if (code !in 200..299) {
                    if (since.isNotBlank()) forceLiveOnly = true
                    throw IllegalStateException("ntfy HTTP $code")
                }
                connected = true
                forceLiveOnly = false
                backoffIndex = 0
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                    while (running) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) continue
                        val message = session.consider(line)
                        store.saveNtfySeen(topic, session.lastSeenId(), session.seenIds())
                        if (message != null) {
                            mainHandler.post { onMessage(message) }
                        }
                    }
                }
            } catch (e: Exception) {
                if (running) Log.w(TAG, "ntfy listen dropped", e)
            } finally {
                disconnect()
            }
            if (!running) break
            if (!connected) {
                waitMs(BACKOFF_MS[backoffIndex.coerceAtMost(BACKOFF_MS.lastIndex)])
                if (backoffIndex < BACKOFF_MS.lastIndex) backoffIndex++
            } else {
                waitMs(BACKOFF_MS[0])
                backoffIndex = 0
            }
        }
    }

    private fun open(topic: String, since: String): HttpURLConnection {
        return (URL(NtfyAlerts.subscribeUrl(topic, since)).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 0
            useCaches = false
            setRequestProperty("Accept", "application/x-ndjson")
        }
    }

    private fun disconnect() {
        try {
            connection?.disconnect()
        } catch (_: Exception) {
        }
        connection = null
    }

    private fun waitMs(ms: Long) {
        synchronized(lock) {
            if (!running || pendingWake) {
                pendingWake = false
                return
            }
            try {
                lock.wait(ms)
            } catch (_: InterruptedException) {
            }
            pendingWake = false
        }
    }

    companion object {
        private const val TAG = "EyeBreakNtfyListen"
        private val BACKOFF_MS = longArrayOf(5_000L, 15_000L, 30_000L, 60_000L)
    }
}
