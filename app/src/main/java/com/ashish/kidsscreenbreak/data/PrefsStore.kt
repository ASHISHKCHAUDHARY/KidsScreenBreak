package com.ashish.kidsscreenbreak.data

import android.content.Context
import android.content.SharedPreferences
import com.ashish.kidsscreenbreak.core.DailyReport
import com.ashish.kidsscreenbreak.core.EyeBreakConfig
import com.ashish.kidsscreenbreak.core.EyeBreakState
import com.ashish.kidsscreenbreak.core.PinLockout
import com.ashish.kidsscreenbreak.core.ReportLogic
import com.ashish.kidsscreenbreak.core.SessionKind
import com.ashish.kidsscreenbreak.core.SessionLog

class PrefsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): EyeBreakState {
        migrateV6Rule()
        val config = EyeBreakConfig(
            watchLimitMinutes = prefs.getInt(KEY_LIMIT, 60),
            breakDurationMinutes = prefs.getInt(KEY_BREAK, 45),
            activeStartMinutes = prefs.getInt(KEY_START, 7 * 60),
            activeEndMinutes = prefs.getInt(KEY_END, 23 * 60),
            lockSettings = prefs.getBoolean(KEY_LOCK_SETTINGS, true),
            lockPlayStore = prefs.getBoolean(KEY_LOCK_PLAY, true),
            pin = prefs.getString(KEY_PIN, EyeBreakConfig.DEFAULT_PIN) ?: EyeBreakConfig.DEFAULT_PIN,
            ntfyEnabled = prefs.getBoolean(KEY_NTFY_ENABLED, false),
            ntfyTopic = prefs.getString(KEY_NTFY_TOPIC, "") ?: "",
            ntfyOnBreakStart = prefs.getBoolean(KEY_NTFY_BREAK_START, true),
            ntfyOnBreakEnd = prefs.getBoolean(KEY_NTFY_BREAK_END, false),
            ntfyOnOverride = prefs.getBoolean(KEY_NTFY_OVERRIDE, false),
        )
        val reportDate = prefs.getString(KEY_REPORT_DATE, "") ?: ""
        val report = decodeReport(prefs.getString(KEY_REPORT, "") ?: "", reportDate)
        val watchedSeconds = prefs.getInt(KEY_WATCHED, 0)
        return EyeBreakState(
            config = config,
            watchedSeconds = watchedSeconds,
            todayWatchSeconds = ReportLogic.sessionWatchSeconds(report, System.currentTimeMillis()),
            lastScreenOffEpochMs = prefs.getLong(KEY_SCREEN_OFF, 0L),
            lastAliveEpochMs = prefs.getLong(KEY_ALIVE, 0L),
            lockUntilEpochMs = prefs.getLong(KEY_LOCK_UNTIL, 0L),
            pausedForDate = prefs.getString(KEY_PAUSED_DATE, "") ?: "",
            reportDate = reportDate,
            screenOn = prefs.getBoolean(KEY_SCREEN_ON, true),
            warnedFive = prefs.getBoolean(KEY_WARN5, false),
            warnedOne = prefs.getBoolean(KEY_WARN1, false),
            parentGraceUntilMs = prefs.getLong(KEY_GRACE, 0L),
            openWatchStartMs = prefs.getLong(KEY_OPEN_WATCH, 0L),
            openBreakStartMs = prefs.getLong(KEY_OPEN_BREAK, 0L),
            report = report,
        )
    }

    fun save(state: EyeBreakState, sync: Boolean) {
        val editor = prefs.edit()
            .putInt(KEY_LIMIT, state.config.watchLimitMinutes)
            .putInt(KEY_BREAK, state.config.breakDurationMinutes)
            .putInt(KEY_START, state.config.activeStartMinutes)
            .putInt(KEY_END, state.config.activeEndMinutes)
            .putBoolean(KEY_LOCK_SETTINGS, state.config.lockSettings)
            .putBoolean(KEY_LOCK_PLAY, state.config.lockPlayStore)
            .putString(KEY_PIN, state.config.pin)
            .putBoolean(KEY_NTFY_ENABLED, state.config.ntfyEnabled)
            .putString(KEY_NTFY_TOPIC, state.config.ntfyTopic)
            .putBoolean(KEY_NTFY_BREAK_START, state.config.ntfyOnBreakStart)
            .putBoolean(KEY_NTFY_BREAK_END, state.config.ntfyOnBreakEnd)
            .putBoolean(KEY_NTFY_OVERRIDE, state.config.ntfyOnOverride)
            .putInt(KEY_WATCHED, state.watchedSeconds)
            .putInt(KEY_TODAY_WATCH, state.todayWatchSeconds)
            .putLong(KEY_SCREEN_OFF, state.lastScreenOffEpochMs)
            .putLong(KEY_ALIVE, state.lastAliveEpochMs)
            .putLong(KEY_LOCK_UNTIL, state.lockUntilEpochMs)
            .putString(KEY_PAUSED_DATE, state.pausedForDate)
            .putString(KEY_REPORT_DATE, state.reportDate)
            .putBoolean(KEY_SCREEN_ON, state.screenOn)
            .putBoolean(KEY_WARN5, state.warnedFive)
            .putBoolean(KEY_WARN1, state.warnedOne)
            .putLong(KEY_GRACE, state.parentGraceUntilMs)
            .putLong(KEY_OPEN_WATCH, state.openWatchStartMs)
            .putLong(KEY_OPEN_BREAK, state.openBreakStartMs)
            .putString(KEY_REPORT, encodeReport(state.report))
        if (sync) editor.commit() else editor.apply()
    }

    fun loadNtfySeen(topic: String): Pair<String, List<String>> {
        val storedTopic = prefs.getString(KEY_NTFY_SEEN_TOPIC, "") ?: ""
        if (storedTopic != topic) return "" to emptyList()
        val lastId = prefs.getString(KEY_NTFY_LAST_ID, "") ?: ""
        val ids = (prefs.getString(KEY_NTFY_SEEN_IDS, "") ?: "")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return lastId to ids
    }

    fun saveNtfySeen(topic: String, lastId: String, ids: List<String>) {
        prefs.edit()
            .putString(KEY_NTFY_SEEN_TOPIC, topic)
            .putString(KEY_NTFY_LAST_ID, lastId)
            .putString(KEY_NTFY_SEEN_IDS, ids.joinToString(","))
            .commit()
    }

    fun loadPinLockout(): PinLockout =
        PinLockout(prefs.getInt(KEY_PIN_FAILURES, 0), prefs.getLong(KEY_PIN_LOCKED_UNTIL, 0L))

    fun savePinLockout(lockout: PinLockout) {
        prefs.edit()
            .putInt(KEY_PIN_FAILURES, lockout.failures)
            .putLong(KEY_PIN_LOCKED_UNTIL, lockout.lockedUntilMs)
            .commit()
    }

    private fun migrateV6Rule() {
        if (prefs.getBoolean(KEY_MIGRATED_V6, false)) return
        val editor = prefs.edit().putBoolean(KEY_MIGRATED_V6, true)
        if (prefs.contains(KEY_LIMIT) &&
            prefs.contains(KEY_BREAK) &&
            prefs.getInt(KEY_LIMIT, 0) == 90 &&
            prefs.getInt(KEY_BREAK, 0) == 60
        ) {
            editor.putInt(KEY_LIMIT, 60).putInt(KEY_BREAK, 45)
        }
        editor.commit()
    }

    private fun encodeReport(report: DailyReport): String {
        val sb = StringBuilder()
        sb.append("D|").append(report.date).append('\n')
        sb.append("T|").append(report.totalWatchSeconds).append('\n')
        for ((pkg, seconds) in report.appSeconds) {
            val label = (report.appLabels[pkg] ?: pkg).replace('|', '/').replace('\n', ' ')
            sb.append("A|").append(pkg).append('|').append(label).append('|').append(seconds).append('\n')
        }
        for (session in report.sessions) {
            sb.append("S|").append(session.kind.name).append('|')
                .append(session.startMs).append('|').append(session.endMs).append('\n')
        }
        return sb.toString()
    }

    private fun decodeReport(raw: String, fallbackDate: String): DailyReport {
        if (raw.isBlank()) return DailyReport(date = fallbackDate)
        var date = fallbackDate
        var total = 0
        val apps = mutableMapOf<String, Int>()
        val labels = mutableMapOf<String, String>()
        val sessions = mutableListOf<SessionLog>()
        raw.lineSequence().forEach { line ->
            val parts = line.split('|')
            when (parts.getOrNull(0)) {
                "D" -> if (parts.size >= 2) date = parts[1]
                "T" -> if (parts.size >= 2) total = parts[1].toIntOrNull() ?: 0
                "A" -> if (parts.size >= 4) {
                    apps[parts[1]] = parts[3].toIntOrNull() ?: 0
                    labels[parts[1]] = parts[2]
                }
                "S" -> if (parts.size >= 4) {
                    val kind = runCatching { SessionKind.valueOf(parts[1]) }.getOrNull() ?: return@forEach
                    sessions += SessionLog(
                        startMs = parts[2].toLongOrNull() ?: 0L,
                        endMs = parts[3].toLongOrNull() ?: 0L,
                        kind = kind,
                    )
                }
            }
        }
        return DailyReport(date, total, apps, labels, sessions)
    }

    companion object {
        private const val PREFS = "eyebreak_tv"
        private const val KEY_LIMIT = "watchLimitMinutes"
        private const val KEY_BREAK = "breakDurationMinutes"
        private const val KEY_START = "activeStartMinutes"
        private const val KEY_END = "activeEndMinutes"
        private const val KEY_LOCK_SETTINGS = "lockSettings"
        private const val KEY_LOCK_PLAY = "lockPlayStore"
        private const val KEY_PIN = "pin"
        private const val KEY_PIN_FAILURES = "pinFailures"
        private const val KEY_PIN_LOCKED_UNTIL = "pinLockedUntilMs"
        private const val KEY_NTFY_ENABLED = "ntfyEnabled"
        private const val KEY_NTFY_TOPIC = "ntfyTopic"
        private const val KEY_NTFY_BREAK_START = "ntfyOnBreakStart"
        private const val KEY_NTFY_BREAK_END = "ntfyOnBreakEnd"
        private const val KEY_NTFY_OVERRIDE = "ntfyOnOverride"
        private const val KEY_WATCHED = "watchedSeconds"
        private const val KEY_TODAY_WATCH = "todayWatchSeconds"
        private const val KEY_SCREEN_OFF = "lastScreenOffEpochMs"
        private const val KEY_ALIVE = "lastAliveEpochMs"
        private const val KEY_LOCK_UNTIL = "lockUntilEpochMs"
        private const val KEY_PAUSED_DATE = "pausedForDate"
        private const val KEY_REPORT_DATE = "reportDate"
        private const val KEY_SCREEN_ON = "screenOn"
        private const val KEY_WARN5 = "warnedFive"
        private const val KEY_WARN1 = "warnedOne"
        private const val KEY_GRACE = "parentGraceUntilMs"
        private const val KEY_OPEN_WATCH = "openWatchStartMs"
        private const val KEY_OPEN_BREAK = "openBreakStartMs"
        private const val KEY_REPORT = "todayReport"
        private const val KEY_MIGRATED_V6 = "migrated_v6_60_45_rule"
        private const val KEY_NTFY_SEEN_TOPIC = "ntfySeenTopic"
        private const val KEY_NTFY_LAST_ID = "ntfyLastSeenId"
        private const val KEY_NTFY_SEEN_IDS = "ntfySeenIds"
    }
}
