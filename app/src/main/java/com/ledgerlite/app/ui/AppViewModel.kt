package com.ledgerlite.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.data.repository.PreferencesRepository
import com.ledgerlite.app.ui.ledger.EntrySheetRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MainTab(val label: String) {
    HOME("记账"),
    STATS("统计"),
    CATEGORIES("分区"),
}

enum class ExternalAction {
    OPEN_PENDING,
    OPEN_PERMISSIONS,
}

data class AppUiState(
    /** null while the DataStore preference is loading for the first time. */
    val onboardingCompleted: Boolean? = null,
    val showPermissions: Boolean = false,
    val selectedTab: MainTab = MainTab.HOME,
    val pendingCount: Int = 0,
    val entrySheetRequest: EntrySheetRequest? = null,
    /** The 已归档的流水记录 page is shown on top of the 统计 tab. */
    val showArchivedTransactions: Boolean = false,
)

/** Two independent overlay flags merged so the main combine stays within five flows. */
private data class OverlayState(
    val permissions: Boolean = false,
    val archivedTransactions: Boolean = false,
)

class AppViewModel(
    repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
    private val showPermissions = MutableStateFlow(false)
    private val showArchivedTransactions = MutableStateFlow(false)
    private val selectedTab = MutableStateFlow(MainTab.HOME)
    private val entrySheetRequest = MutableStateFlow<EntrySheetRequest?>(null)

    private val overlays = combine(
        showPermissions,
        showArchivedTransactions,
    ) { permissions, archived ->
        OverlayState(permissions = permissions, archivedTransactions = archived)
    }

    val uiState: StateFlow<AppUiState> = combine(
        preferencesRepository.preferences,
        repository.observePendingCount(),
        overlays,
        selectedTab,
        entrySheetRequest,
    ) { preferences, pendingCount, overlay, tab, sheetRequest ->
        AppUiState(
            onboardingCompleted = preferences.onboardingCompleted,
            showPermissions = preferences.onboardingCompleted && overlay.permissions,
            selectedTab = tab,
            pendingCount = pendingCount,
            entrySheetRequest = sheetRequest,
            showArchivedTransactions = preferences.onboardingCompleted && overlay.archivedTransactions,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppUiState(),
    )

    fun completeOnboarding(openPermissions: Boolean) {
        if (openPermissions) showPermissions.value = true
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun showPermissions() {
        showPermissions.value = true
    }

    fun hidePermissions() {
        showPermissions.value = false
    }

    fun showArchivedTransactions() {
        showArchivedTransactions.value = true
    }

    fun hideArchivedTransactions() {
        showArchivedTransactions.value = false
    }

    fun selectTab(tab: MainTab) {
        selectedTab.value = tab
    }

    /**
     * Opens the entry sheet. With [pendingId] it pre-fills from a captured notification;
     * with [transactionId] it edits that formal transaction in place; with neither it
     * is a blank new entry.
     */
    fun openEntrySheet(pendingId: Long? = null, transactionId: Long? = null) {
        entrySheetRequest.value = EntrySheetRequest(pendingId = pendingId, transactionId = transactionId)
    }

    fun closeEntrySheet() {
        entrySheetRequest.value = null
    }

    /** Notification taps and the ledgerlite://pending deep link arrive here. */
    fun handleExternalAction(action: ExternalAction) {
        when (action) {
            ExternalAction.OPEN_PENDING -> {
                showPermissions.value = false
                showArchivedTransactions.value = false
                selectedTab.value = MainTab.HOME
                entrySheetRequest.value = null
            }
            ExternalAction.OPEN_PERMISSIONS -> {
                if (uiState.value.onboardingCompleted == true) {
                    entrySheetRequest.value = null
                    showPermissions.value = true
                }
            }
        }
    }
}
