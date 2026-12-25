package com.ledgerlite.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.TransactionWithDetails
import com.ledgerlite.app.data.repository.LedgerRepository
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
    val recent: List<TransactionWithDetails> = emptyList(),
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

class HomeViewModel(
    private val repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val period = MutableStateFlow(HomePeriod.TODAY)

    private val eventsChannel = Channel<String>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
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
        repository.observeRecentTransactions(limit = 12),
        periodSummary,
    ) { pending, recent, summary ->
        HomeUiState(
            pending = pending,
            recent = recent,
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

    fun dismissPending(id: Long) {
        viewModelScope.launch {
            val dismissed = repository.dismissPending(id)
            eventsChannel.send(
                if (dismissed) "已忽略这条待记账条目" else "这条待记账条目已处理，无需重复忽略",
            )
        }
    }
}
