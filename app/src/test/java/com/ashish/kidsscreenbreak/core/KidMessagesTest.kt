package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KidMessagesTest {
    @Test
    fun presetsIncludeEmergencyAsTheUrgentMessage() {
        assertEquals(
            listOf(
                "What time are you coming home?",
                "Call me, please!",
                "I need help!",
                "I am hungry!",
                "Emergency!",
            ),
            KidMessages.PRESETS,
        )
        assertTrue(KidMessages.isUrgent("Emergency!"))
        assertEquals("URGENT: Kid Reply", KidMessages.titleFor("Emergency!"))
        assertEquals("5", KidMessages.priorityFor("Emergency!"))
    }

    @Test
    fun otherPresetsAndCustomMessagesUseHighPriority() {
        KidMessages.PRESETS.filter { it != KidMessages.EMERGENCY }.forEach { preset ->
            assertFalse(KidMessages.isUrgent(preset))
            assertEquals("Kid Reply", KidMessages.titleFor(preset))
            assertEquals("4", KidMessages.priorityFor(preset))
        }
        assertEquals("Kid Reply", KidMessages.titleFor("Can I have a snack?"))
        assertEquals("4", KidMessages.priorityFor("Can I have a snack?"))
    }

    @Test
    fun kidMessagesCarryTheAntiLoopTag() {
        assertEquals("kidsscreenbreak_out", KidMessages.TAG)
        assertEquals(NtfyAlerts.OUT_TAG, KidMessages.TAG)
    }

    @Test
    fun blankMessagesAreRejected() {
        assertTrue(KidMessages.isBlank(""))
        assertTrue(KidMessages.isBlank("   "))
        assertFalse(KidMessages.isBlank("I am hungry!"))
        assertEquals("Type a message first", KidMessages.BLANK)
    }
}
