package com.ashish.kidsscreenbreak.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFmtTest {
    @Test
    fun couchDurationAndActiveHoursLabels() {
        assertEquals("1h 29m", TimeFmt.couchDuration(89 * 60))
        assertEquals("45 min", TimeFmt.couchDuration(45 * 60))
        assertEquals("30m", TimeFmt.shortDuration(30 * 60))
        assertEquals("1h", TimeFmt.shortDuration(60 * 60))
        assertEquals("7:00 AM", TimeFmt.twelveHourFromMinutes(7 * 60))
        assertEquals("11:00 PM", TimeFmt.twelveHourFromMinutes(23 * 60))
        assertEquals("Rule: 1h 30m watch • 1h break", TimeFmt.ruleLabel(90, 60))
        assertEquals("Rule: 1h watch • 45m break", TimeFmt.ruleLabel(60, 45))
    }
}
