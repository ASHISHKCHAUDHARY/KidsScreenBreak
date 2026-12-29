package com.ashish.kidsscreenbreak

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.ashish.kidsscreenbreak.core.Effect
import com.ashish.kidsscreenbreak.core.EyeBreakConfig
import com.ashish.kidsscreenbreak.core.EyeBreakEngine
import com.ashish.kidsscreenbreak.core.EyeBreakState
import com.ashish.kidsscreenbreak.core.HomePinRules
import com.ashish.kidsscreenbreak.core.KidMessages
import com.ashish.kidsscreenbreak.core.NtfyAlerts
import com.ashish.kidsscreenbreak.core.PinLockout
import com.ashish.kidsscreenbreak.core.PinValidator
import com.ashish.kidsscreenbreak.core.ReportLogic
import com.ashish.kidsscreenbreak.core.StepResult
import com.ashish.kidsscreenbreak.data.PrefsStore
import com.ashish.kidsscreenbreak.overlay.OverlayController
import com.ashish.kidsscreenbreak.util.AppLabels
import com.ashish.kidsscreenbreak.util.MediaPauser
import com.ashish.kidsscreenbreak.util.NtfyClient
import com.ashish.kidsscreenbreak.util.PermissionHelper
import com.ashish.kidsscreenbreak.util.UsageStatsReader
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList

