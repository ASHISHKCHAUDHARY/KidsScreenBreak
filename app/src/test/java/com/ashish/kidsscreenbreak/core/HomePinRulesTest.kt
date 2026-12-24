package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HomePinRulesTest {
    private val tz: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun parentModeOnAllowsUnlockWithoutPinAndStartKidsModeWithoutPin() {
        assertTrue(HomePinRules.pauseRequiresPin())
        assertFalse(HomePinRules.startKidsModeRequiresPin())
        assertFalse(HomePinRules.unlockRequiresPin(parentModeOn = true))
        assertTrue(HomePinRules.settingsRequiresPin())
    }

    @Test
    fun kidsModeOnRequiresPinForUnlockIncludingDuringEyeBreak() {
        assertTrue(HomePinRules.unlockRequiresPin(parentModeOn = false))
        assertTrue(HomePinRules.pauseRequiresPin())
        assertTrue(HomePinRules.settingsRequiresPin())
    }

    @Test
    fun unlockWithoutPinWorksOnlyWhenParentModeIsOn() {
        val now = at(2026, 12, 21, 16, 0, 0)
        var state = EyeBreakEngine.onProcessStart(EyeBreakState(), now, tz, screenOn = true).state
        state = state.copy(watchedSeconds = 25 * 60)
        state = EyeBreakEngine.pauseForToday(state, now, tz, "1234").state
        assertTrue(EyeBreakEngine.isPausedToday(state, now, tz))

        val skippedPin = EyeBreakEngine.unlockAndReset(state, now, tz, pin = "", requirePin = false)
        assertTrue(skippedPin.pinAccepted)
        assertEqualsReset(skippedPin.state)

        state = EyeBreakEngine.startKidsMode(skippedPin.state, now, tz).state
        state = state.copy(watchedSeconds = 25 * 60)
        val blocked = EyeBreakEngine.unlockAndReset(state, now, tz, pin = "", requirePin = true)
        assertFalse(blocked.pinAccepted)
        assertEquals(25 * 60, blocked.state.watchedSeconds)

        state = EyeBreakEngine.beginLock(state, now, 45 * 60_000L)
        val blockedDuringBreak = EyeBreakEngine.unlockAndReset(state, now, tz, pin = "0000", requirePin = true)
        assertFalse(blockedDuringBreak.pinAccepted)
        assertTrue(EyeBreakEngine.isLocked(blockedDuringBreak.state, now))
    }

    private fun assertEqualsReset(state: EyeBreakState) {
        assertEquals(0, state.watchedSeconds)
        assertEquals(0L, state.lockUntilEpochMs)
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
