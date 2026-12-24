package com.ashish.kidsscreenbreak.core

import java.util.TimeZone

object EyeBreakEngine {
    private val SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.android.tv.settings",
    )
    private val INSTALLER_PACKAGES = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
    )
    private const val PLAY_STORE = "com.android.vending"

    fun isLocked(state: EyeBreakState, nowMs: Long): Boolean =
        state.lockUntilEpochMs > nowMs

    fun isPausedToday(state: EyeBreakState, nowMs: Long, tz: TimeZone): Boolean =
        state.pausedForDate.isNotEmpty() && state.pausedForDate == TimeFmt.localDate(nowMs, tz)

    fun isKidsModeActive(state: EyeBreakState, nowMs: Long, tz: TimeZone): Boolean =
        !isPausedToday(state, nowMs, tz)

    fun inActiveHours(config: EyeBreakConfig, nowMs: Long, tz: TimeZone): Boolean {
        val minutes = TimeFmt.minutesOfDay(nowMs, tz)
        return minutes >= config.activeStartMinutes && minutes < config.activeEndMinutes
    }

    fun inParentGrace(state: EyeBreakState, nowMs: Long): Boolean =
        nowMs < state.parentGraceUntilMs

    fun shouldCountWatch(state: EyeBreakState, nowMs: Long, tz: TimeZone): Boolean =
        state.screenOn &&
            !isLocked(state, nowMs) &&
            isKidsModeActive(state, nowMs, tz) &&
            inActiveHours(state.config, nowMs, tz)

    fun remainingWatchSeconds(state: EyeBreakState): Int =
        (state.config.watchLimitSeconds - state.watchedSeconds).coerceAtLeast(0)

    fun shouldGatePackage(
        state: EyeBreakState,
        nowMs: Long,
        tz: TimeZone,
        packageName: String,
    ): Boolean {
        if (!isKidsModeActive(state, nowMs, tz)) return false
        if (inParentGrace(state, nowMs)) return false
        if (packageName in INSTALLER_PACKAGES) return true
        if (packageName in SETTINGS_PACKAGES) return state.config.lockSettings
        if (packageName == PLAY_STORE) return state.config.lockPlayStore
        return false
    }

    fun applyCalendar(state: EyeBreakState, nowMs: Long, tz: TimeZone): StepResult {
        var next = state
        val effects = mutableSetOf<Effect>()
        val today = TimeFmt.localDate(nowMs, tz)

        if (next.reportDate.isEmpty()) {
            next = next.copy(reportDate = today, report = next.report.copy(date = today))
        } else if (next.reportDate != today) {
            next = closeWatchIfOpen(next, nowMs)
            next = next.copy(
                watchedSeconds = 0,
                todayWatchSeconds = 0,
                pausedForDate = "",
                warnedFive = false,
                warnedOne = false,
                reportDate = today,
                report = DailyReport(date = today),
                openWatchStartMs = 0L,
            )
            effects += Effect.MIDNIGHT_RESET
            effects += Effect.PERSIST
            effects += Effect.HIDE_WARN
        }

        if (next.lockUntilEpochMs > 0L && nowMs >= next.lockUntilEpochMs) {
            next = endLock(next, nowMs)
            effects += Effect.HIDE_LOCK
            effects += Effect.HIDE_WARN
            effects += Effect.PERSIST
        }
        return StepResult(syncTodayTotal(next, nowMs), effects)
    }

    fun syncTodayTotal(state: EyeBreakState, nowMs: Long): EyeBreakState =
        state.copy(todayWatchSeconds = ReportLogic.sessionWatchSeconds(state.report, nowMs))

    fun onProcessStart(
        state: EyeBreakState,
        nowMs: Long,
        tz: TimeZone,
        screenOn: Boolean,
    ): StepResult {
        var result = applyCalendar(state, nowMs, tz)
        var next = result.state
        val effects = result.effects.toMutableSet()

        if (!isLocked(next, nowMs) && next.lastScreenOffEpochMs <= 0L && next.lastAliveEpochMs > 0L) {
            val gap = nowMs - next.lastAliveEpochMs
            if (gap >= next.config.breakDurationMs) {
                next = next.copy(watchedSeconds = 0, warnedFive = false, warnedOne = false)
                effects += Effect.PERSIST
            }
        }

        next = next.copy(screenOn = screenOn, lastAliveEpochMs = nowMs)
        if (screenOn) {
            val screenOnResult = onScreenOn(next.copy(screenOn = false), nowMs, tz)
            next = screenOnResult.state.copy(lastAliveEpochMs = nowMs)
            effects += screenOnResult.effects
        } else if (next.lastScreenOffEpochMs <= 0L) {
            next = next.copy(lastScreenOffEpochMs = nowMs, screenOn = false)
            effects += Effect.PERSIST
        }

        if (isLocked(next, nowMs)) effects += Effect.SHOW_LOCK
        effects += Effect.PERSIST
        return StepResult(syncTodayTotal(next, nowMs), effects)
    }

    fun onScreenOff(state: EyeBreakState, nowMs: Long, tz: TimeZone): StepResult {
        val cal = applyCalendar(state, nowMs, tz)
        var next = closeWatchIfOpen(cal.state, nowMs)
        next = next.copy(
            screenOn = false,
            lastScreenOffEpochMs = nowMs,
            lastAliveEpochMs = nowMs,
        )
        val effects = cal.effects.toMutableSet()
        effects += Effect.PERSIST
        effects += Effect.HIDE_WARN
        if (isLocked(next, nowMs)) effects += Effect.SHOW_LOCK
        return StepResult(syncTodayTotal(next, nowMs), effects)
    }

    fun onScreenOn(state: EyeBreakState, nowMs: Long, tz: TimeZone): StepResult {
        val cal = applyCalendar(state, nowMs, tz)
        var next = cal.state
        val effects = cal.effects.toMutableSet()

        if (!isLocked(next, nowMs) && next.lastScreenOffEpochMs > 0L) {
            val offDurationMs = nowMs - next.lastScreenOffEpochMs
            if (offDurationMs >= next.config.breakDurationMs) {
                next = next.copy(watchedSeconds = 0, warnedFive = false, warnedOne = false)
            }
        }

        next = next.copy(
            screenOn = true,
            lastScreenOffEpochMs = 0L,
            lastAliveEpochMs = nowMs,
        )
        effects += Effect.PERSIST
        if (isLocked(next, nowMs)) effects += Effect.SHOW_LOCK
        return StepResult(syncTodayTotal(next, nowMs), effects)
    }

    fun onTick(
        state: EyeBreakState,
        nowMs: Long,
        tz: TimeZone,
        elapsedSeconds: Int = 1,
    ): StepResult {
        val cal = applyCalendar(state, nowMs, tz)
        var next = cal.state.copy(lastAliveEpochMs = nowMs)
        val effects = cal.effects.toMutableSet()
        val steps = elapsedSeconds.coerceAtLeast(0)

        if (isLocked(next, nowMs)) {
            next = closeWatchIfOpen(next, nowMs)
            effects += Effect.SHOW_LOCK
            return StepResult(syncTodayTotal(next, nowMs), effects)
        }

        if (!shouldCountWatch(next, nowMs, tz)) {
            next = closeWatchIfOpen(next, nowMs)
            return StepResult(syncTodayTotal(next, nowMs), effects)
        }

        if (next.openWatchStartMs == 0L) {
            next = next.copy(
                openWatchStartMs = nowMs,
                report = ReportLogic.openSession(next.report, nowMs, SessionKind.WATCH),
            )
        }

        repeat(steps) {
            if (!shouldCountWatch(next, nowMs, tz) || isLocked(next, nowMs)) return@repeat
            val watched = next.watchedSeconds + 1
            next = next.copy(watchedSeconds = watched)
            val remaining = next.config.watchLimitSeconds - watched
            if (remaining <= EyeBreakConfig.WARN_FIVE_SECONDS &&
                remaining > EyeBreakConfig.WARN_ONE_SECONDS &&
                !next.warnedFive
            ) {
                next = next.copy(warnedFive = true)
                effects += Effect.SHOW_WARN_FIVE
            }
            if (remaining <= EyeBreakConfig.WARN_ONE_SECONDS && remaining > 0 && !next.warnedOne) {
                next = next.copy(warnedOne = true)
                effects += Effect.SHOW_WARN_ONE
            }
            if (watched >= next.config.watchLimitSeconds) {
                next = beginLock(next, nowMs, next.config.breakDurationMs)
                effects += Effect.SHOW_LOCK
                effects += Effect.HIDE_WARN
                effects += Effect.PAUSE_MEDIA
                effects += Effect.PERSIST
            }
        }
        return StepResult(syncTodayTotal(next, nowMs), effects)
    }

    fun beginLock(state: EyeBreakState, nowMs: Long, durationMs: Long): EyeBreakState {
        var next = closeWatchIfOpen(state, nowMs)
        next = next.copy(
            lockUntilEpochMs = nowMs + durationMs.coerceAtLeast(1_000L),
            watchedSeconds = 0,
            warnedFive = false,
            warnedOne = false,
            openBreakStartMs = nowMs,
            report = ReportLogic.openSession(next.report, nowMs, SessionKind.BREAK),
        )
        return syncTodayTotal(next, nowMs)
    }

    fun triggerTestLock(state: EyeBreakState, nowMs: Long, tz: TimeZone): StepResult {
        val cal = applyCalendar(state, nowMs, tz)
        val locked = beginLock(cal.state, nowMs, EyeBreakConfig.TEST_LOCK_MS)
        val effects = cal.effects.toMutableSet()
        effects += Effect.SHOW_LOCK
        effects += Effect.HIDE_WARN
        effects += Effect.PAUSE_MEDIA
        effects += Effect.PERSIST
        return StepResult(locked, effects)
    }

    fun pauseForToday(
        state: EyeBreakState,
        nowMs: Long,
        tz: TimeZone,
        pin: String,
    ): StepResult {
        if (!PinValidator.matches(state.config.pin, pin)) {
            return StepResult(state, pinAccepted = false)
        }
        val cal = applyCalendar(state, nowMs, tz)
        var next = cal.state
        val effects = cal.effects.toMutableSet()
        if (isLocked(next, nowMs) || next.lockUntilEpochMs > 0L) {
            next = endLock(next, nowMs)
            effects += Effect.HIDE_LOCK
        }
        next = closeWatchIfOpen(next, nowMs)
        next = next.copy(
            pausedForDate = TimeFmt.localDate(nowMs, tz),
            parentGraceUntilMs = nowMs + EyeBreakConfig.PARENT_GRACE_MS,
        )
        effects += Effect.PERSIST
        effects += Effect.HIDE_WARN
        return StepResult(syncTodayTotal(next, nowMs), effects, pinAccepted = true)
    }

    fun startKidsMode(state: EyeBreakState, nowMs: Long, tz: TimeZone): StepResult {
        val cal = applyCalendar(state, nowMs, tz)
        val next = cal.state.copy(pausedForDate = "")
        val effects = cal.effects.toMutableSet()
        effects += Effect.PERSIST
        if (isLocked(next, nowMs)) effects += Effect.SHOW_LOCK
        return StepResult(syncTodayTotal(next, nowMs), effects)
    }

    fun unlockAndReset(
        state: EyeBreakState,
        nowMs: Long,
        tz: TimeZone,
        pin: String,
        requirePin: Boolean = true,
    ): StepResult {
        if (requirePin && !PinValidator.matches(state.config.pin, pin)) {
            return StepResult(state, pinAccepted = false)
        }
        val cal = applyCalendar(state, nowMs, tz)
        var next = cal.state
        val effects = cal.effects.toMutableSet()
        if (isLocked(next, nowMs) || next.lockUntilEpochMs > 0L) {
            next = endLock(next, nowMs)
            effects += Effect.HIDE_LOCK
        }
        next = next.copy(
            watchedSeconds = 0,
            warnedFive = false,
            warnedOne = false,
            lockUntilEpochMs = 0L,
            parentGraceUntilMs = nowMs + EyeBreakConfig.PARENT_GRACE_MS,
        )
        effects += Effect.PERSIST
        effects += Effect.HIDE_WARN
        return StepResult(syncTodayTotal(next, nowMs), effects, pinAccepted = true)
    }

    fun grantParentGrace(
        state: EyeBreakState,
        nowMs: Long,
        pin: String,
    ): StepResult {
        if (!PinValidator.matches(state.config.pin, pin)) {
            return StepResult(state, pinAccepted = false)
        }
        return StepResult(
            state.copy(parentGraceUntilMs = nowMs + EyeBreakConfig.PARENT_GRACE_MS),
            setOf(Effect.PERSIST),
            pinAccepted = true,
        )
    }

    fun updateConfig(state: EyeBreakState, config: EyeBreakConfig): StepResult {
        val pin = if (PinValidator.isWellFormed(config.pin)) config.pin else state.config.pin
        val nextConfig = config.copy(
            watchLimitMinutes = config.watchLimitMinutes.coerceIn(1, 24 * 60),
            breakDurationMinutes = config.breakDurationMinutes.coerceIn(1, 24 * 60),
            activeStartMinutes = config.activeStartMinutes.coerceIn(0, 23 * 60 + 59),
            activeEndMinutes = config.activeEndMinutes.coerceIn(1, 24 * 60),
            pin = pin,
            ntfyTopic = NtfyAlerts.sanitizeTopic(config.ntfyTopic),
        )
        return StepResult(state.copy(config = nextConfig), setOf(Effect.PERSIST))
    }

    fun recordForegroundApp(
        state: EyeBreakState,
        packageName: String,
        label: String,
        launchablePackages: Set<String>,
        homeLaunchers: Set<String>,
        imePackages: Set<String> = emptySet(),
    ): EyeBreakState {
        if (!state.screenOn) return state
        if (!ReportLogic.isReportable(packageName, launchablePackages, homeLaunchers, imePackages)) {
            return state
        }
        return state.copy(report = ReportLogic.addAppSecond(state.report, packageName, label))
    }

    private fun closeWatchIfOpen(state: EyeBreakState, nowMs: Long): EyeBreakState {
        if (state.openWatchStartMs == 0L) return state
        return state.copy(
            openWatchStartMs = 0L,
            report = ReportLogic.closeOpenSession(state.report, nowMs, SessionKind.WATCH),
        )
    }

    private fun endLock(state: EyeBreakState, nowMs: Long): EyeBreakState {
        val report = if (state.openBreakStartMs > 0L || state.report.sessions.any {
                it.kind == SessionKind.BREAK && it.endMs == 0L
            }
        ) {
            ReportLogic.closeOpenSession(state.report, nowMs, SessionKind.BREAK)
        } else {
            state.report
        }
        return state.copy(
            lockUntilEpochMs = 0L,
            openBreakStartMs = 0L,
            report = report,
        )
    }
}
