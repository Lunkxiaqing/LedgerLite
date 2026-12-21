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
)

class AppViewModel(
    repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
    private val showPermissions = MutableStateFlow(false)
    private val selectedTab = MutableStateFlow(MainTab.HOME)
    private val entrySheetRequest = MutableStateFlow<EntrySheetRequest?>(null)

    val uiState: StateFlow<AppUiState> = combine(
        preferencesRepository.preferences,
        repository.observePendingCount(),
        showPermissions,
        selectedTab,
        entrySheetRequest,
    ) { preferences, pendingCount, permissionScreen, tab, sheetRequest ->
        AppUiState(
            onboardingCompleted = preferences.onboardingCompleted,
            showPermissions = preferences.onboardingCompleted && permissionScreen,
            selectedTab = tab,
            pendingCount = pendingCount,
            entrySheetRequest = sheetRequest,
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

    fun selectTab(tab: MainTab) {
        selectedTab.value = tab
    }

    fun openEntrySheet(pendingId: Long? = null) {
        entrySheetRequest.value = EntrySheetRequest(pendingId = pendingId)
    }

    fun closeEntrySheet() {
        entrySheetRequest.value = null
    }

    /** Notification taps and the ledgerlite://pending deep link arrive here. */
    fun handleExternalAction(action: ExternalAction) {
        when (action) {
            ExternalAction.OPEN_PENDING -> {
                showPermissions.value = false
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
