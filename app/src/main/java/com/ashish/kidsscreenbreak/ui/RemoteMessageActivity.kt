package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Button
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.overlay.RemoteMessageOverlay
import com.ashish.kidsscreenbreak.service.MonitorService
import java.lang.ref.WeakReference

class RemoteMessageActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showing = WeakReference(this)
        MonitorService.start(this)
        setContentView(R.layout.overlay_remote_message)
        findViewById<Button>(R.id.btnRemoteOk).setOnClickListener { acknowledge() }
        bindCurrent()
    }

    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        bindCurrent()
    }

    override fun onResume() {
        super.onResume()
        bindCurrent()
    }

    override fun onBackPressed() {
        // Stay until OK — Got it! is pressed.
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return true
        return super.dispatchKeyEvent(event)
    }

    private fun bindCurrent() {
        val controller = AppController.get(this)
        controller.ensureOverlay()
        val message = controller.overlay?.currentRemoteMessage()
        if (message == null) {
            finish()
            return
        }
        RemoteMessageOverlay.bind(window.decorView, message, this)
        findViewById<Button>(R.id.btnRemoteOk).requestFocus()
    }

    private fun acknowledge() {
        val controller = AppController.get(this)
        controller.ensureOverlay()
        controller.overlay?.acknowledgeRemoteMessage()
        val next = controller.overlay?.currentRemoteMessage()
        if (next == null) finish() else bindCurrent()
    }

    companion object {
        @Volatile
        private var showing: WeakReference<RemoteMessageActivity>? = null

        fun finishIfShowing() {
            showing?.get()?.runOnUiThread { showing?.get()?.finish() }
        }
    }
}
