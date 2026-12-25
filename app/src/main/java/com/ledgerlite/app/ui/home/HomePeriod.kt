package com.ledgerlite.app.ui.home

import com.ledgerlite.app.domain.stats.DateRange
import com.ledgerlite.app.domain.stats.StatsPeriod
import com.ledgerlite.app.domain.stats.resolveDateRange
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Range selector of the home hero card.
 *
 * It is deliberately separate from StatsPeriod: the stats screen turns every
 * StatsPeriod entry into a chip and must not gain a "今日" option. The week starts on
 * Monday, the same boundary the statistics use, so both screens agree on "本周".
 * The card defaults to TODAY on every launch; the choice is kept for the session only.
 */
enum class HomePeriod(val label: String, val title: String, val countLabel: String) {
    TODAY("今日", "今日净支出", "今日已记"),
    THIS_WEEK("本周", "本周净支出", "本周已记"),
    THIS_MONTH("本月", "本月净支出", "本月已记"),
    ;

    fun resolve(today: LocalDate, zone: ZoneId): DateRange = when (this) {
        TODAY -> DateRange(
            startInclusive = today.atStartOfDay(zone).toInstant().toEpochMilli(),
            endExclusive = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            startDate = today,
            endDateInclusive = today,
        )
        THIS_WEEK -> resolveDateRange(StatsPeriod.THIS_WEEK, today, zone)!!
        THIS_MONTH -> resolveDateRange(StatsPeriod.THIS_MONTH, today, zone)!!
    }

    /** The line under the amount: what exactly the number covers. */
    fun rangeLabel(range: DateRange): String = when (this) {
        TODAY -> "${range.startDate.monthValue}月${range.startDate.dayOfMonth}日 ${weekday(range.startDate)}"
        THIS_WEEK -> {
            val start = range.startDate
            val end = range.endDateInclusive
            // Same year: the end keeps its month but drops the year.
            val endText = if (start.year == end.year) {
                "${end.monthValue}月${end.dayOfMonth}日"
            } else {
                "${end.year}年${end.monthValue}月${end.dayOfMonth}日"
            }
            "${start.year}年${start.monthValue}月${start.dayOfMonth}日 – $endText"
        }
        THIS_MONTH -> "${range.startDate.year}年${range.startDate.monthValue}月"
    }

    private fun weekday(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
}

/**
 * Emits the current local date, then again whenever it changes, so a summary left on
 * screen across midnight never shows yesterday's "今日" total. It wakes right after
 * local midnight and otherwise at most once a minute, which also covers a manual clock
 * or time-zone change. The flow only runs while the home screen is subscribed.
 * [clock] is injectable so the rollover is unit-testable with virtual time.
 */
internal fun currentDateFlow(zone: ZoneId, clock: () -> Long = System::currentTimeMillis): Flow<LocalDate> = flow {
    var last: LocalDate? = null
    while (true) {
        val today = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
        if (today != last) {
            emit(today)
            last = today
        }
        val nextMidnight = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        // One second of grace keeps us on the safe side of the boundary.
        delay((nextMidnight - clock() + 1_000L).coerceIn(1_000L, MAX_TICK_MS))
    }
}

private const val MAX_TICK_MS = 60_000L
