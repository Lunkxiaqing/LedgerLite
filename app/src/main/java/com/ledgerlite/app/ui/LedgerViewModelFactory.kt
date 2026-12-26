package com.ledgerlite.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.ledgerlite.app.AppContainer
import com.ledgerlite.app.ui.categories.CategoriesViewModel
import com.ledgerlite.app.ui.home.HomeViewModel
import com.ledgerlite.app.ui.ledger.EntrySheetViewModel
import com.ledgerlite.app.ui.permissions.PermissionsViewModel
import com.ledgerlite.app.ui.stats.ArchivedTransactionsViewModel
import com.ledgerlite.app.ui.stats.StatsViewModel

/**
 * Manual DI keeps the dependency graph small and explicit. Repositories are the only
 * owners of DAO/DataStore access; ViewModels hold all business state.
 */
class LedgerViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val viewModel: ViewModel = when {
            modelClass.isAssignableFrom(AppViewModel::class.java) -> AppViewModel(
                repository = container.ledgerRepository,
                preferencesRepository = container.preferencesRepository,
            )
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
                repository = container.ledgerRepository,
            )
            modelClass.isAssignableFrom(EntrySheetViewModel::class.java) -> EntrySheetViewModel(
                repository = container.ledgerRepository,
                preferencesRepository = container.preferencesRepository,
            )
            modelClass.isAssignableFrom(StatsViewModel::class.java) -> StatsViewModel(
                statsRepository = container.statsRepository,
                repository = container.ledgerRepository,
            )
            modelClass.isAssignableFrom(ArchivedTransactionsViewModel::class.java) ->
                ArchivedTransactionsViewModel(
                    repository = container.ledgerRepository,
                )
            modelClass.isAssignableFrom(CategoriesViewModel::class.java) -> CategoriesViewModel(
                repository = container.ledgerRepository,
            )
            modelClass.isAssignableFrom(PermissionsViewModel::class.java) -> PermissionsViewModel(
                permissionRepository = container.permissionRepository,
                diagnosticsStore = container.notificationDiagnostics,
                preferencesRepository = container.preferencesRepository,
                listenerGuard = container.listenerGuard,
            )
            else -> error("Unknown ViewModel class: ${modelClass.name}")
        }
        return viewModel as T
    }
}
