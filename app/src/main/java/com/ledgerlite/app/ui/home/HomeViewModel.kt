package com.ledgerlite.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.TransactionWithDetails
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.domain.recent.RecentPager
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val pending: List<PendingEntry> = emptyList(),
    /** One page of active transactions, newest first; see [RecentPager]. */
    val recent: List<TransactionWithDetails> = emptyList(),
    val recentPage: Int = 0,
    val recentPageCount: Int = 0,
    val activeTransactionCount: Int = 0,
    /** Selected range of the hero card; TODAY on every fresh launch. */
    val period: HomePeriod = HomePeriod.TODAY,
    val totalCents: Long = 0,
    val count: Int = 0,
    /** Human description of what [totalCents] covers, e.g. "2026年12月21日 – 12月27日". */
    val rangeLabel: String = "",
    /** Local date the summary was computed for; drives the 今天 / 昨天 hints. */
    val today: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
)

private data class PeriodSummary(
    val period: HomePeriod,
    val today: LocalDate,
    val rangeLabel: String,
    val totalCents: Long = 0,
    val count: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val period = MutableStateFlow(HomePeriod.TODAY)
    private val recentPage = MutableStateFlow(0)

    private val eventsChannel = Channel<String>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    init {
        // A page can run empty when its rows are archived; fall back to the last page
        // that still has rows instead of showing a blank list with a wrong page number.
        viewModelScope.launch {
            repository.observeActiveTransactionCount().collect { count ->
                val coerced = RecentPager.coercePage(recentPage.value, count)
                if (coerced != recentPage.value) recentPage.value = coerced
            }
        }
    }

    private val periodSummary: Flow<PeriodSummary> = combine(
        period,
        currentDateFlow(zone, clock),
    ) { selected, today ->
        PeriodSummary(
            period = selected,
            today = today,
            rangeLabel = selected.rangeLabel(selected.resolve(today, zone)),
        )
    }.flatMapLatest { summary ->
        // The range changes with the selection and at every local midnight; each
        // change swaps in a fresh Room query and drops the previous subscription.
        val range = summary.period.resolve(summary.today, zone)
        repository.observeRangeSummary(range.startInclusive, range.endExclusive)
            .map { totals -> summary.copy(totalCents = totals.totalCents, count = totals.count) }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observePending(),
        recentPage.flatMapLatest { repository.observeRecentPage(it) },
        repository.observeActiveTransactionCount(),
        periodSummary,
    ) { pending, recent, activeCount, summary ->
        HomeUiState(
            pending = pending,
            recent = recent,
            recentPage = RecentPager.coercePage(recentPage.value, activeCount),
            recentPageCount = RecentPager.pageCount(activeCount),
            activeTransactionCount = activeCount,
            period = summary.period,
            totalCents = summary.totalCents,
            count = summary.count,
            rangeLabel = summary.rangeLabel,
            today = summary.today,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun selectPeriod(selected: HomePeriod) {
        period.value = selected
    }

    /** [page] is 0-based; values beyond the last page are clamped. */
    fun selectRecentPage(page: Int) {
        recentPage.value = page.coerceAtLeast(0)
    }

    /**
     * Soft removal: the row leaves 最近流水 and every statistic at once. Nothing is
     * deleted — 统计 → 查看已归档的流水记录 brings it back.
     */
    fun archiveTransaction(id: Long) {
        viewModelScope.launch {
            val archived = repository.setTransactionArchived(id, archived = true)
            eventsChannel.send(
                if (archived) {
                    "已归档这笔流水，不再计入统计；可在统计页「查看已归档的流水记录」中恢复"
                } else {
                    "这笔流水已经归档或不存在"
                },
            )
        }
    }

    fun dismissPending(id: Long) {
        viewModelScope.launch {
            val dismissed = repository.dismissPending(id)
            eventsChannel.send(
                if (dismissed) "已忽略这条待记账条目" else "这条待记账条目已处理，无需重复忽略",
            )
        }
    }
}
