package com.ledgerlite.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.TransactionWithDetails
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.domain.stats.StatsPeriod
import com.ledgerlite.app.domain.stats.resolveDateRange
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val pending: List<PendingEntry> = emptyList(),
    val recent: List<TransactionWithDetails> = emptyList(),
    val monthTotalCents: Long = 0,
    val monthCount: Int = 0,
    val isLoading: Boolean = true,
)

class HomeViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {
    private val zone = ZoneId.systemDefault()
    private val monthRange = resolveDateRange(
        period = StatsPeriod.THIS_MONTH,
        today = LocalDate.now(zone),
        zone = zone,
    )!!

    private val eventsChannel = Channel<String>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observePending(),
        repository.observeRecentTransactions(limit = 12),
        repository.observeRangeSummary(monthRange.startInclusive, monthRange.endExclusive),
    ) { pending, recent, summary ->
        HomeUiState(
            pending = pending,
            recent = recent,
            monthTotalCents = summary.totalCents,
            monthCount = summary.count,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun dismissPending(id: Long) {
        viewModelScope.launch {
            val dismissed = repository.dismissPending(id)
            eventsChannel.send(
                if (dismissed) "已忽略这条待记账条目" else "这条待记账条目已处理，无需重复忽略",
            )
        }
    }
}
