package com.ledgerlite.app.domain.stats

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class StatsPeriod(val label: String) {
    THIS_WEEK("本周"),
    THIS_MONTH("本月"),
    LAST_MONTH("上月"),
    THIS_YEAR("本年"),
    CUSTOM("自定义"),
}

data class DateRange(
    val startInclusive: Long,
    val endExclusive: Long,
    val startDate: LocalDate,
    val endDateInclusive: LocalDate,
) {
    val dayCount: Int
        get() = ChronoUnit.DAYS.between(startDate, endDateInclusive).toInt() + 1
}

/**
 * Resolves [StatsPeriod] against local calendar dates in [zone].
 * endExclusive is always the start of the next local day after endDateInclusive.
 */
fun resolveDateRange(
    period: StatsPeriod,
    today: LocalDate,
    zone: ZoneId,
    customStart: LocalDate? = null,
    customEnd: LocalDate? = null,
): DateRange? {
    val (first, lastExclusive) = when (period) {
        StatsPeriod.THIS_WEEK -> {
            val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            start to start.plusWeeks(1)
        }
        StatsPeriod.THIS_MONTH -> {
            val start = today.withDayOfMonth(1)
            start to start.plusMonths(1)
        }
        StatsPeriod.LAST_MONTH -> {
            val start = today.withDayOfMonth(1).minusMonths(1)
            start to start.plusMonths(1)
        }
        StatsPeriod.THIS_YEAR -> {
            val start = today.withDayOfYear(1)
            start to start.plusYears(1)
        }
        StatsPeriod.CUSTOM -> {
            if (customStart == null || customEnd == null || customStart > customEnd) return null
            customStart to customEnd.plusDays(1)
        }
    }
    return DateRange(
        startInclusive = first.atStartOfDay(zone).toInstant().toEpochMilli(),
        endExclusive = lastExclusive.atStartOfDay(zone).toInstant().toEpochMilli(),
        startDate = first,
        endDateInclusive = lastExclusive.minusDays(1),
    )
}

/** Calendar-previous period used by the "上期对比" line. */
fun previousDateRange(period: StatsPeriod, range: DateRange, zone: ZoneId): DateRange {
    val start = range.startDate
    val endExclusive = range.endDateInclusive.plusDays(1)
    val (prevStart, prevEndExclusive) = when (period) {
        StatsPeriod.THIS_WEEK -> start.minusWeeks(1) to endExclusive.minusWeeks(1)
        StatsPeriod.THIS_MONTH -> start.minusMonths(1) to endExclusive.minusMonths(1)
        StatsPeriod.LAST_MONTH -> start.minusMonths(1) to endExclusive.minusMonths(1)
        StatsPeriod.THIS_YEAR -> start.minusYears(1) to endExclusive.minusYears(1)
        StatsPeriod.CUSTOM -> {
            val days = ChronoUnit.DAYS.between(start, endExclusive)
            start.minusDays(days) to start
        }
    }
    return DateRange(
        startInclusive = prevStart.atStartOfDay(zone).toInstant().toEpochMilli(),
        endExclusive = prevEndExclusive.atStartOfDay(zone).toInstant().toEpochMilli(),
        startDate = prevStart,
        endDateInclusive = prevEndExclusive.minusDays(1),
    )
}

enum class TimeBucket(val label: String) {
    DAY("按日"),
    WEEK("按周"),
    MONTH("按月"),
}

/**
 * The one filter object shared by chart, summary, and all Room queries.
 * Empty categoryIds means all categories; empty itemIds means all items.
 * Item filters are intentionally cleared by the UI unless a category is selected.
 */
data class StatsQuery(
    val startInclusive: Long,
    val endExclusive: Long,
    val categoryIds: Set<Long> = emptySet(),
    val itemIds: Set<Long> = emptySet(),
) {
    val allCategories: Boolean get() = categoryIds.isEmpty()
    val allItems: Boolean get() = itemIds.isEmpty()
}

data class PieSlice(
    val label: String,
    val totalCents: Long,
)

data class TimeChartPoint(
    val bucketKey: String,
    val shortLabel: String,
    val fullLabel: String,
    val currentCents: Long,
    val previousCents: Long? = null,
    val movingAverageCents: Long? = null,
)

/** Builds a SQL-bucket-key -> readable label mapping and zero-fills empty periods. */
object StatsBuckets {
    fun bucketKey(date: LocalDate, bucket: TimeBucket): String = when (bucket) {
        TimeBucket.DAY -> date.toString()
        TimeBucket.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
        TimeBucket.MONTH -> date.withDayOfMonth(1).toString()
    }

