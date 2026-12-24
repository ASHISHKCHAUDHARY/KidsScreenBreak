package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.widget.Button
import android.widget.TextView
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.EyeBreakEngine
import com.ashish.kidsscreenbreak.core.TimeFmt
import com.ashish.kidsscreenbreak.service.MonitorService
import java.lang.ref.WeakReference

class LockActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            bind()
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showing = WeakReference(this)
        MonitorService.start(this)
        setContentView(R.layout.overlay_lock)
        findViewById<Button>(R.id.btnMessageParents).setOnClickListener {
            AppController.get(this).markMessageParentsVisible(true)
            startActivity(Intent(this, MessageParentsActivity::class.java))
        }
        findViewById<Button>(R.id.btnParentOverride).setOnClickListener {
            startActivity(
                Intent(this, PinActivity::class.java)
                    .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_OVERRIDE),
            )
        }
        findViewById<Button>(R.id.btnMessageParents).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    override fun onBackPressed() {
        // Lock stays up until the break ends or a parent overrides it.
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
        return super.dispatchKeyEvent(event)
    }

    private fun bind() {
        val controller = AppController.get(this)
        val state = controller.state
        val now = controller.now()
        if (!EyeBreakEngine.isLocked(state, now)) {
            finish()
            return
        }
        if (controller.messageParentsVisible) return
        val left = (state.lockUntilEpochMs - now).coerceAtLeast(0L)
        findViewById<TextView>(R.id.lockCountdown).text =
            com.ashish.kidsscreenbreak.overlay.OverlayController.countdownClock(left)
        findViewById<TextView>(R.id.lockUnlockAt).text =
            getString(R.string.unlocks_at, TimeFmt.twelveHour(state.lockUntilEpochMs, controller.tz()))
    }

    companion object {
        @Volatile
        private var showing: WeakReference<LockActivity>? = null

        fun finishIfShowing() {
            showing?.get()?.runOnUiThread { showing?.get()?.finish() }
        }
    }
}
