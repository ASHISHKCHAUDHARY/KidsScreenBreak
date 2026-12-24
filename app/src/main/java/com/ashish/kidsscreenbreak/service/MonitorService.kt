package com.ashish.kidsscreenbreak.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Display
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.overlay.OverlayController
import com.ashish.kidsscreenbreak.ui.MainActivity
import com.ashish.kidsscreenbreak.util.ScreenProbe

class MonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var controller: AppController
    private lateinit var displayManager: DisplayManager
    private var overlays: OverlayController? = null
    private var ntfyListener: NtfyMessageListener? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            controller.tick(ScreenProbe.isActive(this@MonitorService))
            ntfyListener?.sync()
            handler.postDelayed(this, 1_000L)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_DREAMING_STARTED -> ScreenProbe.dreaming = true
                Intent.ACTION_DREAMING_STOPPED -> ScreenProbe.dreaming = false
            }
            refreshScreen()
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) refreshScreen()
        }
    }

    override fun onCreate() {
        super.onCreate()
        controller = AppController.get(this)
        displayManager = getSystemService(DISPLAY_SERVICE) as DisplayManager
        overlays = OverlayController(this).also { controller.overlay = it }
        ntfyListener = NtfyMessageListener(this) { message ->
            controller.ensureOverlay()
            controller.overlay?.showRemoteMessage(message)
        }.also { it.start() }
        startInForeground()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_DREAMING_STARTED)
            addAction(Intent.ACTION_DREAMING_STOPPED)
        }
        registerReceiver(screenReceiver, filter)
        displayManager.registerDisplayListener(displayListener, handler)
        controller.ensureStarted(ScreenProbe.isActive(this))
        handler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        if (intent?.action == ACTION_SHOW_GATE) {
            overlays?.showPin(com.ashish.kidsscreenbreak.ui.PinActivity.MODE_GATE)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        ntfyListener?.stop()
        ntfyListener = null
        overlays?.hideRemoteMessages()
        handler.removeCallbacks(tickRunnable)
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        try {
            displayManager.unregisterDisplayListener(displayListener)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun refreshScreen() {
        val active = ScreenProbe.isActive(this)
        val wasActive = controller.state.screenOn
        controller.onScreen(active)
        if (active && !wasActive) ntfyListener?.nudge()
    }

    private fun startInForeground() {
        val channelId = "eyebreak_monitor"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                channelId,
                getString(R.string.monitor_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
        val launch = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.monitor_running))
            .setSmallIcon(R.drawable.ic_stat_eye)
            .setContentIntent(launch)
            .setOngoing(true)
            .build()
        startForeground(NOTIFY_ID, notification)
    }

    companion object {
        const val ACTION_SHOW_GATE = "com.ashish.kidsscreenbreak.SHOW_GATE"
        private const val NOTIFY_ID = 71

        fun start(context: Context) {
            val intent = Intent(context, MonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun showGate(context: Context) {
            val intent = Intent(context, MonitorService::class.java).setAction(ACTION_SHOW_GATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
