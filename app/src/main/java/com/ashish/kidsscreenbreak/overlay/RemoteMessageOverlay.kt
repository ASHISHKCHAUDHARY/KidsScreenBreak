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
import android.widget.TextView
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.RemoteMessageQueue
import com.ashish.kidsscreenbreak.core.RemoteTvMessage
import com.ashish.kidsscreenbreak.core.TimeFmt
import com.ashish.kidsscreenbreak.ui.RemoteMessageActivity
import com.ashish.kidsscreenbreak.util.PermissionHelper
import java.util.TimeZone

class RemoteMessageOverlay(
    context: Context,
    private val onAcknowledged: (RemoteTvMessage) -> Unit,
) {
    private val appContext = context.applicationContext
    private val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val inflater = LayoutInflater.from(appContext)
    private val handler = Handler(Looper.getMainLooper())
    private val queue = RemoteMessageQueue()
    private var view: View? = null
    private var usingActivity = false

    fun enqueue(message: RemoteTvMessage) {
        runOnMain {
            val showNow = queue.offer(message) ?: return@runOnMain
            present(showNow)
        }
    }

    fun current(): RemoteTvMessage? = queue.current

    fun acknowledge() {
        runOnMain { acknowledgeNow() }
    }

    fun bringToFront() {
        runOnMain {
            val current = queue.current ?: return@runOnMain
            if (usingActivity) {
                startActivity()
                return@runOnMain
            }
            val existing = view
            if (existing != null) {
                removeView(existing)
                view = null
            }
            present(current)
        }
    }

    fun hideAll() {
        runOnMain {
            queue.clear()
            hideNow()
            RemoteMessageActivity.finishIfShowing()
        }
    }

    private fun present(message: RemoteTvMessage) {
        if (!PermissionHelper.canDrawOverlays(appContext)) {
            usingActivity = true
            startActivity()
            return
        }
        usingActivity = false
        val card = inflater.inflate(R.layout.overlay_remote_message, null)
        bind(card, message, appContext)
        card.findViewById<Button>(R.id.btnRemoteOk).setOnClickListener { acknowledgeNow() }
        card.isFocusableInTouchMode = true
        card.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            keyCode == KeyEvent.KEYCODE_BACK
        }
        if (addOverlay(card)) {
            view = card
            card.post {
                card.findViewById<Button>(R.id.btnRemoteOk).requestFocus()
            }
        } else {
            usingActivity = true
            startActivity()
        }
    }

    private fun acknowledgeNow() {
        val shown = queue.current ?: return
        onAcknowledged(shown)
        val next = queue.acknowledge()
        hideNow()
        if (next != null) {
            present(next)
        } else {
            RemoteMessageActivity.finishIfShowing()
        }
    }

    private fun hideNow() {
        removeView(view)
        view = null
        usingActivity = false
    }

    private fun startActivity() {
        val intent = Intent(appContext, RemoteMessageActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        appContext.startActivity(intent)
    }

    private fun addOverlay(card: View): Boolean {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }
        for (type in overlayTypes()) {
            params.type = type
            try {
                wm.addView(card, params)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun removeView(card: View?) {
        if (card == null) return
        try {
            wm.removeView(card)
        } catch (_: Exception) {
        }
    }

    private fun overlayType(): Int = overlayTypes().first()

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

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
    }

    companion object {
        fun bind(root: View, message: RemoteTvMessage, context: Context) {
            root.findViewById<TextView>(R.id.remoteTitle).text = message.title
            root.findViewById<TextView>(R.id.remoteBody).text = message.body
            val sent = if (message.sentAtMs > 0L) {
                context.getString(R.string.remote_sent_at, TimeFmt.twelveHour(message.sentAtMs, TimeZone.getDefault()))
            } else {
                ""
            }
            root.findViewById<TextView>(R.id.remoteSentAt).text = sent
        }
    }
}
