package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

class NtfyAlertsTest {
    @Test
    fun generatedTopicIsPrivateAndUrlSafe() {
        val topic = NtfyAlerts.generateTopic(Random(7))
        assertTrue(topic.startsWith("kidsscreenbreak-"))
        assertTrue(NtfyAlerts.isValidTopic(topic))
        assertEquals("https://ntfy.sh/$topic", NtfyAlerts.topicUrl(topic))
        assertEquals("kidsscreenbreak-8492", NtfyAlerts.sanitizeTopic(" KidsScreenBreak-8492!! "))
        assertFalse(NtfyAlerts.isValidTopic("ab"))
    }

    @Test
    fun breakStartPayloadIncludesUnlockTimeAndTopApps() {
        val tz = TimeZone.getTimeZone("UTC")
        val until = utc(2026, 12, 21, 13, 0)
        val body = NtfyAlerts.breakStartBody(
            until,
            60,
            listOf("SmartTube" to 52 * 60, "RetroArch" to 38 * 60),
            tz,
        )
        assertEquals("Locked until 1:00 PM (60 min). Watched: SmartTube 52m, RetroArch 38m.", body)
        assertEquals("KidsScreenBreak — Eye Break Started", NtfyAlerts.BREAK_START_TITLE)
        assertEquals("KidsScreenBreak test alert — phone notifications are working!", NtfyAlerts.TEST_BODY)
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(year, month - 1, day, hour, minute, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
