package com.ashish.kidsscreenbreak.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.ashish.kidsscreenbreak.AppController
import com.ashish.kidsscreenbreak.R
import com.ashish.kidsscreenbreak.core.EyeBreakEngine
import com.ashish.kidsscreenbreak.core.HomePinRules
import com.ashish.kidsscreenbreak.core.ReportLogic
import com.ashish.kidsscreenbreak.core.TimeFmt
import com.ashish.kidsscreenbreak.service.MonitorService
import com.ashish.kidsscreenbreak.util.PermissionHelper
import com.ashish.kidsscreenbreak.util.ScreenProbe

class MainActivity : Activity() {
    private lateinit var controller: AppController
    private val handler = Handler(Looper.getMainLooper())
    private val listener = { bind() }
    private val hideNotice = Runnable {
        findViewById<TextView>(R.id.noticeBanner).visibility = View.GONE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        controller = AppController.get(this)
        MonitorService.start(this)
        controller.ensureStarted(ScreenProbe.isActive(this))

        findViewById<View>(R.id.tilePrimary).setOnClickListener { onPrimaryTile() }
        findViewById<View>(R.id.tileReport).setOnClickListener {
            startActivity(Intent(this, ReportActivity::class.java))
        }
        findViewById<View>(R.id.tileUnlock).setOnClickListener { onUnlockTile() }
        findViewById<View>(R.id.tileSettings).setOnClickListener { openSettings() }
        findViewById<View>(R.id.tileMessageParents).setOnClickListener {
            startActivity(Intent(this, MessageParentsActivity::class.java))
        }
        findViewById<TextView>(R.id.permWarning).setOnClickListener { openSettings() }
        findViewById<View>(R.id.tilePrimary).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        MonitorService.start(this)
        controller.addListener(listener)
        bind()
        showPendingNotice()
        val state = controller.state
        if (EyeBreakEngine.isLocked(state, controller.now()) && !controller.messageParentsVisible) {
            controller.overlay?.showLock()
        }
    }

    override fun onPause() {
        controller.removeListener(listener)
        handler.removeCallbacks(hideNotice)
        super.onPause()
    }

