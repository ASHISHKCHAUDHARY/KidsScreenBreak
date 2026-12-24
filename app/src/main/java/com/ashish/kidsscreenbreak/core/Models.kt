package com.ashish.kidsscreenbreak.core

data class EyeBreakConfig(
    val watchLimitMinutes: Int = 60,
    val breakDurationMinutes: Int = 45,
    val activeStartMinutes: Int = 7 * 60,
    val activeEndMinutes: Int = 23 * 60,
    val lockSettings: Boolean = true,
    val lockPlayStore: Boolean = true,
    val pin: String = DEFAULT_PIN,
    val ntfyEnabled: Boolean = false,
    val ntfyTopic: String = "",
    val ntfyOnBreakStart: Boolean = true,
    val ntfyOnBreakEnd: Boolean = false,
    val ntfyOnOverride: Boolean = false,
) {
    val watchLimitSeconds: Int get() = watchLimitMinutes.coerceAtLeast(1) * 60
    val breakDurationMs: Long get() = breakDurationMinutes.coerceAtLeast(1) * 60_000L

    companion object {
        const val DEFAULT_PIN = "1234"
        const val PARENT_GRACE_MS = 5 * 60_000L
        const val TEST_LOCK_MS = 15_000L
        const val WARN_FIVE_SECONDS = 5 * 60
        const val WARN_ONE_SECONDS = 60
    }
}

enum class SessionKind { WATCH, BREAK }

data class SessionLog(
    val startMs: Long,
    val endMs: Long = 0L,
    val kind: SessionKind,
)

data class DailyReport(
    val date: String = "",
    val totalWatchSeconds: Int = 0,
    val appSeconds: Map<String, Int> = emptyMap(),
    val appLabels: Map<String, String> = emptyMap(),
    val sessions: List<SessionLog> = emptyList(),
)

data class EyeBreakState(
    val config: EyeBreakConfig = EyeBreakConfig(),
    val watchedSeconds: Int = 0,
    val todayWatchSeconds: Int = 0,
    val lastScreenOffEpochMs: Long = 0L,
    val lastAliveEpochMs: Long = 0L,
    val lockUntilEpochMs: Long = 0L,
    val pausedForDate: String = "",
    val reportDate: String = "",
    val screenOn: Boolean = true,
    val warnedFive: Boolean = false,
    val warnedOne: Boolean = false,
    val parentGraceUntilMs: Long = 0L,
    val openWatchStartMs: Long = 0L,
    val openBreakStartMs: Long = 0L,
    val report: DailyReport = DailyReport(),
)

enum class Effect {
    PERSIST,
    SHOW_LOCK,
    HIDE_LOCK,
    SHOW_WARN_FIVE,
    SHOW_WARN_ONE,
    HIDE_WARN,
    PAUSE_MEDIA,
    MIDNIGHT_RESET,
}

data class StepResult(
    val state: EyeBreakState,
    val effects: Set<Effect> = emptySet(),
    val pinAccepted: Boolean = true,
)
