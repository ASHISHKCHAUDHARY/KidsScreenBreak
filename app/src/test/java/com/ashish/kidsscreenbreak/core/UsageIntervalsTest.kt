package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageIntervalsTest {
    private val launchable = setOf(
        "org.smarttube.stable",
        "com.mvas.stb.emu.free",
        "com.retroarch.ra32",
        "net.froemling.bombsquad",
        "com.fgol.HungrySharkEvolution",
    )
    private val home = setOf("com.gathin.tvhome", "com.google.android.tvlauncher")
    private val ime = setOf("com.google.android.inputmethod.latin")

    @Test
    fun pairsForegroundIntervalsAndKeepsOpenAppUntilNow() {
        val start = 1_000_000L
        val now = start + 120_000L
        val events = listOf(
            UsageStamp("org.smarttube.stable", start + 10_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("org.smarttube.stable", start + 70_000L, UsageIntervals.MOVE_TO_BACKGROUND),
            UsageStamp("com.retroarch.ra32", start + 70_000L, UsageIntervals.MOVE_TO_FOREGROUND),
        )
        val seconds = UsageIntervals.foregroundSeconds(events, start, now)
        assertEquals(60, seconds["org.smarttube.stable"])
        assertEquals(50, seconds["com.retroarch.ra32"])
    }

    @Test
    fun clampsOvernightForegroundToStartOfToday() {
        val startOfToday = 10_000_000L
        val now = startOfToday + 90_000L
        val events = listOf(
            UsageStamp("org.smarttube.stable", startOfToday - 30_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("org.smarttube.stable", startOfToday + 40_000L, UsageIntervals.ACTIVITY_STOPPED),
        )
        val seconds = UsageIntervals.foregroundSeconds(events, startOfToday, now)
        assertEquals(40, seconds["org.smarttube.stable"])
    }

    @Test
    fun ignoresSonyGboardAndGmsWhileKeepingRealWatchApps() {
        val start = 5_000_000L
        val now = start + 180_000L
        val events = listOf(
            UsageStamp("org.smarttube.stable", start, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("com.sony.dtv.sonysystemservice", start + 20_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("com.google.android.inputmethod.latin", start + 25_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("com.google.android.gms", start + 30_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("org.smarttube.stable", start + 80_000L, UsageIntervals.MOVE_TO_BACKGROUND),
            UsageStamp("com.mvas.stb.emu.free", start + 80_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("com.mvas.stb.emu.free", start + 140_000L, UsageIntervals.MOVE_TO_BACKGROUND),
            UsageStamp("com.retroarch.ra32", start + 140_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("net.froemling.bombsquad", start + 160_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("com.fgol.HungrySharkEvolution", start + 170_000L, UsageIntervals.MOVE_TO_FOREGROUND),
        )
        val seconds = UsageIntervals.foregroundSeconds(events, start, now)
        assertEquals(80, seconds["org.smarttube.stable"])
        assertEquals(60, seconds["com.mvas.stb.emu.free"])
        assertEquals(20, seconds["com.retroarch.ra32"])
        assertEquals(10, seconds["net.froemling.bombsquad"])
        assertEquals(10, seconds["com.fgol.HungrySharkEvolution"])
        assertFalse(seconds.containsKey("com.sony.dtv.sonysystemservice"))
        assertFalse(seconds.containsKey("com.google.android.inputmethod.latin"))
        assertFalse(seconds.containsKey("com.google.android.gms"))

        val visible = ReportLogic.visibleApps(seconds, emptyMap(), launchable, home, ime)
        assertEquals(
            listOf("org.smarttube.stable", "com.mvas.stb.emu.free", "com.retroarch.ra32", "net.froemling.bombsquad", "com.fgol.HungrySharkEvolution"),
            visible.map { it.first },
        )
        assertTrue(ReportLogic.isTransientOverlay("com.sony.dtv.sonysystemservice"))
        assertTrue(ReportLogic.isTransientOverlay("com.google.android.inputmethod.latin"))
        assertFalse(ReportLogic.isReportable("com.sony.dtv.sonysystemservice", launchable, home, ime))
    }

    @Test
    fun excludesOvernightScreenOffFromAppTotals() {
        val midnight = 20_000_000L
        val watchStart = midnight + 8 * 60 * 60_000L
        val watchEnd = watchStart + 60 * 60_000L
        val events = listOf(
            UsageStamp("com.mvas.stb.emu.free", midnight - 60_000L, UsageIntervals.MOVE_TO_FOREGROUND),
        )
        val intervals = UsageIntervals.foregroundIntervals(events, midnight, watchEnd)
        val clipped = UsageIntervals.clipToWatch(
            intervals,
            listOf(TimeSpan(watchStart, watchEnd)),
        )
        assertEquals(60 * 60, clipped["com.mvas.stb.emu.free"])
        assertTrue((UsageIntervals.foregroundSeconds(events, midnight, watchEnd)["com.mvas.stb.emu.free"] ?: 0) > 60 * 60)
    }

    @Test
    fun excludesEyeBreakLockOverlayFromAppTotals() {
        val start = 30_000_000L
        val lockStart = start + 60 * 60_000L
        val lockEnd = lockStart + 60 * 60_000L
        val events = listOf(
            UsageStamp("com.mvas.stb.emu.free", start, UsageIntervals.MOVE_TO_FOREGROUND),
        )
        val intervals = UsageIntervals.foregroundIntervals(events, start, lockEnd)
        val clipped = UsageIntervals.clipToWatch(
            intervals,
            listOf(TimeSpan(start, lockStart)),
        )
        assertEquals(60 * 60, clipped["com.mvas.stb.emu.free"])
    }

    @Test
    fun creditsAppAlreadyOpenOnlyForWatchSessionOverlap() {
        val sessionStart = 40_000_000L
        val sessionEnd = sessionStart + 30 * 60_000L
        val events = listOf(
            UsageStamp("org.smarttube.stable", sessionStart - 20 * 60_000L, UsageIntervals.MOVE_TO_FOREGROUND),
            UsageStamp("org.smarttube.stable", sessionEnd + 10 * 60_000L, UsageIntervals.MOVE_TO_BACKGROUND),
        )
        val intervals = UsageIntervals.foregroundIntervals(events, sessionStart - 60 * 60_000L, sessionEnd + 10 * 60_000L)
        val clipped = UsageIntervals.clipToWatch(
            intervals,
            listOf(TimeSpan(sessionStart, sessionEnd)),
        )
        assertEquals(30 * 60, clipped["org.smarttube.stable"])
    }
}
