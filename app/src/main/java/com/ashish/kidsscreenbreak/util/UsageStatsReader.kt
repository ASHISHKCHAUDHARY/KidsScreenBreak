package com.ashish.kidsscreenbreak.util

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.ashish.kidsscreenbreak.core.TimeFmt
import com.ashish.kidsscreenbreak.core.TimeSpan
import com.ashish.kidsscreenbreak.core.UsageIntervals
import com.ashish.kidsscreenbreak.core.UsageStamp
import java.util.TimeZone

object UsageStatsReader {
    private const val LOOKBACK_MS = 24 * 60 * 60_000L

    fun todaySeconds(
        context: Context,
        nowMs: Long,
        tz: TimeZone,
        watchIntervals: List<TimeSpan>,
    ): Map<String, Int>? {
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return null
            val startOfToday = TimeFmt.startOfDay(nowMs, tz)
            val events = usm.queryEvents(startOfToday - LOOKBACK_MS, nowMs) ?: return emptyMap()
            val stamps = mutableListOf<UsageStamp>()
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                stamps += UsageStamp(pkg, event.timeStamp, event.eventType)
            }
            val intervals = UsageIntervals.foregroundIntervals(stamps, startOfToday, nowMs)
            UsageIntervals.clipToWatch(intervals, watchIntervals)
        } catch (_: Exception) {
            null
        }
    }
}