    fun bucketStarts(range: DateRange, bucket: TimeBucket): List<LocalDate> {
        val first = when (bucket) {
            TimeBucket.DAY -> range.startDate
            TimeBucket.WEEK -> range.startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            TimeBucket.MONTH -> range.startDate.withDayOfMonth(1)
        }
        val lastExclusive = range.endDateInclusive.plusDays(1)
        val result = mutableListOf<LocalDate>()
        var cursor = first
        while (cursor.isBefore(lastExclusive)) {
            result += cursor
            cursor = when (bucket) {
                TimeBucket.DAY -> cursor.plusDays(1)
                TimeBucket.WEEK -> cursor.plusWeeks(1)
                TimeBucket.MONTH -> cursor.plusMonths(1)
            }
        }
        return result
    }

    fun shortLabel(date: LocalDate, bucket: TimeBucket): String = when (bucket) {
        TimeBucket.DAY -> "${date.monthValue}/${date.dayOfMonth}"
        TimeBucket.WEEK -> "${date.monthValue}/${date.dayOfMonth}"
        TimeBucket.MONTH -> "${date.year % 100}/${date.monthValue.toString().padStart(2, '0')}"
    }

    fun fullLabel(date: LocalDate, bucket: TimeBucket): String = when (bucket) {
        TimeBucket.DAY -> "${date.monthValue}月${date.dayOfMonth}日"
        TimeBucket.WEEK -> "${date.monthValue}月${date.dayOfMonth}日当周"
        TimeBucket.MONTH -> "${date.year}年${date.monthValue}月"
    }
}

/**
 * Alignment/derived averages are computed only on already-aggregated bucket values.
 * All inputs and outputs remain Long cents; no unaggregated rows enter this code.
 */
object StatsCalculator {
    /** Zero-fills the current period only (used by the bar chart). */
    fun alignTimePoints(
        currentBucketDates: List<LocalDate>,
        bucket: TimeBucket,
        current: Map<String, Long>,
        withMovingAverage: Boolean = false,
        movingAverageWindow: Int = 7,
    ): List<TimeChartPoint> = alignTimePoints(
        currentBucketDates = currentBucketDates,
        previousBucketDates = emptyList(),
        bucket = bucket,
        current = current,
        previous = null,
        withMovingAverage = withMovingAverage,
        movingAverageWindow = movingAverageWindow,
    )

    /**
     * Previous buckets are aligned by position (e.g. day 1 of this month against day 1
     * of last month), which is what “同期对比” means on the chart. The previous
     * period's SQL sums are keyed by its own calendar buckets.
     */
    fun alignTimePoints(
        currentBucketDates: List<LocalDate>,
        previousBucketDates: List<LocalDate>,
        bucket: TimeBucket,
        current: Map<String, Long>,
        previous: Map<String, Long>? = null,
        withMovingAverage: Boolean = false,
        movingAverageWindow: Int = 7,
    ): List<TimeChartPoint> {
        val currentValues = currentBucketDates.map { current[StatsBuckets.bucketKey(it, bucket)] ?: 0L }
        val previousValues = previous?.let { prev ->
            previousBucketDates.map { prev[StatsBuckets.bucketKey(it, bucket)] ?: 0L }
        }
        val averages = if (withMovingAverage) {
            movingAverages(currentValues, window = movingAverageWindow)
        } else {
            List(currentValues.size) { null }
        }
        return currentBucketDates.mapIndexed { index, date ->
            TimeChartPoint(
                bucketKey = StatsBuckets.bucketKey(date, bucket),
                shortLabel = StatsBuckets.shortLabel(date, bucket),
                fullLabel = StatsBuckets.fullLabel(date, bucket),
                currentCents = currentValues[index],
                previousCents = previousValues?.getOrNull(index),
                movingAverageCents = averages[index],
            )
        }
    }

    /** Trailing moving average (window=7, including the current bucket). */
    fun movingAverages(values: List<Long>, window: Int = 7): List<Long?> {
        require(window > 0) { "window must be positive" }
        return values.indices.map { index ->
            if (index < window - 1) {
                null
            } else {
                var sum = 0L
                for (i in index - window + 1..index) sum += values[i]
                java.math.BigDecimal.valueOf(sum)
                    .divide(java.math.BigDecimal.valueOf(window.toLong()), 0, java.math.RoundingMode.HALF_UP)
                    .longValueExact()
            }
        }
    }

    fun percent(cents: Long, totalCents: Long): java.math.BigDecimal {
        if (totalCents <= 0L || cents <= 0L) return java.math.BigDecimal.ZERO
        return java.math.BigDecimal.valueOf(cents)
            .multiply(java.math.BigDecimal.valueOf(100))
            .divide(java.math.BigDecimal.valueOf(totalCents), 1, java.math.RoundingMode.HALF_UP)
    }
}
