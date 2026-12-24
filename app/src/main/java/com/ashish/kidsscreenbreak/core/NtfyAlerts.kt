package com.ashish.kidsscreenbreak.core

import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

object NtfyAlerts {
    const val BASE_URL = "https://ntfy.sh"
    const val OUT_TAG = RemoteInbox.OUT_TAG
    const val TEST_TITLE = "KidsScreenBreak"
    const val TEST_BODY = "KidsScreenBreak test alert — phone notifications are working!"
    const val BREAK_START_TITLE = "KidsScreenBreak — Eye Break Started"
    const val BREAK_END_TITLE = "KidsScreenBreak — Eye Break Ended"
    const val OVERRIDE_TITLE = "KidsScreenBreak — Parent Override"

    fun sanitizeTopic(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "")

    fun isValidTopic(topic: String): Boolean {
        val clean = sanitizeTopic(topic)
        return clean.length in 4..64
    }

    fun topicUrl(topic: String): String = "$BASE_URL/${sanitizeTopic(topic)}"

    fun subscribeUrl(topic: String, lastSeenId: String = ""): String {
        val encodedTopic = java.net.URLEncoder.encode(sanitizeTopic(topic), "UTF-8")
        val base = "$BASE_URL/$encodedTopic/json"
        val id = lastSeenId.trim()
        if (id.isEmpty()) return base
        return "$base?since=${java.net.URLEncoder.encode(id, "UTF-8")}"
    }

    fun generateTopic(random: Random = Random.Default): String {
        val digits = random.nextInt(1000, 10000)
        val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
        val suffix = buildString {
            repeat(4) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
        return "kidsscreenbreak-$digits-$suffix"
    }

    fun breakStartBody(
        lockUntilMs: Long,
        breakMinutes: Int,
        topApps: List<Pair<String, Int>>,
        tz: TimeZone = TimeZone.getDefault(),
    ): String {
        val until = TimeFmt.twelveHour(lockUntilMs, tz)
        val watched = if (topApps.isEmpty()) {
            "No app breakdown yet."
        } else {
            "Watched: " + topApps.joinToString(", ") { (label, seconds) ->
                "$label ${compactAppDuration(seconds)}"
            } + "."
        }
        return "Locked until $until ($breakMinutes min). $watched"
    }

    fun breakEndBody(tzNowMs: Long, tz: TimeZone = TimeZone.getDefault()): String =
        "Eye break ended at ${TimeFmt.twelveHour(tzNowMs, tz)}. Kids Mode can resume."

    fun overrideBody(): String = "A parent unlocked the TV and reset the session timer."

    fun compactAppDuration(seconds: Int): String {
        val sec = seconds.coerceAtLeast(0)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            m > 0 -> "${m}m"
            else -> "${sec}s"
        }
    }
}
