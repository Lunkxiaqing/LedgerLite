package com.ledgerlite.app.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.domain.parser.MoneyParser
import com.ledgerlite.app.domain.stats.PieSlice
import com.ledgerlite.app.domain.stats.StatsCalculator
import com.ledgerlite.app.domain.stats.StatsPeriod
import com.ledgerlite.app.domain.stats.TimeBucket
import com.ledgerlite.app.domain.stats.TimeChartPoint
import com.ledgerlite.app.ui.common.EmptyStateCard
import com.ledgerlite.app.ui.common.LedgerCard
import com.ledgerlite.app.ui.common.ScreenHeader
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DatePickerTarget { START, END }

@Composable
fun StatsRoute(viewModel: StatsViewModel, onOpenArchived: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val archivedCount by viewModel.archivedCount.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    StatsScreen(
        state = state,
        archivedCount = archivedCount,
        onOpenArchived = onOpenArchived,
        onRefresh = viewModel::refresh,
        onSelectPeriod = viewModel::selectPeriod,
        onCustomStart = viewModel::setCustomStart,
        onCustomEnd = viewModel::setCustomEnd,
        onAllCategories = viewModel::selectAllCategories,
        onToggleCategory = viewModel::toggleCategory,
        onAllItems = viewModel::selectAllItems,
        onToggleItem = viewModel::toggleItem,
        onChartType = viewModel::selectChartType,
        onPieDimension = viewModel::selectPieDimension,
        onBarDimension = viewModel::selectBarDimension,
        onGranularity = viewModel::selectGranularity,
        onToggleCompare = viewModel::toggleComparePrevious,
        onToggleMovingAverage = viewModel::toggleMovingAverage,
        onSwitchToThisMonth = viewModel::switchToThisMonth,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: StatsUiState,
    archivedCount: Int,
    onOpenArchived: () -> Unit,
    onRefresh: () -> Unit,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onCustomStart: (LocalDate) -> Unit,
    onCustomEnd: (LocalDate) -> Unit,
    onAllCategories: () -> Unit,
    onToggleCategory: (Long) -> Unit,
    onAllItems: () -> Unit,
    onToggleItem: (Long) -> Unit,
    onChartType: (StatsChartType) -> Unit,
    onPieDimension: (PieDimension) -> Unit,
    onBarDimension: (BarDimension) -> Unit,
    onGranularity: (TimeBucket) -> Unit,
    onToggleCompare: () -> Unit,
    onToggleMovingAverage: () -> Unit,
    onSwitchToThisMonth: () -> Unit,
) {
    var datePickerTarget by remember { mutableStateOf<DatePickerTarget?>(null) }
    val filter = state.filter
    val singleCategory = filter.selectedCategoryIds.size == 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScreenHeader(
            title = "统计",
            subtitle = "先选时间，再看什么，最后怎么看",
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "time-filter") {
                TimeFilterCard(
                    filter = filter,
                    rangeLabel = state.rangeLabel,
                    onSelectPeriod = onSelectPeriod,
                    onPickStart = { datePickerTarget = DatePickerTarget.START },
                    onPickEnd = { datePickerTarget = DatePickerTarget.END },
                )
            }
            item(key = "dimension-filter") {
                DimensionFilterCard(
                    filter = filter,
                    categories = state.categories,
                    items = state.items,
                    onAllCategories = onAllCategories,
                    onToggleCategory = onToggleCategory,
                    onAllItems = onAllItems,
                    onToggleItem = onToggleItem,
                )
            }
            item(key = "chart-config") {
                ChartConfigCard(
                    filter = filter,
                    singleCategory = singleCategory,
                    onChartType = onChartType,
                    onPieDimension = onPieDimension,
                    onBarDimension = onBarDimension,
                    onGranularity = onGranularity,
                    onToggleCompare = onToggleCompare,
                    onToggleMovingAverage = onToggleMovingAverage,
                )
            }

            when {
                state.isLoading -> item(key = "loading") {
                    LoadingChartCard()
                }
                state.errorMessage != null -> item(key = "error") {
                    EmptyStateCard(
                        icon = Icons.Outlined.ErrorOutline,
                        title = "无法读取统计",
                        message = state.errorMessage,
                        actionLabel = "重试",
                        onAction = onRefresh,
                    )
                }
                state.summary != null && state.summary.count == 0 -> item(key = "empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Insights,
                        title = "当前筛选条件下没有记录",
                        message = "换一个时间范围，或清除分区 / 条目筛选。也可以点下面回到本月。",
                        actionLabel = "切换为本月",
                        onAction = onSwitchToThisMonth,
                    )
                }
                state.summary != null -> {
                    item(key = "chart") {
                        ChartResultCard(
                            chart = state.chart,
                            filter = filter,
                            onChangeToBar = { onChartType(StatsChartType.BAR) },
                        )
                    }
                    item(key = "summary") {
                        ResultSummaryCard(
                            totalCents = state.summary.totalCents,
                            count = state.summary.count,
                        )
                    }
                }
            }

            // Always reachable at the very bottom, whatever the current filter shows.
            item(key = "archived-transactions") {
                OutlinedButton(
                    onClick = onOpenArchived,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        Icons.Outlined.Inventory2,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (archivedCount > 0) "查看已归档的流水记录（$archivedCount）" else "查看已归档的流水记录",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }

    datePickerTarget?.let { target ->
        val isStart = target == DatePickerTarget.START
        val fallbackStart = filter.customStart ?: LocalDate.now().withDayOfMonth(1)
        val fallbackEnd = filter.customEnd ?: LocalDate.now()
        val initialDate = if (isStart) fallbackStart else fallbackEnd
        LedgerDatePickerDialog(
            title = if (isStart) "选择开始日期" else "选择结束日期",
            initialDate = initialDate,
            onDismiss = { datePickerTarget = null },
            onConfirm = { date ->
                if (isStart) onCustomStart(date) else onCustomEnd(date)
                datePickerTarget = null
            },
        )
    }
}

@Composable
private fun StepCardTitle(step: Int, title: String, helper: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = step.toString(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        if (helper != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = helper,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeFilterCard(
    filter: StatsFilter,
    rangeLabel: String,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    LedgerCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            StepCardTitle(step = 1, title = "选时间", helper = "默认本月")
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                StatsPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = filter.period == period,
                        onClick = { onSelectPeriod(period) },
                        label = { Text(period.label) },
                        leadingIcon = selectedCheck(filter.period == period),
                    )
                }
            }
            if (filter.period == StatsPeriod.CUSTOM) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DateRangeButton(
                        label = "开始",
                        date = filter.customStart ?: LocalDate.now().withDayOfMonth(1),
                        onClick = onPickStart,
                        modifier = Modifier.weight(1f),
                    )
                    Text("至", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    DateRangeButton(
                        label = "结束",
                        date = filter.customEnd ?: LocalDate.now(),
                        onClick = onPickEnd,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (rangeLabel.isBlank()) "统计区间：请选择起止日期" else "统计区间：$rangeLabel",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DateRangeButton(
    label: String,
    date: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = date.format(DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.CHINA)),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun selectedCheck(selected: Boolean): (@Composable () -> Unit)? = if (selected) {
    {
        Icon(
            Icons.Rounded.Check,
            contentDescription = null,
            modifier = Modifier.size(FilterChipDefaults.IconSize),
        )
    }
} else {
    null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DimensionFilterCard(
    filter: StatsFilter,
    categories: List<Category>,
    items: List<Item>,
    onAllCategories: () -> Unit,
    onToggleCategory: (Long) -> Unit,
    onAllItems: () -> Unit,
    onToggleItem: (Long) -> Unit,
) {
    val selectedCategories = filter.selectedCategoryIds
    val categoriesById = remember(categories) { categories.associateBy { it.id } }
    val availableItems = remember(items, selectedCategories, categories) {
        if (selectedCategories.isEmpty()) {
            emptyList()
        } else {
            categories.filter { it.id in selectedCategories }.flatMap { category ->
                items.filter { it.categoryId == category.id }.sortedBy { it.sortOrder }
            }
        }
    }
    val multipleSelectedCategories = selectedCategories.size > 1
    LedgerCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            StepCardTitle(step = 2, title = "看什么", helper = "分区 → 条目")
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("分区", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                Text(
                    "全部 / 单选 / 多选",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            if (categories.isEmpty()) {
                Text(
                    text = "还没有分区。先到「分区管理」创建；未创建时只能看全部流水。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                item(key = "all-categories") {
                    FilterChip(
                        selected = selectedCategories.isEmpty(),
                        onClick = onAllCategories,
                        label = { Text("全部分区") },
                        leadingIcon = selectedCheck(selectedCategories.isEmpty()),
                    )
                }
                items(categories, key = { "category-filter-${it.id}" }) { category ->
                    val selected = category.id in selectedCategories
                    FilterChip(
                        selected = selected,
                        onClick = { onToggleCategory(category.id) },
                        label = {
                            Text(
                                text = category.name + if (category.isArchived) "（已归档）" else "",
                                maxLines = 1,
                            )
                        },
                        leadingIcon = selectedCheck(selected),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("条目", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (selectedCategories.isEmpty()) {
                        "未选分区时只显示「全部条目」"
                    } else {
                        "仅列出所选分区下的条目"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
            }
            Spacer(Modifier.height(4.dp))
            if (selectedCategories.isEmpty()) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    enabled = false,
                    label = { Text("全部条目") },
                    leadingIcon = selectedCheck(selected = true),
                )
            } else {
                if (availableItems.isEmpty()) {
                    Text(
                        text = "所选分区下没有可筛选的条目，当前按全部条目统计。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    item(key = "all-items") {
                        FilterChip(
                            selected = filter.selectedItemIds.isEmpty(),
                            onClick = onAllItems,
                            label = { Text("全部条目") },
                            leadingIcon = selectedCheck(filter.selectedItemIds.isEmpty()),
                        )
                    }
                    items(availableItems, key = { "item-filter-${it.id}" }) { item ->
                        val selected = item.id in filter.selectedItemIds
                        val categoryName = categoriesById[item.categoryId]?.name.orEmpty()
                        val label = if (multipleSelectedCategories) {
                            "$categoryName · ${item.name}" + if (item.isArchived) "（已归档）" else ""
                        } else {
                            item.name + if (item.isArchived) "（已归档）" else ""
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleItem(item.id) },
                            label = { Text(label, maxLines = 1) },
                            leadingIcon = selectedCheck(selected),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartConfigCard(
    filter: StatsFilter,
    singleCategory: Boolean,
    onChartType: (StatsChartType) -> Unit,
    onPieDimension: (PieDimension) -> Unit,
    onBarDimension: (BarDimension) -> Unit,
    onGranularity: (TimeBucket) -> Unit,
    onToggleCompare: () -> Unit,
    onToggleMovingAverage: () -> Unit,
) {
    LedgerCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            StepCardTitle(step = 3, title = "怎么看", helper = "改选项会立即重算")
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatsChartType.entries.forEach { type ->
                    FilterChip(
                        selected = filter.chartType == type,
                        onClick = { onChartType(type) },
                        label = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(text = type.label, textAlign = TextAlign.Center)
                            }
                        },
                        leadingIcon = null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            when (filter.chartType) {
                StatsChartType.PIE -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        FilterChip(
                            selected = !singleCategory && filter.pieDimension == PieDimension.CATEGORY,
                            onClick = { onPieDimension(PieDimension.CATEGORY) },
                            enabled = !singleCategory,
                            label = { Text(PieDimension.CATEGORY.label) },
                            leadingIcon = selectedCheck(!singleCategory && filter.pieDimension == PieDimension.CATEGORY),
                        )
                        FilterChip(
                            selected = singleCategory || filter.pieDimension == PieDimension.ITEM,
                            onClick = { onPieDimension(PieDimension.ITEM) },
                            label = { Text(PieDimension.ITEM.label) },
                            leadingIcon = selectedCheck(singleCategory || filter.pieDimension == PieDimension.ITEM),
                        )
                    }
                    Text(
                        text = if (singleCategory) {
                            "已筛选到 1 个分区，占比图自动改为按条目拆分。"
                        } else {
                            "饼图只统计正支出；退款 / 收入不参与占比。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatsChartType.BAR -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        BarDimension.entries.forEach { dimension ->
                            val selected = filter.barDimension == dimension
                            FilterChip(
                                selected = selected,
                                onClick = { onBarDimension(dimension) },
                                label = { Text(dimension.label) },
                                leadingIcon = selectedCheck(selected),
                            )
                        }
                    }
                    if (filter.barDimension == BarDimension.TIME) {
                        GranularityChips(selected = filter.granularity, onSelect = onGranularity)
                    }
                    Text(
                        text = if (filter.barDimension == BarDimension.TIME) {
                            "按日 / 周 / 月聚合，空时段补 0；退款记为负柱。"
                        } else {
                            "比较各分区净支出，支持正负值；退款 / 收入会显示为负柱。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatsChartType.LINE -> {
                    GranularityChips(selected = filter.granularity, onSelect = onGranularity)
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        FilterChip(
                            selected = filter.comparePrevious,
                            onClick = onToggleCompare,
                            label = { Text("上期对比") },
                            leadingIcon = selectedCheck(filter.comparePrevious),
                        )
                        FilterChip(
                            selected = filter.showMovingAverage,
                            onClick = onToggleMovingAverage,
                            label = { Text("移动平均") },
                            leadingIcon = selectedCheck(filter.showMovingAverage),
                        )
                    }
                    val window = when (filter.granularity) {
                        TimeBucket.DAY -> 7
                        TimeBucket.WEEK -> 4
                        TimeBucket.MONTH -> 3
                    }
                    Text(
                        text = "上期为日历上的前一周期；“移动平均”是最近 $window 个已聚合时段的均线（按日 / 周 / 月为 7 / 4 / 3）。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GranularityChips(selected: TimeBucket, onSelect: (TimeBucket) -> Unit) {
    Spacer(Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TimeBucket.entries.forEach { bucket ->
            val isSelected = selected == bucket
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(bucket) },
                label = { Text(bucket.label) },
                leadingIcon = selectedCheck(isSelected),
            )
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun LoadingChartCard() {
    LedgerCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "正在按新的筛选条件重新聚合…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ChartResultCard(
    chart: StatsChartData,
    filter: StatsFilter,
    onChangeToBar: () -> Unit,
) {
    LedgerCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            val title = when (chart) {
                is StatsChartData.Pie -> if (chart.splitByItem) "条目支出占比" else "分区支出占比"
                is StatsChartData.BarTime -> "支出时间分布"
                is StatsChartData.BarCategory -> "各分区净支出对比"
                is StatsChartData.Line -> "支出趋势"
                StatsChartData.None -> "图表"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when (chart) {
                        is StatsChartData.Pie -> "正支出 · 单位：元"
                        else -> "单位：元"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            when (chart) {
                is StatsChartData.Pie -> {
                    if (chart.slices.isEmpty()) {
                        NoPositivePie(onChangeToBar = onChangeToBar)
                    } else {
                        val palette = ledgerChartPalette()
                        PieSpendChart(data = chart, palette = palette)
                        Spacer(Modifier.height(6.dp))
                        PieLegend(data = chart, palette = palette)
                    }
                }
                is StatsChartData.BarTime -> {
                    if (chart.points.isEmpty()) {
                        ChartNoPoints()
                    } else {
                        TimeBarChart(points = chart.points, bucket = chart.bucket)
                        ChartFootnote(
                            when (chart.bucket) {
                                TimeBucket.DAY -> "按日聚合；空时间段补 0。周起点为周一。"
                                TimeBucket.WEEK -> "按周聚合（周一为一周起点）；空时间段补 0。"
                                TimeBucket.MONTH -> "按月聚合；空时间段补 0。含退款 / 收入抵减。"
                            },
                        )
                    }
                }
                is StatsChartData.BarCategory -> {
                    if (chart.bars.isEmpty()) {
                        ChartNoPoints()
                    } else {
                        CategoryBarChart(bars = chart.bars)
                        ChartFootnote("按分区汇总净支出；负数表示退款 / 收入抵减。")
                    }
                }
                is StatsChartData.Line -> {
                    if (chart.points.isEmpty()) {
                        ChartNoPoints()
                    } else {
                        val palette = ledgerChartPalette()
                        LineLegend(data = chart, palette = palette)
                        Spacer(Modifier.height(2.dp))
                        TrendLineChart(data = chart, palette = palette)
                        ChartFootnote(
                            buildString {
                                append("按${chart.bucket.label.removePrefix("按")}聚合，空时段补 0")
                                if (chart.comparePrevious) append("；虚线为上期（按位置对齐）")
                                if (chart.movingAverage) append("；均线窗口 ${chart.movingAverageWindow} 个聚合时段")
                                append("。")
                            },
                        )
                    }
                }
                StatsChartData.None -> ChartNoPoints()
            }
        }
    }
}

@Composable
private fun ChartFootnote(text: String) {
    Spacer(Modifier.height(4.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ChartNoPoints() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "当前筛选下没有可绘制的数据点。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoPositivePie(onChangeToBar: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Outlined.AutoGraph,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "当前筛选下没有正支出可计算占比",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "退款 / 收入为负数，不计入饼图；可改用柱状或趋势查看正负值。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onChangeToBar) { Text("改看柱状图") }
    }
}

@Composable
private fun PieLegend(data: StatsChartData.Pie, palette: List<Color>) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        data.slices.forEachIndexed { index, slice ->
            val percent = StatsCalculator.percent(slice.totalCents, data.positiveTotalCents)
                .setScale(1, RoundingMode.HALF_UP)
                .toPlainString()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(palette[index % palette.size]),
                )
                Text(
                    text = slice.label,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp, end = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$percent%",
                    modifier = Modifier.width(56.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
                Text(
                    text = MoneyParser.formatCents(slice.totalCents),
                    modifier = Modifier.width(92.dp),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LineLegend(data: StatsChartData.Line, palette: List<Color>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineLegendItem("本期", palette[0])
        if (data.comparePrevious) LineLegendItem("上期", palette[1])
        if (data.movingAverage) LineLegendItem("${data.movingAverageWindow} 期均线", palette[2])
    }
}

@Composable
private fun LineLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResultSummaryCard(totalCents: Long, count: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "筛选结果合计 ${MoneyParser.formatCents(totalCents)}，共 $count 笔",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "合计为净支出：退款 / 收入按负数抵减；占比图只计正支出；不含已归档的流水。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LedgerDatePickerDialog(
    title: String,
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onConfirm(
                            Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate(),
                        )
                    }
                },
                enabled = state.selectedDateMillis != null,
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    ) {
        DatePicker(
            state = state,
            title = {
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            showModeToggle = false,
        )
    }
}
