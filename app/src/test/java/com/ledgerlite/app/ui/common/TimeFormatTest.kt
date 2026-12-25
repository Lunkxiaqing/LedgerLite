package com.ledgerlite.app.ui.common

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormatTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun millisOf(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun clockTimeIsJustTheLocalTimeOfDay() {
        assertEquals("20:15", TimeFormat.clockTime(millisOf(2026, 12, 24, 20, 15), zone))
        assertEquals("00:05", TimeFormat.clockTime(millisOf(2026, 12, 26, 0, 5), zone))
    }

    @Test
    fun friendlyDateTimeUsesTodayYesterdayThenCalendarDate() {
        val now = LocalDateTime.of(2026, 12, 26, 12, 0).toLocalDate()
        assertEquals("今天 08:05", TimeFormat.friendlyDateTime(millisOf(2026, 12, 26, 8, 5), now, zone))
        assertEquals("昨天 20:15", TimeFormat.friendlyDateTime(millisOf(2026, 12, 25, 20, 15), now, zone))
        assertEquals("12月18日 09:30", TimeFormat.friendlyDateTime(millisOf(2026, 12, 18, 9, 30), now, zone))
        assertEquals("2025年12月31日 23:59", TimeFormat.friendlyDateTime(millisOf(2025, 12, 31, 23, 59), now, zone))
    }
}
