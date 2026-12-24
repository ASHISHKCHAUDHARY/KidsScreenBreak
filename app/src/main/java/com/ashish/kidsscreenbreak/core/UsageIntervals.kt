package com.ashish.kidsscreenbreak.core

data class UsageStamp(
    val packageName: String,
    val timeMs: Long,
    val type: Int,
)

data class TimeSpan(
    val startMs: Long,
    val endMs: Long,
)

object UsageIntervals {
    const val MOVE_TO_FOREGROUND = 1
    const val MOVE_TO_BACKGROUND = 2
    const val ACTIVITY_STOPPED = 23

    fun foregroundSeconds(
        events: List<UsageStamp>,
        startMs: Long,
        endMs: Long,
    ): Map<String, Int> = secondsFromIntervals(foregroundIntervals(events, startMs, endMs))

    fun foregroundIntervals(
        events: List<UsageStamp>,
        startMs: Long,
        endMs: Long,
    ): Map<String, List<TimeSpan>> {
        if (endMs <= startMs) return emptyMap()
        val spans = mutableMapOf<String, MutableList<TimeSpan>>()
        var currentPkg: String? = null
        var currentStart = 0L

        fun close(atMs: Long) {
            val pkg = currentPkg ?: return
            val from = currentStart.coerceAtLeast(startMs)
            val to = atMs.coerceAtMost(endMs)
            if (to > from) {
                spans.getOrPut(pkg) { mutableListOf() } += TimeSpan(from, to)
            }
            currentPkg = null
        }

        for (event in events.sortedBy { it.timeMs }) {
            if (event.timeMs > endMs) break
            if (event.packageName.isBlank()) continue
            if (ReportLogic.isTransientOverlay(event.packageName)) continue
            when (event.type) {
                MOVE_TO_FOREGROUND -> {
                    if (currentPkg != null && currentPkg != event.packageName) {
                        close(event.timeMs)
                    }
                    if (currentPkg != event.packageName) {
                        currentPkg = event.packageName
                        currentStart = event.timeMs
                    }
                }
                MOVE_TO_BACKGROUND, ACTIVITY_STOPPED -> {
                    if (currentPkg == event.packageName) close(event.timeMs)
                }
            }
        }
        close(endMs)
        return spans
    }

    fun watchIntervals(
        report: DailyReport,
        nowMs: Long,
        includeOpenSession: Boolean,
    ): List<TimeSpan> =
        report.sessions.mapNotNull { session ->
            if (session.kind != SessionKind.WATCH) return@mapNotNull null
            val end = when {
                session.endMs > 0L -> session.endMs
                includeOpenSession -> nowMs
                else -> return@mapNotNull null
            }
            if (end > session.startMs) TimeSpan(session.startMs, end) else null
        }

    fun clipToWatch(
        appIntervals: Map<String, List<TimeSpan>>,
        watchIntervals: List<TimeSpan>,
    ): Map<String, Int> {
        if (watchIntervals.isEmpty()) return emptyMap()
        val totals = mutableMapOf<String, Long>()
        for ((pkg, spans) in appIntervals) {
            var ms = 0L
            for (app in spans) {
                for (watch in watchIntervals) {
                    val from = maxOf(app.startMs, watch.startMs)
                    val to = minOf(app.endMs, watch.endMs)
                    if (to > from) ms += to - from
                }
            }
            if (ms > 0L) totals[pkg] = ms
        }
        return totals.mapValues { (_, value) -> (value / 1000L).toInt() }.filterValues { it > 0 }
    }

    fun secondsFromIntervals(intervals: Map<String, List<TimeSpan>>): Map<String, Int> =
        intervals.mapValues { (_, spans) ->
            (spans.sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) } / 1000L).toInt()
        }.filterValues { it > 0 }
}
