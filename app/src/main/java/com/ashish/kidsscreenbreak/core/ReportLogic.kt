package com.ashish.kidsscreenbreak.core

object ReportLogic {
    const val MIN_DISPLAY_SECONDS = 10

    private val DENIED_PACKAGES = setOf(
        "android",
        "com.ashish.kidsscreenbreak",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.katniss",
        "com.google.android.tvrecommendations",
        "com.google.android.tvlauncher",
        "com.google.android.leanbacklauncher",
        "com.google.android.apps.tv.launcherx",
        "com.google.android.backdrop",
        "com.google.android.tv",
        "com.google.android.webview",
        "com.google.android.tts",
        "com.google.android.inputmethod.latin",
        "com.google.android.partnersetup",
        "com.google.android.feedback",
        "com.google.android.syncadapters.contacts",
        "com.google.android.packageinstaller",
        "com.gathin.tvhome",
        "com.android.tvlauncher",
    )

    fun isTransientOverlay(packageName: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName == "android" || packageName == "com.android.systemui") return true
        if (packageName.startsWith("com.sony.")) return true
        if (packageName == "com.google.android.gms" || packageName == "com.google.android.gsf") return true
        if (packageName == "com.google.android.katniss") return true
        if (packageName.contains("inputmethod", ignoreCase = true)) return true
        if (packageName.contains("keyboard", ignoreCase = true)) return true
        return false
    }

    fun isDeniedPackage(packageName: String): Boolean {
        if (packageName.isBlank()) return true
        if (packageName in DENIED_PACKAGES) return true
        if (packageName.startsWith("com.android.")) return true
        if (packageName.startsWith("com.sony.")) return true
        if (packageName.contains("inputmethod", ignoreCase = true)) return true
        if (packageName.contains("keyboard", ignoreCase = true)) return true
        if (packageName.endsWith(".tvlauncher")) return true
        return false
    }

    fun isReportable(
        packageName: String,
        launchablePackages: Set<String>,
        homeLaunchers: Set<String>,
        imePackages: Set<String>,
    ): Boolean {
        if (isDeniedPackage(packageName)) return false
        if (packageName in homeLaunchers) return false
        if (packageName in imePackages) return false
        if (launchablePackages.isNotEmpty() && packageName !in launchablePackages) return false
        return true
    }

    fun isExcluded(packageName: String, launcherPackages: Set<String>): Boolean =
        isDeniedPackage(packageName) || packageName in launcherPackages

    fun addAppSecond(report: DailyReport, packageName: String, label: String): DailyReport {
        val nextSeconds = (report.appSeconds[packageName] ?: 0) + 1
        val labels = if (label.isNotBlank()) {
            report.appLabels + (packageName to label)
        } else {
            report.appLabels
        }
        return report.copy(
            totalWatchSeconds = report.totalWatchSeconds + 1,
            appSeconds = report.appSeconds + (packageName to nextSeconds),
            appLabels = labels,
        )
    }

    fun visibleApps(
        report: DailyReport,
        launchablePackages: Set<String> = emptySet(),
        homeLaunchers: Set<String> = emptySet(),
        imePackages: Set<String> = emptySet(),
        minSeconds: Int = MIN_DISPLAY_SECONDS,
    ): List<Triple<String, String, Int>> =
        visibleApps(
            report.appSeconds,
            report.appLabels,
            launchablePackages,
            homeLaunchers,
            imePackages,
            minSeconds,
        )

    fun visibleApps(
        appSeconds: Map<String, Int>,
        appLabels: Map<String, String>,
        launchablePackages: Set<String> = emptySet(),
        homeLaunchers: Set<String> = emptySet(),
        imePackages: Set<String> = emptySet(),
        minSeconds: Int = MIN_DISPLAY_SECONDS,
    ): List<Triple<String, String, Int>> =
        appSeconds.entries
            .filter { (pkg, seconds) ->
                seconds >= minSeconds &&
                    isReportable(pkg, launchablePackages, homeLaunchers, imePackages)
            }
            .sortedByDescending { it.value }
            .map { (pkg, seconds) ->
                Triple(pkg, appLabels[pkg] ?: pkg, seconds)
            }

    fun visibleTotalSeconds(
        report: DailyReport,
        launchablePackages: Set<String> = emptySet(),
        homeLaunchers: Set<String> = emptySet(),
        imePackages: Set<String> = emptySet(),
    ): Int = visibleApps(report, launchablePackages, homeLaunchers, imePackages)
        .sumOf { it.third }

    fun sortedApps(report: DailyReport): List<Triple<String, String, Int>> =
        visibleApps(report, minSeconds = 0)

    fun sessionWatchSeconds(report: DailyReport, nowMs: Long): Int {
        var total = 0L
        for (session in report.sessions) {
            if (session.kind != SessionKind.WATCH) continue
            val end = if (session.endMs > 0L) session.endMs else nowMs
            total += (end - session.startMs).coerceAtLeast(0L) / 1000L
        }
        return total.toInt()
    }

    fun homeSessionLines(
        report: DailyReport,
        nowMs: Long,
        tz: java.util.TimeZone,
        lockUntilEpochMs: Long = 0L,
        maxLines: Int = 4,
    ): List<String> {
        if (report.sessions.isEmpty()) {
            return listOf("No completed sessions yet today")
        }
        val lines = mutableListOf<Pair<String, Int>>()
        val sessions = report.sessions
        var i = 0
        while (i < sessions.size) {
            val session = sessions[i]
            if (session.kind == SessionKind.WATCH) {
                val open = session.endMs <= 0L
                if (open) {
                    lines += "Current session started at ${TimeFmt.twelveHour(session.startMs, tz)}" to 1
                } else {
                    val duration = TimeFmt.shortDuration(((session.endMs - session.startMs) / 1000L).toInt())
                    var line = "${TimeFmt.twelveHour(session.startMs, tz)} – ${TimeFmt.twelveHour(session.endMs, tz)} ($duration)"
                    val next = sessions.getOrNull(i + 1)
                    if (next != null && next.kind == SessionKind.BREAK) {
                        val until = when {
                            next.endMs > 0L -> next.endMs
                            lockUntilEpochMs > 0L -> lockUntilEpochMs
                            else -> 0L
                        }
                        line += if (until > 0L) {
                            " • Eye Break until ${TimeFmt.twelveHour(until, tz)}"
                        } else {
                            " • Eye Break"
                        }
                        i++
                    }
                    lines += line to 1
                }
            } else if (session.endMs <= 0L) {
                val until = if (lockUntilEpochMs > 0L) lockUntilEpochMs else nowMs
                lines += "Eye Break until ${TimeFmt.twelveHour(until, tz)}" to 0
            } else {
                lines += "Eye Break: ${TimeFmt.rangeLabel(session.startMs, session.endMs, tz)}" to 0
            }
            i++
        }
        if (lines.size <= maxLines) return lines.map { it.first }
        val visible = lines.takeLast((maxLines - 1).coerceAtLeast(1))
        val hidden = (lines.sumOf { it.second } - visible.sumOf { it.second }).coerceAtLeast(1)
        val noun = if (hidden == 1) "session" else "sessions"
        return listOf("+$hidden earlier $noun — see Today's Report") + visible.map { it.first }
    }

    fun openSession(report: DailyReport, startMs: Long, kind: SessionKind): DailyReport {
        val last = report.sessions.lastOrNull()
        if (last != null && last.kind == kind && last.endMs == 0L) return report
        return report.copy(sessions = report.sessions + SessionLog(startMs, 0L, kind))
    }

    fun closeOpenSession(report: DailyReport, endMs: Long, kind: SessionKind): DailyReport {
        val sessions = report.sessions.toMutableList()
        for (i in sessions.indices.reversed()) {
            val s = sessions[i]
            if (s.kind == kind && s.endMs == 0L) {
                sessions[i] = s.copy(endMs = endMs.coerceAtLeast(s.startMs))
                break
            }
        }
        return report.copy(sessions = sessions)
    }
}
