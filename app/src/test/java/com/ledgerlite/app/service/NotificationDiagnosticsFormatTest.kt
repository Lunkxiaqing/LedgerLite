package com.ledgerlite.app.service

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDiagnosticsFormatTest {
    @Test
    fun appendKeepsOnlyTheNewestRecordsAndSeparatesThem() {
        var text = ""
        repeat(30) { index ->
            text = NotificationDiagnosticsFormat.append(text, "record-$index")
        }
        assertEquals(24, NotificationDiagnosticsFormat.recordCount(text))
        assertFalse(text.contains("record-5"))
        assertTrue(text.contains("record-6"))
        assertTrue(text.endsWith("record-29"))
        assertEquals(24, text.split(NotificationDiagnosticsFormat.SEPARATOR).size)
    }

    @Test
    fun formatRecordAddsLocalTimestampHeaderAndLimitsLength() {
        val formatted = NotificationDiagnosticsFormat.formatRecord(
            body = "event=POSTED\ncontent=已支付 4.00元",
            timestamp = 0L,
            zone = ZoneOffset.UTC,
        )
        assertEquals("[1970-01-01 00:00:00]\nevent=POSTED\ncontent=已支付 4.00元", formatted)

        val longBody = "x".repeat(NotificationDiagnosticsFormat.MAX_RECORD_CHARS + 500)
        val limited = NotificationDiagnosticsFormat.formatRecord(longBody, 0L, ZoneOffset.UTC)
        assertEquals(NotificationDiagnosticsFormat.MAX_RECORD_CHARS + "[1970-01-01 00:00:00]\n".length, limited.length)
    }

    @Test
    fun oneLineFlattensNotificationTextForReadableFields() {
        assertEquals("微信支付\\n已支付 4.00元", NotificationDiagnosticsFormat.oneLine("微信支付\n已支付 4.00元"))
        assertEquals("abc", NotificationDiagnosticsFormat.oneLine("abcDEF", limit = 3))
        assertEquals("a b", NotificationDiagnosticsFormat.oneLine("a\tb"))
    }
}
