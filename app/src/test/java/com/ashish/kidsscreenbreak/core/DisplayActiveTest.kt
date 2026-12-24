package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayActiveTest {
    @Test
    fun countsOnlyWhenInteractiveDisplayOnAndNotDreaming() {
        assertTrue(DisplayActive.isActive(true, DisplayActive.STATE_ON, dreaming = false))
        assertFalse(DisplayActive.isActive(false, DisplayActive.STATE_ON, dreaming = false))
        assertFalse(DisplayActive.isActive(true, DisplayActive.STATE_OFF, dreaming = false))
        assertFalse(DisplayActive.isActive(true, DisplayActive.STATE_DOZE, dreaming = false))
        assertFalse(DisplayActive.isActive(true, DisplayActive.STATE_DOZE_SUSPEND, dreaming = false))
        assertFalse(DisplayActive.isActive(true, DisplayActive.STATE_UNKNOWN, dreaming = false))
        assertFalse(DisplayActive.isActive(true, DisplayActive.STATE_ON, dreaming = true))
    }
}