class AppController private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val store = PrefsStore(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val tz: TimeZone = TimeZone.getDefault()

    @Volatile
    var state: EyeBreakState = store.load()
        private set

    @Volatile
    var foregroundPackage: String = ""

    @Volatile
    var overlay: OverlayController? = null

    @Volatile
    var pendingNotice: String? = null

    @Volatile
    var messageParentsVisible: Boolean = false

    private var launchablePackages: Set<String> = emptySet()
    private var homeLaunchers: Set<String> = emptySet()
    private var imePackages: Set<String> = emptySet()
    private var packagesLoadedAtMs: Long = 0L
    private var started = false
    private var pinLockout = store.loadPinLockout()

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    fun consumeNotice(): String? {
        val notice = pendingNotice
        pendingNotice = null
        return notice
    }

    fun ensureOverlay() {
        if (overlay == null) {
            overlay = OverlayController(appContext)
        }
    }

    @Synchronized
    fun ensureStarted(screenOn: Boolean) {
        refreshPackageSets(force = homeLaunchers.isEmpty())
        if (!started) {
            apply(EyeBreakEngine.onProcessStart(store.load(), now(), tz, screenOn), sync = true)
            started = true
        }
    }

    @Synchronized
    fun onScreen(screenOn: Boolean) {
        ensureStarted(screenOn)
        if (screenOn == state.screenOn) return
        val result = if (screenOn) {
            EyeBreakEngine.onScreenOn(state, now(), tz)
        } else {
            EyeBreakEngine.onScreenOff(state, now(), tz)
        }
        apply(result, sync = true)
        render()
    }

    @Synchronized
    fun tick(screenOn: Boolean) {
        ensureStarted(screenOn)
        if (screenOn != state.screenOn) {
            onScreen(screenOn)
        }
        val now = now()
        val elapsed = if (state.lastAliveEpochMs > 0L) {
            (((now - state.lastAliveEpochMs) / 1000L).toInt()).coerceIn(1, 5)
        } else {
            1
        }
        apply(EyeBreakEngine.onTick(state, now, tz, elapsed), sync = EyeBreakEngine.isLocked(state, now))
        if (EyeBreakEngine.shouldCountWatch(state, now, tz)) {
            refreshPackageSets(force = false)
            val pkg = foregroundPackage
            val label = if (pkg.isNotBlank()) AppLabels.labelFor(appContext, pkg) else ""
            val updated = EyeBreakEngine.recordForegroundApp(
                state,
                pkg,
                label,
                launchablePackages,
                homeLaunchers,
                imePackages,
            )
            state = updated
            store.save(state, sync = false)
        }
        render()
        notifyListeners()
    }

    @Synchronized
    fun pinLockoutRemainingMs(): Long = pinLockout.remainingMs(now())

    private fun checkPin(pin: String, attempt: () -> StepResult): StepResult? {
        if (pinLockout.remainingMs(now()) > 0L || !PinValidator.isWellFormed(pin)) return null
        val result = attempt()
        pinLockout = if (result.pinAccepted) PinLockout() else pinLockout.afterFailure(now())
        store.savePinLockout(pinLockout)
        return result.takeIf { it.pinAccepted }
    }

    @Synchronized
    fun pauseForToday(pin: String): Boolean {
        val result = checkPin(pin) { EyeBreakEngine.pauseForToday(state, now(), tz, pin) } ?: return false
        apply(result, sync = true)
        pendingNotice = appContext.getString(
            R.string.notice_paused,
            com.ashish.kidsscreenbreak.core.TimeFmt.twelveHourFromMinutes(state.config.activeStartMinutes),
        )
        render()
        return true
    }

    @Synchronized
    fun startKidsMode() {
        apply(EyeBreakEngine.startKidsMode(state, now(), tz), sync = true)
        pendingNotice = appContext.getString(R.string.notice_kids_started)
        render()
    }

    @Synchronized
    fun unlockAndReset(pin: String): Boolean = unlockAndReset(pin, requirePin = true)

    @Synchronized
    fun unlockAndResetWithoutPin(): Boolean {
        val parentModeOn = EyeBreakEngine.isPausedToday(state, now(), tz)
        if (HomePinRules.unlockRequiresPin(parentModeOn)) return false
        return unlockAndReset("", requirePin = false)
    }

    private fun unlockAndReset(pin: String, requirePin: Boolean): Boolean {
        val result = if (requirePin) {
            checkPin(pin) { EyeBreakEngine.unlockAndReset(state, now(), tz, pin, true) } ?: return false
        } else {
            EyeBreakEngine.unlockAndReset(state, now(), tz, pin, false)
        }
        if (!result.pinAccepted) return false
        apply(result, sync = true)
        pendingNotice = appContext.getString(R.string.notice_unlocked)
        maybeNotifyOverride()
        render()
        return true
    }

    @Synchronized
    fun grantParentGrace(pin: String): Boolean {
        val result = checkPin(pin) { EyeBreakEngine.grantParentGrace(state, now(), pin) } ?: return false
        apply(result, sync = true)
        return true
    }

    @Synchronized
    fun updateConfig(config: EyeBreakConfig) {
        apply(EyeBreakEngine.updateConfig(state, config), sync = true)
        notifyListeners()
    }

    @Synchronized
    fun triggerTestLock() {
        apply(EyeBreakEngine.triggerTestLock(state, now(), tz), sync = true)
        render()
    }

    fun previewWarning() {
        ensureOverlay()
        overlay?.showWarning(5)
    }

    fun markMessageParentsVisible(visible: Boolean) {
        messageParentsVisible = visible
        if (!visible && EyeBreakEngine.isLocked(state, now())) {
            mainHandler.post {
                ensureOverlay()
                overlay?.showLock()
            }
        }
    }

    fun sendKidMessage(body: String, onResult: (Boolean, String) -> Unit) {
        val clean = KidMessages.clean(body)
        if (KidMessages.isBlank(clean)) {
            onResult(false, KidMessages.BLANK)
            return
        }
        val config = state.config
        if (!config.ntfyEnabled || !NtfyAlerts.isValidTopic(config.ntfyTopic)) {
            onResult(false, KidMessages.NOT_SETUP)
            return
        }
        NtfyClient.send(
            config.ntfyTopic,
            KidMessages.titleFor(clean),
            clean,
            KidMessages.priorityFor(clean),
        ) { ok, message ->
            mainHandler.post { onResult(ok, if (ok) KidMessages.SENT else message) }
        }
    }

    fun sendTestAlert(onResult: (Boolean, String) -> Unit) {
        val config = state.config
        if (!config.ntfyEnabled) {
            onResult(false, "Turn on Phone Alerts first")
            return
        }
        NtfyClient.send(config.ntfyTopic, NtfyAlerts.TEST_TITLE, NtfyAlerts.TEST_BODY) { ok, message ->
            mainHandler.post { onResult(ok, message) }
        }
    }

    @Synchronized
    fun shouldGate(packageName: String): Boolean =
        EyeBreakEngine.shouldGatePackage(state, now(), tz, packageName)

    fun reportLaunchable(): Set<String> {
        refreshPackageSets(force = false)
        return launchablePackages
    }

    fun reportHomeLaunchers(): Set<String> {
        refreshPackageSets(force = false)
        return homeLaunchers
    }

    fun reportImePackages(): Set<String> {
        refreshPackageSets(force = false)
        return imePackages
    }

    fun todayReportApps(): List<Triple<String, String, Int>> {
        refreshPackageSets(force = false)
        val usage = if (PermissionHelper.hasUsageAccess(appContext)) {
            val now = now()
            val watching = state.screenOn &&
                !EyeBreakEngine.isLocked(state, now) &&
                EyeBreakEngine.isKidsModeActive(state, now, tz)
            UsageStatsReader.todaySeconds(
                appContext,
                now,
                tz,
                com.ashish.kidsscreenbreak.core.UsageIntervals.watchIntervals(state.report, now, watching),
            )
        } else {
            null
        }
        val seconds = usage ?: state.report.appSeconds
        val labels = seconds.keys.associateWith { pkg ->
            state.report.appLabels[pkg] ?: AppLabels.labelFor(appContext, pkg)
        }
        return ReportLogic.visibleApps(
            seconds,
            labels,
            launchablePackages,
            homeLaunchers,
            imePackages,
        )
    }

    fun now(): Long = System.currentTimeMillis()

    fun tz(): TimeZone = tz

    private fun maybeNotifyBreakStart() {
        val config = state.config
        if (!config.ntfyEnabled || !config.ntfyOnBreakStart) return
        val top = todayReportApps().take(3).map { it.second to it.third }
        val body = NtfyAlerts.breakStartBody(
            state.lockUntilEpochMs,
            config.breakDurationMinutes,
            top,
            tz,
        )
        NtfyClient.send(config.ntfyTopic, NtfyAlerts.BREAK_START_TITLE, body)
    }

    private fun maybeNotifyBreakEnd() {
        val config = state.config
        if (!config.ntfyEnabled || !config.ntfyOnBreakEnd) return
        NtfyClient.send(config.ntfyTopic, NtfyAlerts.BREAK_END_TITLE, NtfyAlerts.breakEndBody(now(), tz))
    }

    private fun maybeNotifyOverride() {
        val config = state.config
        if (!config.ntfyEnabled || !config.ntfyOnOverride) return
        NtfyClient.send(config.ntfyTopic, NtfyAlerts.OVERRIDE_TITLE, NtfyAlerts.overrideBody())
    }

    private fun refreshPackageSets(force: Boolean) {
        val now = now()
        if (!force && packagesLoadedAtMs > 0L && now - packagesLoadedAtMs < 60_000L) return
        homeLaunchers = AppLabels.homeLauncherPackages(appContext)
        launchablePackages = AppLabels.launchablePackages(appContext)
        imePackages = AppLabels.imePackages(appContext)
        packagesLoadedAtMs = now
    }

    private fun apply(result: StepResult, sync: Boolean) {
        val previous = state
        val now = now()
        val wasLocked = EyeBreakEngine.isLocked(previous, now)
        state = result.state
        val nowLocked = EyeBreakEngine.isLocked(state, now)
        if (!wasLocked && nowLocked) maybeNotifyBreakStart()
        if (wasLocked && !nowLocked) maybeNotifyBreakEnd()
        val persist = sync || result.effects.contains(Effect.PERSIST) ||
            result.effects.contains(Effect.SHOW_LOCK)
        store.save(state, sync = persist || result.effects.contains(Effect.SHOW_LOCK))
        if (result.effects.contains(Effect.PAUSE_MEDIA)) {
            MediaPauser.pausePlayback(appContext)
        }
        mainHandler.post { handleEffects(result.effects) }
        notifyListeners()
    }

    private fun handleEffects(effects: Set<Effect>) {
        ensureOverlay()
        val overlays = overlay ?: return
        if (effects.contains(Effect.HIDE_WARN)) overlays.hideWarning()
        if (effects.contains(Effect.SHOW_WARN_FIVE)) overlays.showWarning(5)
        if (effects.contains(Effect.SHOW_WARN_ONE)) overlays.showWarning(1)
        if (effects.contains(Effect.HIDE_LOCK)) overlays.hideLock()
        if (!messageParentsVisible &&
            (effects.contains(Effect.SHOW_LOCK) || EyeBreakEngine.isLocked(state, now()))
        ) {
            overlays.showLock()
        }
    }

    private fun render() {
        mainHandler.post {
            ensureOverlay()
            val overlays = overlay ?: return@post
            if (EyeBreakEngine.isLocked(state, now())) {
                if (!messageParentsVisible) {
                    overlays.showLock()
                    overlays.refreshLock()
                }
            } else {
                overlays.hideLock()
            }
        }
    }

    private fun notifyListeners() {
        mainHandler.post { listeners.forEach { it.invoke() } }
    }

    companion object {
        @Volatile
        private var instance: AppController? = null

        fun get(context: Context): AppController {
            return instance ?: synchronized(this) {
                instance ?: AppController(context).also { instance = it }
            }
        }
    }
}
