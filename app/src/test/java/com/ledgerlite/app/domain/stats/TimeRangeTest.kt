package com.ledgerlite.app.domain.stats

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TimeRangeTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 20) // Sunday

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun weekStartsOnMondayAndEndsAtNextMondayMidnight() {
        val range = resolveDateRange(StatsPeriod.THIS_WEEK, today, zone)!!
        assertEquals(LocalDate.of(2026, 12, 14), range.startDate)
        assertEquals(LocalDate.of(2026, 12, 20), range.endDateInclusive)
        assertEquals(millis(LocalDate.of(2026, 12, 14)), range.startInclusive)
        assertEquals(millis(LocalDate.of(2026, 12, 21)), range.endExclusive)
        assertEquals(7, range.dayCount)
    }

    @Test
    fun monthLastMonthYearRangesUseLocalCalendarBoundaries() {
        val month = resolveDateRange(StatsPeriod.THIS_MONTH, today, zone)!!
        assertEquals(LocalDate.of(2026, 12, 1), month.startDate)
        assertEquals(LocalDate.of(2026, 12, 31), month.endDateInclusive)
        assertEquals(millis(LocalDate.of(2027, 1, 1)), month.endExclusive)

        val lastMonth = resolveDateRange(StatsPeriod.LAST_MONTH, today, zone)!!
        assertEquals(LocalDate.of(2026, 11, 1), lastMonth.startDate)
        assertEquals(LocalDate.of(2026, 11, 30), lastMonth.endDateInclusive)
        assertEquals(millis(LocalDate.of(2026, 12, 1)), lastMonth.endExclusive)

        val year = resolveDateRange(StatsPeriod.THIS_YEAR, today, zone)!!
        assertEquals(LocalDate.of(2026, 1, 1), year.startDate)
        assertEquals(LocalDate.of(2026, 12, 31), year.endDateInclusive)
        assertEquals(millis(LocalDate.of(2027, 1, 1)), year.endExclusive)
    }

    @Test
    fun customRangeIsInclusiveOfBothChosenDates() {
        val start = LocalDate.of(2026, 12, 5)
        val end = LocalDate.of(2026, 12, 10)
        val range = resolveDateRange(StatsPeriod.CUSTOM, today, zone, start, end)!!
        assertEquals(start, range.startDate)
        assertEquals(end, range.endDateInclusive)
        assertEquals(millis(LocalDate.of(2026, 12, 11)), range.endExclusive)
        assertEquals(6, range.dayCount)

        assertNull(resolveDateRange(StatsPeriod.CUSTOM, today, zone, null, end))
        assertNull(resolveDateRange(StatsPeriod.CUSTOM, today, zone, end, start))
    }

    @Test
    fun previousPeriodComparesToCalendarPreviousPeriod() {
        val month = resolveDateRange(StatsPeriod.THIS_MONTH, today, zone)!!
        val prevMonth = previousDateRange(StatsPeriod.THIS_MONTH, month, zone)
        assertEquals(LocalDate.of(2026, 11, 1), prevMonth.startDate)
        assertEquals(LocalDate.of(2026, 11, 30), prevMonth.endDateInclusive)

        val year = resolveDateRange(StatsPeriod.THIS_YEAR, today, zone)!!
        val prevYear = previousDateRange(StatsPeriod.THIS_YEAR, year, zone)
        assertEquals(LocalDate.of(2025, 1, 1), prevYear.startDate)
        assertEquals(LocalDate.of(2025, 12, 31), prevYear.endDateInclusive)

        val custom = resolveDateRange(
            StatsPeriod.CUSTOM, today, zone, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 10),
        )!!
        val prevCustom = previousDateRange(StatsPeriod.CUSTOM, custom, zone)
        assertEquals(6, prevCustom.dayCount)
        assertEquals(LocalDate.of(2026, 11, 29), prevCustom.startDate)
        assertEquals(LocalDate.of(2026, 12, 4), prevCustom.endDateInclusive)
    }

    @Test
    fun localMidnightUsesTheProvidedZoneNotUtc() {
        val range = resolveDateRange(StatsPeriod.THIS_MONTH, today, zone)!!
        assertEquals(
            LocalDateTime.of(2026, 12, 1, 0, 0).atZone(zone).toInstant().toEpochMilli(),
            range.startInclusive,
        )
        assertNotNull(range)
    }
}
