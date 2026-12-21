package com.ledgerlite.app.domain.stats

import java.math.BigDecimal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsCalculatorTest {
    private fun date(day: Int): LocalDate = LocalDate.of(2026, 12, day)

    @Test
    fun bucketKeysAndStartsMatchSqliteConventions() {
        assertEquals("2026-12-01", StatsBuckets.bucketKey(date(1), TimeBucket.DAY))
        // 2026-12-01 is a Tuesday; the Monday of that week is 2026-11-30.
        assertEquals("2026-11-30", StatsBuckets.bucketKey(date(1), TimeBucket.WEEK))
        assertEquals("2026-12-01", StatsBuckets.bucketKey(date(19), TimeBucket.MONTH))

        val range = DateRange(
            startInclusive = 0L,
            endExclusive = 1L,
            startDate = date(1),
            endDateInclusive = date(31),
        )
        assertEquals(31, StatsBuckets.bucketStarts(range, TimeBucket.DAY).size)
        assertEquals(
            listOf(
                LocalDate.of(2026, 11, 30),
                LocalDate.of(2026, 12, 7),
                LocalDate.of(2026, 12, 14),
                LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 28),
            ),
            StatsBuckets.bucketStarts(range, TimeBucket.WEEK),
        )
        assertEquals(listOf(date(1)), StatsBuckets.bucketStarts(range, TimeBucket.MONTH))
    }

    @Test
    fun timeSeriesZeroFillsEmptyBucketsWithoutLookingAtRawRows() {
        val dates = listOf(date(1), date(2), date(3))
        val points = StatsCalculator.alignTimePoints(
            currentBucketDates = dates,
            bucket = TimeBucket.DAY,
            current = mapOf("2026-12-01" to 1_200L, "2026-12-03" to 800L),
        )
        assertEquals(listOf(1_200L, 0L, 800L), points.map { it.currentCents })
        assertEquals(listOf("12/1", "12/2", "12/3"), points.map { it.shortLabel })
        assertEquals(listOf("12月1日", "12月2日", "12月3日"), points.map { it.fullLabel })
        assertEquals(listOf(null, null, null), points.map { it.movingAverageCents })
        assertEquals(listOf(null, null, null), points.map { it.previousCents })
    }

    @Test
    fun previousPeriodIsAlignedByPositionForSamePeriodComparison() {
        val currentDates = listOf(date(1), date(2), date(3))
        val previousDates = listOf(
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 2),
        )
        val points = StatsCalculator.alignTimePoints(
            currentBucketDates = currentDates,
            previousBucketDates = previousDates,
            bucket = TimeBucket.DAY,
            current = mapOf("2026-12-01" to 300L, "2026-12-02" to 400L, "2026-12-03" to 500L),
            previous = mapOf("2026-11-01" to 100L, "2026-11-02" to 200L),
        )
        assertEquals(listOf(100L, 200L, null), points.map { it.previousCents })
        assertEquals(listOf(300L, 400L, 500L), points.map { it.currentCents })
    }

    @Test
    fun trailingMovingAverageUsesLongCentsAndRoundsHalfUp() {
        assertEquals(listOf(null, 100L, 250L, 400L), StatsCalculator.movingAverages(listOf(100, 100, 400, 400), 2))
        assertEquals(listOf(null, 2L, 2L), StatsCalculator.movingAverages(listOf(1, 2, 2), 2))
        assertEquals(listOf(null, null, 10L), StatsCalculator.movingAverages(listOf(10, 10, 10), 3))
        val points = StatsCalculator.alignTimePoints(
            currentBucketDates = listOf(date(1), date(2), date(3)),
            bucket = TimeBucket.DAY,
            current = mapOf("2026-12-01" to 100L, "2026-12-02" to 200L, "2026-12-03" to 300L),
            withMovingAverage = true,
            movingAverageWindow = 2,
        )
        assertEquals(listOf(null, 150L, 250L), points.map { it.movingAverageCents })
    }

    @Test
    fun percentIsDerivedFromLongCentsWithDecimalDivision() {
        assertEquals(BigDecimal("35.5"), StatsCalculator.percent(3_550, 10_000))
        assertEquals(BigDecimal("100.0"), StatsCalculator.percent(10, 10))
        assertEquals(BigDecimal.ZERO, StatsCalculator.percent(0, 100))
        assertEquals(BigDecimal.ZERO, StatsCalculator.percent(100, 0))
    }
}
