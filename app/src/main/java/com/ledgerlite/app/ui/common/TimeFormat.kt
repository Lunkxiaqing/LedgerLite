package com.ledgerlite.app.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormat {
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)

    /** e.g. 今天 12:08 / 昨天 09:30 / 12月18日 20:15 */
    fun friendlyDateTime(
        millis: Long,
        now: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dateTime: LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()
        val date = dateTime.toLocalDate()
        return when (date) {
            now -> "今天 ${dateTime.format(timeFormatter)}"
            now.minusDays(1) -> "昨天 ${dateTime.format(timeFormatter)}"
            else -> if (date.year == now.year) {
                "${date.monthValue}月${date.dayOfMonth}日 ${dateTime.format(timeFormatter)}"
            } else {
                "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${dateTime.format(timeFormatter)}"
            }
        }
    }

    /** 12月20日 */
    fun shortDate(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        return "${date.monthValue}月${date.dayOfMonth}日"
    }

    /** 20:15 — for rows that already sit under a date separator. */
    fun clockTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(timeFormatter)
}
