package com.ashish.kidsscreenbreak.core

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object TimeFmt {
    fun startOfDay(nowMs: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun localDate(nowMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMs
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun minutesOfDay(nowMs: Long, tz: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMs
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun clockHm(minutesOfDay: Int): String {
        val clamped = minutesOfDay.coerceIn(0, 24 * 60)
        val h = clamped / 60
        val m = clamped % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun twelveHourFromMinutes(minutesOfDay: Int): String {
        val clamped = minutesOfDay.coerceIn(0, 24 * 60)
        val hour24 = (clamped / 60).let { if (it == 24) 0 else it }
        val minute = clamped % 60
        val ampm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when (hour24) {
            0 -> 12
            in 1..12 -> hour24
            else -> hour24 - 12
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, ampm)
    }

    fun twelveHour(nowMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMs
        var hour = cal.get(Calendar.HOUR)
        if (hour == 0) hour = 12
        val minute = cal.get(Calendar.MINUTE)
        val ampm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", hour, minute, ampm)
    }

    fun durationMsLeft(ms: Long): String {
        val totalSec = ((ms + 999) / 1000).coerceAtLeast(0)
        val minutes = totalSec / 60
        val seconds = totalSec % 60
        return String.format(Locale.US, "%d:%02d left", minutes, seconds)
    }

    fun ruleLabel(watchMinutes: Int, breakMinutes: Int): String =
        "Rule: ${shortDuration(watchMinutes.coerceAtLeast(1) * 60)} watch • ${shortDuration(breakMinutes.coerceAtLeast(1) * 60)} break"

    fun shortDuration(totalSeconds: Int): String {
        val sec = totalSeconds.coerceAtLeast(0)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            m > 0 -> "${m}m"
            else -> "${sec}s"
        }
    }

    fun couchDuration(totalSeconds: Int): String {
        val sec = totalSeconds.coerceAtLeast(0)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m} min"
            else -> "${sec} sec"
        }
    }

    fun humanDuration(totalSeconds: Int): String {
        val sec = totalSeconds.coerceAtLeast(0)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return when {
            h > 0 && m > 0 -> "${h} hr ${m} min"
            h > 0 -> "${h} hr"
            m > 0 && s > 0 && h == 0 && m < 2 -> "${m} min ${s} sec"
            m > 0 -> "${m} min"
            else -> "${s} sec"
        }
    }

    fun rangeLabel(startMs: Long, endMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val end = if (endMs > 0L) twelveHour(endMs, tz) else "now"
        return "${twelveHour(startMs, tz)} – $end"
    }
}