    private fun openSettings() {
        startActivity(
            Intent(this, PinActivity::class.java)
                .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_SETTINGS),
        )
    }

    private fun onPrimaryTile() {
        val state = controller.state
        val now = controller.now()
        if (EyeBreakEngine.isPausedToday(state, now, controller.tz())) {
            if (!HomePinRules.startKidsModeRequiresPin()) {
                controller.startKidsMode()
                bind()
                showPendingNotice()
            }
        } else if (HomePinRules.pauseRequiresPin()) {
            startActivity(
                Intent(this, PinActivity::class.java)
                    .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_PAUSE),
            )
        }
    }

    private fun onUnlockTile() {
        val state = controller.state
        val now = controller.now()
        val parentModeOn = EyeBreakEngine.isPausedToday(state, now, controller.tz())
        if (!HomePinRules.unlockRequiresPin(parentModeOn)) {
            controller.unlockAndResetWithoutPin()
            bind()
            showPendingNotice()
        } else {
            startActivity(
                Intent(this, PinActivity::class.java)
                    .putExtra(PinActivity.EXTRA_MODE, PinActivity.MODE_UNLOCK),
            )
        }
    }

    private fun bind() {
        val state = controller.state
        val now = controller.now()
        val tz = controller.tz()
        findViewById<TextView>(R.id.headerClock).text = TimeFmt.twelveHour(now, tz)
        findViewById<TextView>(R.id.headerHours).text = getString(
            R.string.header_active_hours,
            TimeFmt.twelveHourFromMinutes(state.config.activeStartMinutes),
            TimeFmt.twelveHourFromMinutes(state.config.activeEndMinutes),
        )

        val title = findViewById<TextView>(R.id.statusTitle)
        val hero = findViewById<TextView>(R.id.heroTimeLeft)
        val counting = findViewById<TextView>(R.id.countingLabel)
        val progress = findViewById<ProgressBar>(R.id.sessionProgress)
        val session = findViewById<TextView>(R.id.statSession)
        val today = findViewById<TextView>(R.id.statToday)
        val primary = findViewById<View>(R.id.tilePrimary)
        val primaryTitle = findViewById<TextView>(R.id.tilePrimaryTitle)
        val primarySub = findViewById<TextView>(R.id.tilePrimarySub)
        val unlockSub = findViewById<TextView>(R.id.tileUnlockSub)

        today.text = TimeFmt.couchDuration(ReportLogic.sessionWatchSeconds(state.report, now))
        session.text = TimeFmt.couchDuration(state.watchedSeconds)
        findViewById<TextView>(R.id.homeRule).text = TimeFmt.ruleLabel(
            state.config.watchLimitMinutes,
            state.config.breakDurationMinutes,
        )
        findViewById<TextView>(R.id.homeSessions).text = ReportLogic.homeSessionLines(
            state.report,
            now,
            tz,
            state.lockUntilEpochMs,
        ).joinToString("\n")

        val limit = state.config.watchLimitSeconds.coerceAtLeast(1)
        progress.progress = ((state.watchedSeconds * 100) / limit).coerceIn(0, 100)

        when {
            EyeBreakEngine.isLocked(state, now) -> {
                title.text = getString(R.string.status_break)
                title.setBackgroundResource(R.drawable.pill_locked)
                val left = (state.lockUntilEpochMs - now).coerceAtLeast(0L)
                hero.text = TimeFmt.durationMsLeft(left)
                counting.text = getString(
                    R.string.unlocks_at,
                    TimeFmt.twelveHour(state.lockUntilEpochMs, tz),
                )
                counting.setTextColor(getColorCompat(R.color.danger))
                progress.progress = 100
            }
            EyeBreakEngine.isPausedToday(state, now, tz) -> {
                title.text = getString(R.string.status_parent)
                title.setBackgroundResource(R.drawable.pill_active)
                hero.text = getString(R.string.status_parent)
                counting.text = getString(
                    R.string.status_parent_sub,
                    TimeFmt.twelveHourFromMinutes(state.config.activeStartMinutes),
                )
                counting.setTextColor(getColorCompat(R.color.ok))
            }
            else -> {
                title.text = getString(R.string.status_kids)
                title.setBackgroundResource(R.drawable.pill_active)
                val remaining = EyeBreakEngine.remainingWatchSeconds(state)
                hero.text = getString(R.string.status_time_left, TimeFmt.couchDuration(remaining))
                val countingNow = EyeBreakEngine.shouldCountWatch(state, now, tz)
                counting.text = if (countingNow) {
                    getString(R.string.status_counting)
                } else if (!EyeBreakEngine.inActiveHours(state.config, now, tz)) {
                    getString(R.string.status_outside_hours)
                } else {
                    getString(R.string.status_not_counting)
                }
                counting.setTextColor(getColorCompat(if (countingNow) R.color.ok else R.color.muted))
            }
        }

        if (EyeBreakEngine.isPausedToday(state, now, tz)) {
            primaryTitle.text = getString(R.string.tile_start)
            primarySub.text = getString(R.string.tile_start_sub)
            primary.setBackgroundResource(R.drawable.tile_start_bg)
            unlockSub.text = getString(R.string.tile_unlock_sub_parent)
        } else {
            primaryTitle.text = getString(R.string.tile_parents)
            primarySub.text = getString(R.string.tile_parents_sub)
            primary.setBackgroundResource(R.drawable.tile_bg)
            unlockSub.text = getString(R.string.tile_unlock_sub)
        }

        bindPermissionWarning()
    }

    private fun bindPermissionWarning() {
        val missing = mutableListOf<String>()
        if (!PermissionHelper.canDrawOverlays(this)) missing += getString(R.string.perm_overlay)
        if (!PermissionHelper.isAccessibilityEnabled(this)) missing += getString(R.string.perm_a11y)
        if (!PermissionHelper.hasUsageAccess(this)) missing += getString(R.string.perm_usage)
        val banner = findViewById<TextView>(R.id.permWarning)
        if (missing.isEmpty()) {
            banner.visibility = View.GONE
        } else {
            banner.visibility = View.VISIBLE
            banner.text = getString(R.string.perm_home_warning, missing.joinToString(", "))
        }
    }

    private fun showPendingNotice() {
        val notice = controller.consumeNotice() ?: return
        val banner = findViewById<TextView>(R.id.noticeBanner)
        banner.text = notice
        banner.visibility = View.VISIBLE
        Toast.makeText(this, notice, Toast.LENGTH_LONG).show()
        handler.removeCallbacks(hideNotice)
        handler.postDelayed(hideNotice, 5_000L)
    }

    private fun getColorCompat(id: Int): Int {
        @Suppress("DEPRECATION")
        return resources.getColor(id)
    }
}
