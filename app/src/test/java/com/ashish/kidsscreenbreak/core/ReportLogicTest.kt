package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportLogicTest {
    private val launchable = setOf(
        "com.teamsmart.videomanager.tv",
        "com.retroarch",
        "org.smarttube.stable",
        "com.google.android.youtube.tv",
    )
    private val home = setOf("com.google.android.tvlauncher", "com.gathin.tvhome")
    private val ime = setOf("com.google.android.inputmethod.latin")

    @Test
    fun excludesSystemUiLaunchersAndSelf() {
        assertTrue(ReportLogic.isExcluded("com.android.systemui", home))
        assertTrue(ReportLogic.isExcluded("com.ashish.kidsscreenbreak", home))
        assertTrue(ReportLogic.isExcluded("com.google.android.tvlauncher", home))
        assertFalse(ReportLogic.isExcluded("com.teamsmart.videomanager.tv", home))
        assertFalse(ReportLogic.isExcluded("com.retroarch", home))
    }

    @Test
    fun reportKeepsOnlyRealLaunchableWatchApps() {
        assertTrue(ReportLogic.isReportable("org.smarttube.stable", launchable, home, ime))
        assertTrue(ReportLogic.isReportable("com.retroarch", launchable, home, ime))
        assertTrue(ReportLogic.isReportable("com.google.android.youtube.tv", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.google.android.gms", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.google.android.gsf", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.google.android.katniss", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.google.android.tvrecommendations", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.android.systemui", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.sony.dtv.tvx", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.gathin.tvhome", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.google.android.tvlauncher", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.ashish.kidsscreenbreak", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.google.android.inputmethod.latin", launchable, home, ime))
        assertFalse(ReportLogic.isReportable("com.android.settings", launchable, home, ime))
    }

    @Test
    fun visibleAppsSkipNoiseUnderTenSeconds() {
        var report = DailyReport(date = "2026-12-21")
        repeat(45) { report = ReportLogic.addAppSecond(report, "org.smarttube.stable", "SmartTube") }
        repeat(12) { report = ReportLogic.addAppSecond(report, "com.retroarch", "RetroArch") }
        repeat(8) { report = ReportLogic.addAppSecond(report, "com.google.android.youtube.tv", "YouTube") }
        repeat(40) { report = ReportLogic.addAppSecond(report, "com.google.android.gms", "Google Play services") }
        val visible = ReportLogic.visibleApps(report, launchable, home, ime)
        assertEquals(2, visible.size)
        assertEquals("SmartTube", visible[0].second)
        assertEquals(45, visible[0].third)
        assertEquals("RetroArch", visible[1].second)
        assertEquals(12, visible[1].third)
        assertEquals(57, ReportLogic.visibleTotalSeconds(report, launchable, home, ime))
    }

    @Test
    fun accumulatesAndSortsPerAppTime() {
        var report = DailyReport(date = "2026-12-21")
        repeat(3) { report = ReportLogic.addAppSecond(report, "b.app", "Bravo") }
        repeat(5) { report = ReportLogic.addAppSecond(report, "a.app", "Alpha") }
        assertEquals(8, report.totalWatchSeconds)
        val sorted = ReportLogic.sortedApps(report)
        assertEquals("a.app", sorted[0].first)
        assertEquals("Alpha", sorted[0].second)
        assertEquals(5, sorted[0].third)
        assertEquals("Bravo", sorted[1].second)
    }

    @Test
    fun homeSessionsFormatWatchAndBreakLines() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        val start = utc(2026, 12, 21, 10, 0)
        val mid = utc(2026, 12, 21, 10, 30)
        val later = utc(2026, 12, 21, 11, 0)
        val noon = utc(2026, 12, 21, 12, 0)
        val one = utc(2026, 12, 21, 13, 0)
        val report = DailyReport(
            date = "2026-12-21",
            sessions = listOf(
                SessionLog(start, mid, SessionKind.WATCH),
                SessionLog(later, noon, SessionKind.WATCH),
                SessionLog(noon, one, SessionKind.BREAK),
            ),
        )
        val lines = ReportLogic.homeSessionLines(report, one, tz, one)
        assertEquals("10:00 AM – 10:30 AM (30m)", lines[0])
        assertEquals("11:00 AM – 12:00 PM (1h) • Eye Break until 1:00 PM", lines[1])
    }

    @Test
    fun homeSessionsShowCurrentAndEmptyStates() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        assertEquals(
            listOf("No completed sessions yet today"),
            ReportLogic.homeSessionLines(DailyReport(date = "2026-12-21"), utc(2026, 12, 21, 19, 5), tz),
        )
        val start = utc(2026, 12, 21, 19, 5)
        val open = DailyReport(
            date = "2026-12-21",
            sessions = listOf(SessionLog(start, 0L, SessionKind.WATCH)),
        )
        assertEquals(
            listOf("Current session started at 7:05 PM"),
            ReportLogic.homeSessionLines(open, start + 60_000L, tz),
        )
    }

    @Test
    fun todayTotalEqualsCompletedSessionsPlusCurrentElapsed() {
        val firstStart = utc(2026, 12, 21, 10, 0)
        val firstEnd = utc(2026, 12, 21, 10, 30)
        val secondStart = utc(2026, 12, 21, 11, 0)
        val now = utc(2026, 12, 21, 11, 12)
        val report = DailyReport(
            date = "2026-12-21",
            sessions = listOf(
                SessionLog(firstStart, firstEnd, SessionKind.WATCH),
                SessionLog(firstEnd, secondStart, SessionKind.BREAK),
                SessionLog(secondStart, 0L, SessionKind.WATCH),
            ),
        )
        assertEquals(30 * 60 + 12 * 60, ReportLogic.sessionWatchSeconds(report, now))
    }

    @Test
    fun homeSessionsNoteHiddenEarlierRows() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        val sessions = (0 until 5).map { index ->
            val start = utc(2026, 12, 21, 8 + index, 0)
            SessionLog(start, start + 20 * 60_000L, SessionKind.WATCH)
        }
        val lines = ReportLogic.homeSessionLines(
            DailyReport(date = "2026-12-21", sessions = sessions),
            utc(2026, 12, 21, 13, 0),
            tz,
            maxLines = 4,
        )
        assertEquals("+2 earlier sessions — see Today's Report", lines[0])
        assertEquals(4, lines.size)
        assertTrue(lines[1].startsWith("10:00 AM"))
    }

    @Test
    fun sessionLogOpensAndCloses() {
        var report = DailyReport(date = "2026-12-21")
        report = ReportLogic.openSession(report, 1_000L, SessionKind.WATCH)
        report = ReportLogic.closeOpenSession(report, 5_000L, SessionKind.WATCH)
        report = ReportLogic.openSession(report, 6_000L, SessionKind.BREAK)
        report = ReportLogic.closeOpenSession(report, 9_000L, SessionKind.BREAK)
        assertEquals(2, report.sessions.size)
        assertEquals(5_000L, report.sessions[0].endMs)
        assertEquals(SessionKind.BREAK, report.sessions[1].kind)
        assertEquals(9_000L, report.sessions[1].endMs)
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.set(year, month - 1, day, hour, minute, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
