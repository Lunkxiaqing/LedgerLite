package com.ledgerlite.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.FilterSummary
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.data.repository.StatsRepository
import com.ledgerlite.app.domain.stats.DateRange
import com.ledgerlite.app.domain.stats.PieSlice
import com.ledgerlite.app.domain.stats.StatsBuckets
import com.ledgerlite.app.domain.stats.StatsCalculator
import com.ledgerlite.app.domain.stats.StatsPeriod
import com.ledgerlite.app.domain.stats.StatsQuery
import com.ledgerlite.app.domain.stats.TimeBucket
import com.ledgerlite.app.domain.stats.TimeChartPoint
import com.ledgerlite.app.domain.stats.previousDateRange
import com.ledgerlite.app.domain.stats.resolveDateRange
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first

enum class StatsChartType(val label: String) {
    PIE("占比"),
    BAR("柱状"),
    LINE("趋势"),
}

enum class PieDimension(val label: String) {
    CATEGORY("按分区"),
    ITEM("按条目"),
}

enum class BarDimension(val label: String) {
    TIME("按时间"),
    CATEGORY("按分区"),
}

data class StatsFilter(
    val period: StatsPeriod = StatsPeriod.THIS_MONTH,
    val customStart: LocalDate? = null,
    val customEnd: LocalDate? = null,
    /** Empty = 全部分区. Non-empty may contain one or many. */
    val selectedCategoryIds: Set<Long> = emptySet(),
    /** Empty = 全部条目. Always cleared when no category is selected. */
    val selectedItemIds: Set<Long> = emptySet(),
    val chartType: StatsChartType = StatsChartType.PIE,
    val pieDimension: PieDimension = PieDimension.CATEGORY,
    val barDimension: BarDimension = BarDimension.TIME,
    val granularity: TimeBucket = TimeBucket.DAY,
    val comparePrevious: Boolean = false,
    val showMovingAverage: Boolean = false,
)

sealed interface StatsChartData {
    data object None : StatsChartData

    data class Pie(
        val slices: List<PieSlice>,
        val positiveTotalCents: Long,
        val splitByItem: Boolean,
        val autoSwitchedBySingleCategory: Boolean,
    ) : StatsChartData

    data class BarTime(
        val points: List<TimeChartPoint>,
        val bucket: TimeBucket,
    ) : StatsChartData

    data class BarCategory(val bars: List<PieSlice>) : StatsChartData

    data class Line(
        val points: List<TimeChartPoint>,
        val comparePrevious: Boolean,
        val movingAverage: Boolean,
        val bucket: TimeBucket,
        val movingAverageWindow: Int,
    ) : StatsChartData
}

