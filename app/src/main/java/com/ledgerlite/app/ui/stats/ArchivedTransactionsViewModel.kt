package com.ledgerlite.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.model.TransactionWithDetails
import com.ledgerlite.app.data.repository.LedgerRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ArchivedUiState(
    val transactions: List<TransactionWithDetails> = emptyList(),
    val isLoading: Boolean = true,
)

/** 统计 → 查看已归档的流水记录: read-only list plus one restore action per row. */
class ArchivedTransactionsViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {
    private val eventsChannel = Channel<String>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<ArchivedUiState> = repository.observeArchivedTransactions()
        .map { ArchivedUiState(transactions = it, isLoading = false) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ArchivedUiState(),
        )

    /** Puts the transaction back into 最近流水 and every statistic; nothing else changes. */
    fun restore(id: Long) {
        viewModelScope.launch {
            val restored = repository.setTransactionArchived(id, archived = false)
            eventsChannel.send(
                if (restored) {
                    "已恢复这笔流水，重新计入最近流水和统计"
                } else {
                    "这笔流水不在已归档列表中"
                },
            )
        }
    }
}
