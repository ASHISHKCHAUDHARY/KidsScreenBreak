package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EyeBreakEngineTest {
    private val tz: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun countsEverySecondDuringActiveHours() {
        var state = fresh(at(2026, 12, 21, 10, 0, 0))
        val start = at(2026, 12, 21, 10, 0, 0)
        state = tickSeconds(state, start, 90)
        assertEquals(90, state.watchedSeconds)
        assertTodayMatchesSessions(state, start + 90_000L)
        assertFalse(EyeBreakEngine.isLocked(state, at(2026, 12, 21, 10, 1, 30)))
    }

    @Test
    fun shortPausePreservesCumulativeWatchTime() {
        // Watch 20 min, TV off 30 min, watch 40 min → lock at 60 min total.
        var now = at(2026, 12, 21, 10, 0, 0)
        var state = fresh(now)
        state = tickSeconds(state, now, 20 * 60)
        assertEquals(20 * 60, state.watchedSeconds)

        now = at(2026, 12, 21, 10, 20, 0)
        state = EyeBreakEngine.onScreenOff(state, now, tz).state
        assertEquals(now, state.lastScreenOffEpochMs)

        now = at(2026, 12, 21, 10, 50, 0)
        state = EyeBreakEngine.onScreenOn(state, now, tz).state
        assertEquals(20 * 60, state.watchedSeconds)

        state = tickSeconds(state, now, 40 * 60)
        val lockAt = now + 40 * 60 * 1000L
        assertTrue(EyeBreakEngine.isLocked(state, lockAt - 1))
        assertEquals(0, state.watchedSeconds)
        assertTodayMatchesSessions(state, lockAt)
        assertEquals(lockAt + 45 * 60 * 1000L, state.lockUntilEpochMs)
    }

    @Test
    fun voluntaryFullBreakResetsWatchedSeconds() {
        var now = at(2026, 12, 21, 9, 0, 0)
        var state = fresh(now)
        state = tickSeconds(state, now, 40 * 60)
        assertEquals(40 * 60, state.watchedSeconds)

        now = at(2026, 12, 21, 9, 40, 0)
        state = EyeBreakEngine.onScreenOff(state, now, tz).state

        now = at(2026, 12, 21, 10, 25, 0) // 45 min off == break duration
        state = EyeBreakEngine.onScreenOn(state, now, tz).state
        assertEquals(0, state.watchedSeconds)
        assertTodayMatchesSessions(state, now)
        assertTrue(state.todayWatchSeconds > 0)
        assertFalse(EyeBreakEngine.isLocked(state, now))
    }

    @Test
    fun lockPersistsAcrossRebootUntilWallClockExpires() {
        var now = at(2026, 12, 21, 12, 0, 0)
        var state = fresh(now)
        state = tickSeconds(state, now, 60 * 60)
        val lockedAt = now + 60 * 60 * 1000L
        assertTrue(EyeBreakEngine.isLocked(state, lockedAt))
        val until = state.lockUntilEpochMs
        assertEquals(lockedAt + 45 * 60 * 1000L, until)

        // Simulate reboot 20 minutes into the break: reload persisted fields only.
        val rebooted = state.copy(screenOn = false, lastAliveEpochMs = lockedAt)
        val afterBoot = EyeBreakEngine.onProcessStart(
            rebooted,
            lockedAt + 20 * 60 * 1000L,
            tz,
            screenOn = true,
        )
        assertTrue(EyeBreakEngine.isLocked(afterBoot.state, lockedAt + 20 * 60 * 1000L))
        assertEquals(until, afterBoot.state.lockUntilEpochMs)
        assertTrue(afterBoot.effects.contains(Effect.SHOW_LOCK))
        assertEquals(25 * 60 * 1000L, until - (lockedAt + 20 * 60 * 1000L))

        val expired = EyeBreakEngine.onTick(afterBoot.state, until, tz)
        assertFalse(EyeBreakEngine.isLocked(expired.state, until))
        assertEquals(0L, expired.state.lockUntilEpochMs)
        assertTrue(expired.effects.contains(Effect.HIDE_LOCK))
    }

    @Test
    fun doesNotCountOrLockOutsideActiveHours() {
        var now = at(2026, 12, 21, 6, 59, 0)
        var state = fresh(now)
        state = tickSeconds(state, now, 30)
        assertEquals(0, state.watchedSeconds)

        now = at(2026, 12, 21, 7, 0, 0)
        state = tickSeconds(state, now, 10)
        assertEquals(10, state.watchedSeconds)

        now = at(2026, 12, 21, 22, 59, 50)
        state = state.copy(watchedSeconds = 50)
        state = tickSeconds(state, now, 9)
        assertEquals(59, state.watchedSeconds)

        now = at(2026, 12, 21, 23, 0, 0)
        state = EyeBreakEngine.onTick(state, now, tz).state
        assertEquals(59, state.watchedSeconds)
        state = tickSeconds(state, now, 20)
        assertEquals(59, state.watchedSeconds)
        assertFalse(EyeBreakEngine.isLocked(state, now + 20_000L))
    }

    @Test
    fun lockDoesNotTriggerOutsideActiveHoursEvenIfLimitReached() {
        val now = at(2026, 12, 21, 23, 10, 0)
        var state = fresh(now).copy(watchedSeconds = 60 * 60)
        state = EyeBreakEngine.onTick(state, now, tz).state
        assertEquals(60 * 60, state.watchedSeconds)
        assertFalse(EyeBreakEngine.isLocked(state, now))
    }

    @Test
    fun pauseForTodayStopsEnforcementAndDismissesLock() {
        var now = at(2026, 12, 21, 11, 0, 0)
        var state = fresh(now)
        state = EyeBreakEngine.beginLock(state, now, 60 * 60_000L)
        assertTrue(EyeBreakEngine.isLocked(state, now))

        val rejected = EyeBreakEngine.pauseForToday(state, now, tz, "0000")
        assertFalse(rejected.pinAccepted)
        assertTrue(EyeBreakEngine.isLocked(rejected.state, now))

        val paused = EyeBreakEngine.pauseForToday(state, now, tz, "1234")
        assertTrue(paused.pinAccepted)
        state = paused.state
        assertTrue(paused.effects.contains(Effect.HIDE_LOCK))
        assertFalse(EyeBreakEngine.isLocked(state, now))
        assertTrue(EyeBreakEngine.isPausedToday(state, now, tz))
        assertFalse(EyeBreakEngine.isKidsModeActive(state, now, tz))

        state = tickSeconds(state, now, 120)
        assertEquals(0, state.watchedSeconds)
        assertFalse(EyeBreakEngine.shouldGatePackage(state, now, tz, "com.android.tv.settings"))
    }

    @Test
    fun startKidsModeResumesEnforcementSameDay() {
        var now = at(2026, 12, 21, 8, 0, 0)
        var state = fresh(now)
        state = EyeBreakEngine.pauseForToday(state, now, tz, "1234").state
        state = state.copy(watchedSeconds = 15 * 60)

        now = at(2026, 12, 21, 9, 0, 0)
        state = EyeBreakEngine.startKidsMode(state, now, tz).state
        assertTrue(EyeBreakEngine.isKidsModeActive(state, now, tz))
        assertEquals(15 * 60, state.watchedSeconds)

        state = tickSeconds(state, now, 30)
        assertEquals(15 * 60 + 30, state.watchedSeconds)
    }

    @Test
    fun midnightResetsWatchReportAndPauseFlag() {
        var now = at(2026, 12, 21, 22, 0, 0)
        var state = fresh(now).copy(
            watchedSeconds = 1234,
            todayWatchSeconds = 1800,
            pausedForDate = "2026-12-21",
            warnedFive = true,
            report = DailyReport(
                date = "2026-12-21",
                totalWatchSeconds = 500,
                appSeconds = mapOf("com.example.tv" to 500),
                sessions = listOf(SessionLog(now, now + 1000, SessionKind.WATCH)),
            ),
            reportDate = "2026-12-21",
        )

        now = at(2026, 12, 22, 0, 0, 0)
        val result = EyeBreakEngine.applyCalendar(state, now, tz)
        state = result.state
        assertTrue(result.effects.contains(Effect.MIDNIGHT_RESET))
        assertEquals(0, state.watchedSeconds)
        assertEquals(0, state.todayWatchSeconds)
        assertEquals("", state.pausedForDate)
        assertEquals("2026-12-22", state.reportDate)
        assertEquals(0, state.report.totalWatchSeconds)
        assertTrue(state.report.appSeconds.isEmpty())
        assertTrue(state.report.sessions.isEmpty())
        assertFalse(state.warnedFive)
        assertTrue(EyeBreakEngine.isKidsModeActive(state, at(2026, 12, 22, 7, 0, 0), tz))
    }

    @Test
    fun midnightDoesNotClearActiveWallClockLock() {
        val lockStart = at(2026, 12, 21, 23, 30, 0)
        var state = fresh(lockStart)
        state = EyeBreakEngine.beginLock(state, lockStart, 2 * 60 * 60_000L)
        val until = state.lockUntilEpochMs

        val afterMidnight = EyeBreakEngine.applyCalendar(state, at(2026, 12, 22, 0, 0, 0), tz)
        assertTrue(EyeBreakEngine.isLocked(afterMidnight.state, at(2026, 12, 22, 0, 0, 0)))
        assertEquals(until, afterMidnight.state.lockUntilEpochMs)
        assertEquals(0, afterMidnight.state.watchedSeconds)
    }

    @Test
    fun warningsFireAtFiveAndOneMinuteRemaining() {
        val now = at(2026, 12, 21, 14, 0, 0)
        var state = fresh(now).copy(watchedSeconds = 60 * 60 - 5 * 60 - 1)
        var result = EyeBreakEngine.onTick(state, now, tz)
        assertTrue(result.effects.contains(Effect.SHOW_WARN_FIVE))
        assertTrue(result.state.warnedFive)
        state = result.state

        val again = EyeBreakEngine.onTick(state, now + 1000, tz)
        assertFalse(again.effects.contains(Effect.SHOW_WARN_FIVE))

        state = state.copy(watchedSeconds = 60 * 60 - 61)
        result = EyeBreakEngine.onTick(state, now + 1000, tz)
        assertTrue(result.effects.contains(Effect.SHOW_WARN_ONE))
        assertTrue(result.state.warnedOne)
    }

    @Test
    fun fiveMinuteWarningUsesInclusiveThresholdWhenTickJumps() {
        val now = at(2026, 12, 21, 14, 0, 0)
        val state = fresh(now).copy(watchedSeconds = 60 * 60 - 5 * 60 - 3)
        val result = EyeBreakEngine.onTick(state, now, tz, elapsedSeconds = 5)
        assertTrue(result.effects.contains(Effect.SHOW_WARN_FIVE))
        assertEquals(60 * 60 - 5 * 60 + 2, result.state.watchedSeconds)
        assertTrue(EyeBreakEngine.remainingWatchSeconds(result.state) <= 5 * 60)
    }

    @Test
    fun unlockNowRequiresPinAndResetsTimer() {
        val now = at(2026, 12, 21, 16, 0, 0)
        var state = fresh(now).copy(watchedSeconds = 1000)
        state = EyeBreakEngine.beginLock(state, now, 60 * 60_000L)

        val bad = EyeBreakEngine.unlockAndReset(state, now, tz, "1111")
        assertFalse(bad.pinAccepted)
        assertTrue(EyeBreakEngine.isLocked(bad.state, now))

        val ok = EyeBreakEngine.unlockAndReset(state, now, tz, "1234")
        assertTrue(ok.pinAccepted)
        assertFalse(EyeBreakEngine.isLocked(ok.state, now))
        assertEquals(0, ok.state.watchedSeconds)
        assertTrue(EyeBreakEngine.isKidsModeActive(ok.state, now, tz))
    }

    @Test
    fun screenOffDuringLockKeepsLockAndDoesNotCount() {
        val now = at(2026, 12, 21, 13, 0, 0)
        var state = fresh(now)
        state = EyeBreakEngine.beginLock(state, now, 60 * 60_000L)
        state = EyeBreakEngine.onScreenOff(state, now + 5_000L, tz).state
        assertTrue(EyeBreakEngine.isLocked(state, now + 5_000L))

        val later = now + 10 * 60_000L
        state = EyeBreakEngine.onScreenOn(state, later, tz).state
        assertTrue(EyeBreakEngine.isLocked(state, later))
        state = tickSeconds(state, later, 15)
        assertEquals(0, state.watchedSeconds)
        assertTrue(EyeBreakEngine.isLocked(state, later + 15_000L))
    }

    @Test
    fun settingsAndPlayStoreAreGatedOnlyWhenKidsModeAndTogglesAllow() {
        val now = at(2026, 12, 21, 18, 0, 0)
        val state = fresh(now)
        assertTrue(EyeBreakEngine.shouldGatePackage(state, now, tz, "com.android.settings"))
        assertTrue(EyeBreakEngine.shouldGatePackage(state, now, tz, "com.android.tv.settings"))
        assertTrue(EyeBreakEngine.shouldGatePackage(state, now, tz, "com.android.packageinstaller"))
        assertTrue(EyeBreakEngine.shouldGatePackage(state, now, tz, "com.android.vending"))

        val noPlay = state.copy(config = state.config.copy(lockPlayStore = false, lockSettings = false))
        assertFalse(EyeBreakEngine.shouldGatePackage(noPlay, now, tz, "com.android.vending"))
        assertFalse(EyeBreakEngine.shouldGatePackage(noPlay, now, tz, "com.android.settings"))
        assertTrue(EyeBreakEngine.shouldGatePackage(noPlay, now, tz, "com.google.android.packageinstaller"))

        val grace = EyeBreakEngine.grantParentGrace(state, now, "1234").state
        assertFalse(EyeBreakEngine.shouldGatePackage(grace, now + 60_000L, tz, "com.android.settings"))
        assertTrue(EyeBreakEngine.shouldGatePackage(grace, now + 6 * 60_000L, tz, "com.android.settings"))
    }

    @Test
    fun todayTotalKeepsCompletedTimeAfterLockAndReset() {
        var now = at(2026, 12, 21, 10, 0, 0)
        var state = fresh(now)
        state = tickSeconds(state, now, 5 * 60)
        assertEquals(5 * 60, state.watchedSeconds)
        assertTodayMatchesSessions(state, now + 5 * 60_000L)

        now = at(2026, 12, 21, 10, 5, 0)
        val completed = state.todayWatchSeconds
        state = EyeBreakEngine.beginLock(state, now, 60 * 60_000L)
        assertEquals(0, state.watchedSeconds)
        assertEquals(completed, state.todayWatchSeconds)
        assertTodayMatchesSessions(state, now)

        state = EyeBreakEngine.unlockAndReset(state, now, tz, "1234").state
        assertEquals(0, state.watchedSeconds)
        assertEquals(completed, state.todayWatchSeconds)
        assertTodayMatchesSessions(state, now)
    }

    @Test
    fun todayTotalEqualsSessionSumEvenIfStoredCounterDrifted() {
        val start = at(2026, 12, 21, 10, 0, 0)
        var state = fresh(start)
        state = tickSeconds(state, start, 120)
        val drifted = state.copy(todayWatchSeconds = state.todayWatchSeconds + 67 * 60)
        val synced = EyeBreakEngine.onTick(drifted, start + 121_000L, tz).state
        assertTodayMatchesSessions(synced, start + 121_000L)
        assertTrue(synced.todayWatchSeconds < drifted.todayWatchSeconds)
    }

    @Test
    fun screenOffPausesCountingAndBlocksSessionStartWhenBreakEnds() {
        var now = at(2026, 12, 21, 16, 0, 0)
        var state = fresh(now)
        state = tickSeconds(state, now, 30)
        now = at(2026, 12, 21, 16, 0, 30)
        state = EyeBreakEngine.beginLock(state, now, 60 * 60_000L)
        val until = state.lockUntilEpochMs

        state = EyeBreakEngine.onScreenOff(state, now + 5_000L, tz).state
        assertFalse(state.screenOn)
        state = EyeBreakEngine.onTick(state, now + 20_000L, tz).state
        assertEquals(0, state.watchedSeconds)
        assertTodayMatchesSessions(state, now + 20_000L)

        state = EyeBreakEngine.onTick(state, until, tz).state
        assertFalse(EyeBreakEngine.isLocked(state, until))
        assertEquals(0L, state.openWatchStartMs)
        assertTrue(state.report.sessions.none { it.kind == SessionKind.WATCH && it.endMs == 0L })

        state = EyeBreakEngine.onScreenOn(state, until + 1_000L, tz).state
        state = EyeBreakEngine.onTick(state, until + 2_000L, tz).state
        assertTrue(state.openWatchStartMs > 0L)
        assertTrue(state.report.sessions.any { it.kind == SessionKind.WATCH && it.endMs == 0L })
    }

    @Test
    fun testLockLastsFifteenSeconds() {
        val now = at(2026, 12, 21, 15, 0, 0)
        val result = EyeBreakEngine.triggerTestLock(fresh(now), now, tz)
        assertEquals(now + 15_000L, result.state.lockUntilEpochMs)
        assertTrue(EyeBreakEngine.isLocked(result.state, now + 14_999L))
        val done = EyeBreakEngine.onTick(result.state, now + 15_000L, tz)
        assertFalse(EyeBreakEngine.isLocked(done.state, now + 15_000L))
    }

    private fun assertTodayMatchesSessions(state: EyeBreakState, nowMs: Long) {
        assertEquals(ReportLogic.sessionWatchSeconds(state.report, nowMs), state.todayWatchSeconds)
    }

    private fun fresh(now: Long): EyeBreakState {
        val started = EyeBreakEngine.onProcessStart(EyeBreakState(), now, tz, screenOn = true)
        return started.state.copy(watchedSeconds = 0, lastScreenOffEpochMs = 0L, screenOn = true)
    }

    private fun tickSeconds(state: EyeBreakState, startMs: Long, seconds: Int): EyeBreakState {
        var current = state
        var t = startMs
        repeat(seconds) {
            t += 1000L
            current = EyeBreakEngine.onTick(current, t, tz).state
        }
        return current
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long {
        val cal = Calendar.getInstance(tz)
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        cal.set(Calendar.DAY_OF_MONTH, day)
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, second)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