data class StatsUiState(
    val filter: StatsFilter = StatsFilter(),
    val categories: List<Category> = emptyList(),
    val items: List<Item> = emptyList(),
    val range: DateRange? = null,
    val rangeLabel: String = "",
    val summary: FilterSummary? = null,
    val chart: StatsChartData = StatsChartData.None,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

private data class StatsLookup(
    val filter: StatsFilter,
    val categories: List<Category>,
    val items: List<Item>,
    val today: LocalDate,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val statsRepository: StatsRepository,
    repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    private val filter = MutableStateFlow(StatsFilter())
    private val today = MutableStateFlow(LocalDate.now(zone))
    private val allCategories = repository.observeAllCategories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val allItems = repository.observeAllItems()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Shown next to the "查看已归档的流水记录" entry at the bottom of the stats page. */
    val archivedCount: StateFlow<Int> = repository.observeArchivedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val uiState: StateFlow<StatsUiState> = combine(
        filter,
        allCategories,
        allItems,
        today,
    ) { currentFilter, categories, items, currentToday ->
        StatsLookup(currentFilter, categories, items, currentToday)
    }.flatMapLatest { lookup ->
        flow {
            emit(
                StatsUiState(
                    filter = lookup.filter,
                    categories = lookup.categories,
                    items = lookup.items,
                    isLoading = true,
                ),
            )
            try {
                emit(buildDashboard(lookup))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                emit(
                    StatsUiState(
                        filter = lookup.filter,
                        categories = lookup.categories,
                        items = lookup.items,
                        isLoading = false,
                        errorMessage = "读取统计失败，请重试。账本本身没有被修改。",
                    ),
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatsUiState(),
    )

    /** Called when the stats screen is shown; also picks up a date change after midnight. */
    fun refresh() {
        today.value = LocalDate.now(zone)
    }

    fun selectPeriod(period: StatsPeriod) {
        val now = LocalDate.now(zone)
        filter.update { current ->
            when (period) {
                StatsPeriod.CUSTOM -> {
                    val start = current.customStart ?: now.withDayOfMonth(1)
                    val end = current.customEnd ?: now
                    val fixedStart = minOf(start, end)
                    val fixedEnd = maxOf(start, end)
                    val range = resolveDateRange(
                        StatsPeriod.CUSTOM, now, zone, fixedStart, fixedEnd,
                    )!!
                    current.copy(
                        period = StatsPeriod.CUSTOM,
                        customStart = fixedStart,
                        customEnd = fixedEnd,
                        granularity = defaultGranularity(range),
                    )
                }
                else -> {
                    val range = resolveDateRange(period, now, zone)!!
                    current.copy(period = period, granularity = defaultGranularity(range))
                }
            }
        }
    }

    fun setCustomStart(date: LocalDate) {
        filter.update { current ->
            val currentEnd = current.customEnd ?: LocalDate.now(zone)
            val end = if (date > currentEnd) date else currentEnd
            val range = resolveDateRange(StatsPeriod.CUSTOM, LocalDate.now(zone), zone, date, end)!!
            current.copy(
                period = StatsPeriod.CUSTOM,
                customStart = date,
                customEnd = end,
                granularity = defaultGranularity(range),
            )
        }
    }

    fun setCustomEnd(date: LocalDate) {
        filter.update { current ->
            val currentStart = current.customStart ?: LocalDate.now(zone).withDayOfMonth(1)
            val start = if (date < currentStart) date else currentStart
            val range = resolveDateRange(StatsPeriod.CUSTOM, LocalDate.now(zone), zone, start, date)!!
            current.copy(
                period = StatsPeriod.CUSTOM,
                customStart = start,
                customEnd = date,
                granularity = defaultGranularity(range),
            )
        }
    }

    fun selectAllCategories() {
        filter.update { it.copy(selectedCategoryIds = emptySet(), selectedItemIds = emptySet()) }
    }

    fun toggleCategory(categoryId: Long) {
        val items = allItems.value
        filter.update { current ->
            val nextCategories = if (categoryId in current.selectedCategoryIds) {
                current.selectedCategoryIds - categoryId
            } else {
                current.selectedCategoryIds + categoryId
            }
            val nextItems = if (nextCategories.isEmpty()) {
                emptySet()
            } else {
                current.selectedItemIds.filterTo(mutableSetOf()) { itemId ->
                    items.firstOrNull { it.id == itemId }?.categoryId in nextCategories
                }
            }
            current.copy(
                selectedCategoryIds = nextCategories,
                selectedItemIds = nextItems,
            )
        }
    }

    fun selectAllItems() {
        filter.update { it.copy(selectedItemIds = emptySet()) }
    }

    fun toggleItem(itemId: Long) {
        val item = allItems.value.firstOrNull { it.id == itemId } ?: return
        filter.update { current ->
            if (item.categoryId !in current.selectedCategoryIds) {
                current
            } else {
                val next = if (itemId in current.selectedItemIds) {
                    current.selectedItemIds - itemId
                } else {
                    current.selectedItemIds + itemId
                }
                current.copy(selectedItemIds = next)
            }
        }
    }

    fun selectChartType(type: StatsChartType) {
        filter.update { it.copy(chartType = type) }
    }

    fun selectPieDimension(dimension: PieDimension) {
        filter.update { it.copy(pieDimension = dimension) }
    }

    fun selectBarDimension(dimension: BarDimension) {
        filter.update { it.copy(barDimension = dimension) }
    }

    fun selectGranularity(bucket: TimeBucket) {
        filter.update { it.copy(granularity = bucket) }
    }

    fun toggleComparePrevious() {
        filter.update { it.copy(comparePrevious = !it.comparePrevious) }
    }

    fun toggleMovingAverage() {
        filter.update { it.copy(showMovingAverage = !it.showMovingAverage) }
    }

    fun switchToThisMonth() {
        selectPeriod(StatsPeriod.THIS_MONTH)
    }

    private suspend fun buildDashboard(lookup: StatsLookup): StatsUiState {
        val currentFilter = lookup.filter
        val range = resolveDateRange(
            period = currentFilter.period,
            today = lookup.today,
            zone = zone,
            customStart = currentFilter.customStart,
            customEnd = currentFilter.customEnd,
        ) ?: return StatsUiState(
            filter = currentFilter,
            categories = lookup.categories,
            items = lookup.items,
            isLoading = false,
            errorMessage = "请选择有效的自定义起止日期。",
        )
        // The same StatsQuery object is passed to summary, pie, bar, line and previous-period queries.
        val query = StatsQuery(
            startInclusive = range.startInclusive,
            endExclusive = range.endExclusive,
            categoryIds = currentFilter.selectedCategoryIds,
            itemIds = currentFilter.selectedItemIds,
        )
        val summary = statsRepository.observeSummary(query).first()
        val chart = if (summary.count == 0) {
            StatsChartData.None
        } else {
            buildChart(currentFilter, range, query, lookup)
        }
        return StatsUiState(
            filter = currentFilter,
            categories = lookup.categories,
            items = lookup.items,
            range = range,
            rangeLabel = formatRange(range),
            summary = summary,
            chart = chart,
            isLoading = false,
        )
    }

    private suspend fun buildChart(
        currentFilter: StatsFilter,
        range: DateRange,
        query: StatsQuery,
        lookup: StatsLookup,
    ): StatsChartData {
        val categoryNames = lookup.categories.associate { it.id to it.name }
        val itemsById = lookup.items.associateBy { it.id }
        return when (currentFilter.chartType) {
            StatsChartType.PIE -> {
                val singleCategory = currentFilter.selectedCategoryIds.size == 1
                val splitByItem = singleCategory || currentFilter.pieDimension == PieDimension.ITEM
                val slices: List<PieSlice> = if (splitByItem) {
                    statsRepository.observeItemExpenseSums(query).first().mapNotNull { sum ->
                        val item = itemsById[sum.itemId] ?: return@mapNotNull null
                        val label = if (singleCategory) {
                            item.name
                        } else {
                            "${categoryNames[item.categoryId] ?: "未知分区"} · ${item.name}"
                        }
                        PieSlice(label = label, totalCents = sum.totalCents)
                    }
                } else {
                    statsRepository.observeCategoryExpenseSums(query).first().map { sum ->
                        PieSlice(
                            label = categoryNames[sum.categoryId] ?: "未知分区",
                            totalCents = sum.totalCents,
                        )
                    }
                }
                StatsChartData.Pie(
                    slices = slices.filter { it.totalCents > 0L },
                    positiveTotalCents = slices.sumOf { it.totalCents },
                    splitByItem = splitByItem,
                    autoSwitchedBySingleCategory = singleCategory,
                )
            }

            StatsChartType.BAR -> {
                if (currentFilter.barDimension == BarDimension.CATEGORY) {
                    val bars = statsRepository.observeCategorySums(query).first().map { sum ->
                        PieSlice(
                            label = categoryNames[sum.categoryId] ?: "未知分区",
                            totalCents = sum.totalCents,
                        )
                    }
                    StatsChartData.BarCategory(bars)
                } else {
                    val bucket = currentFilter.granularity
                    val sums = statsRepository.observeTimeBucketSums(query, bucket).first()
                        .associate { it.bucket to it.totalCents }
                    val dates = StatsBuckets.bucketStarts(range, bucket)
                    StatsChartData.BarTime(
                        points = StatsCalculator.alignTimePoints(
                            currentBucketDates = dates,
                            bucket = bucket,
                            current = sums,
                        ),
                        bucket = bucket,
                    )
                }
            }

            StatsChartType.LINE -> {
                val bucket = currentFilter.granularity
                val dates = StatsBuckets.bucketStarts(range, bucket)
                val current = statsRepository.observeTimeBucketSums(query, bucket).first()
                    .associate { it.bucket to it.totalCents }
                val previous = if (currentFilter.comparePrevious) {
                    val prevRange = previousDateRange(currentFilter.period, range, zone)
                    val prevQuery = StatsQuery(
                        startInclusive = prevRange.startInclusive,
                        endExclusive = prevRange.endExclusive,
                        categoryIds = query.categoryIds,
                        itemIds = query.itemIds,
                    )
                    statsRepository.observeTimeBucketSums(prevQuery, bucket).first()
                        .associate { it.bucket to it.totalCents }
                } else {
                    null
                }
                val previousDates = if (currentFilter.comparePrevious) {
                    StatsBuckets.bucketStarts(previousDateRange(currentFilter.period, range, zone), bucket)
                } else {
                    emptyList()
                }
                val window = when (bucket) {
                    TimeBucket.DAY -> 7
                    TimeBucket.WEEK -> 4
                    TimeBucket.MONTH -> 3
                }
                StatsChartData.Line(
                    points = StatsCalculator.alignTimePoints(
                        currentBucketDates = dates,
                        previousBucketDates = previousDates,
                        bucket = bucket,
                        current = current,
                        previous = previous,
                        withMovingAverage = currentFilter.showMovingAverage,
                        movingAverageWindow = window,
                    ),
                    comparePrevious = currentFilter.comparePrevious,
                    movingAverage = currentFilter.showMovingAverage,
                    bucket = bucket,
                    movingAverageWindow = window,
                )
            }
        }
    }

    private fun defaultGranularity(range: DateRange): TimeBucket = when {
        range.dayCount <= 45 -> TimeBucket.DAY
        range.dayCount <= 240 -> TimeBucket.WEEK
        else -> TimeBucket.MONTH
    }

    private fun formatRange(range: DateRange): String {
        val formatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
        val start = range.startDate.format(formatter)
        val end = range.endDateInclusive.format(formatter)
        return if (range.startDate == range.endDateInclusive) start else "$start – $end"
    }
}
