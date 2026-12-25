package com.ledgerlite.app.ui.home

import com.ledgerlite.app.domain.stats.StatsPeriod
import com.ledgerlite.app.domain.stats.resolveDateRange
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePeriodTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 26) // Saturday

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun todayCoversExactlyTheLocalDay() {
        val range = HomePeriod.TODAY.resolve(today, zone)
        assertEquals(LocalDate.of(2026, 12, 26), range.startDate)
        assertEquals(LocalDate.of(2026, 12, 26), range.endDateInclusive)
        assertEquals(millis(LocalDate.of(2026, 12, 26)), range.startInclusive)
        assertEquals(millis(LocalDate.of(2026, 12, 27)), range.endExclusive)
        assertEquals(1, range.dayCount)
    }

    @Test
    fun weekAndMonthUseTheSameBoundariesAsTheStatsScreen() {
        val week = HomePeriod.THIS_WEEK.resolve(today, zone)
        val statsWeek = resolveDateRange(StatsPeriod.THIS_WEEK, today, zone)!!
        // Monday start: Saturday the 26th belongs to the week of the 21st.
        assertEquals(LocalDate.of(2026, 12, 21), week.startDate)
        assertEquals(LocalDate.of(2026, 12, 27), week.endDateInclusive)
        assertEquals(statsWeek.startInclusive, week.startInclusive)
        assertEquals(statsWeek.endExclusive, week.endExclusive)

        val month = HomePeriod.THIS_MONTH.resolve(today, zone)
        val statsMonth = resolveDateRange(StatsPeriod.THIS_MONTH, today, zone)!!
        assertEquals(LocalDate.of(2026, 12, 1), month.startDate)
        assertEquals(statsMonth.startInclusive, month.startInclusive)
        assertEquals(statsMonth.endExclusive, month.endExclusive)
    }

    @Test
    fun rangeLabelsDescribeWhatTheTotalCovers() {
        assertEquals(
            "12月26日 周六",
            HomePeriod.TODAY.rangeLabel(HomePeriod.TODAY.resolve(today, zone)),
        )
        assertEquals(
            "2026年12月21日 – 12月27日",
            HomePeriod.THIS_WEEK.rangeLabel(HomePeriod.THIS_WEEK.resolve(today, zone)),
        )
        assertEquals(
            "2026年12月",
            HomePeriod.THIS_MONTH.rangeLabel(HomePeriod.THIS_MONTH.resolve(today, zone)),
        )
    }

    @Test
    fun weekLabelSpellsOutTheEndWhenItCrossesAMonthOrYear() {
        val crossMonth = LocalDate.of(2026, 12, 1) // Tuesday → 2026-11-30 .. 2026-12-06
        assertEquals(
            "2026年11月30日 – 12月6日",
            HomePeriod.THIS_WEEK.rangeLabel(HomePeriod.THIS_WEEK.resolve(crossMonth, zone)),
        )
        val crossYear = LocalDate.of(2027, 1, 1) // Friday → 2026-12-28 .. 2027-01-03
        assertEquals(
            "2026年12月28日 – 2027年1月3日",
            HomePeriod.THIS_WEEK.rangeLabel(HomePeriod.THIS_WEEK.resolve(crossYear, zone)),
        )
    }

    @Test
    fun cardsDefaultToTodayAndLabelsStayDistinct() {
        assertEquals(HomePeriod.TODAY, HomePeriod.entries.first())
        assertEquals(listOf("今日", "本周", "本月"), HomePeriod.entries.map { it.label })
        assertEquals(listOf("今日净支出", "本周净支出", "本月净支出"), HomePeriod.entries.map { it.title })
        assertEquals(listOf("今日已记", "本周已记", "本月已记"), HomePeriod.entries.map { it.countLabel })
    }

    @Test
    fun currentDateFlowReemitsRightAfterLocalMidnight() = runTest {
        val base = LocalDateTime.of(2026, 12, 25, 23, 59, 58).atZone(zone).toInstant().toEpochMilli()
        // Virtual time: the flow sleeps ~3 seconds (2 to midnight + 1 grace) and wakes
        // on the next day without any user interaction.
        val dates = currentDateFlow(zone) { base + testScheduler.currentTime }
            .take(2)
            .toList()
        assertEquals(listOf(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 26)), dates)
        assertTrue(testScheduler.currentTime >= 3_000L)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun currentDateFlowPicksUpAManualClockChangeWithinTheMinute() = runTest {
        val base = LocalDateTime.of(2026, 12, 26, 10, 0).atZone(zone).toInstant().toEpochMilli()
        var offset = 0L
        val clock = { base + offset + testScheduler.currentTime }
        val dates = mutableListOf<LocalDate>()
        backgroundScope.launch { currentDateFlow(zone, clock).toList(dates) }
        runCurrent()
        assertEquals(listOf(LocalDate.of(2026, 12, 26)), dates)

        // The user (or a time-zone change) moves the clock back one day mid-morning.
        // Nothing is scheduled until midnight, so the minute tick must catch it.
        advanceTimeBy(20_000L)
        offset = -java.time.Duration.ofDays(1).toMillis()
        advanceTimeBy(41_000L)
        runCurrent()
        assertEquals(listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 25)), dates)
    }
}
