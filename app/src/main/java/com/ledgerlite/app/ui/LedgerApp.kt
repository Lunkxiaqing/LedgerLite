package com.ledgerlite.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ledgerlite.app.service.LedgerNotifications
import com.ledgerlite.app.ui.categories.CategoriesRoute
import com.ledgerlite.app.ui.categories.CategoriesViewModel
import com.ledgerlite.app.ui.home.HomeRoute
import com.ledgerlite.app.ui.home.HomeViewModel
import com.ledgerlite.app.ui.ledger.EntryEvent
import com.ledgerlite.app.ui.ledger.EntrySheet
import com.ledgerlite.app.ui.ledger.EntrySheetViewModel
import com.ledgerlite.app.ui.permissions.OnboardingScreen
import com.ledgerlite.app.ui.permissions.PermissionsRoute
import com.ledgerlite.app.ui.permissions.PermissionsViewModel
import com.ledgerlite.app.ui.stats.ArchivedTransactionsRoute
import com.ledgerlite.app.ui.stats.ArchivedTransactionsViewModel
import com.ledgerlite.app.ui.stats.StatsRoute
import com.ledgerlite.app.ui.stats.StatsViewModel
import kotlinx.coroutines.launch

@Composable
fun LedgerLiteRoot(
    factory: LedgerViewModelFactory,
    appViewModel: AppViewModel,
) {
    val appState by appViewModel.uiState.collectAsStateWithLifecycle()
    val permissionsViewModel: PermissionsViewModel = viewModel(factory = factory)
    val permissionsState by permissionsViewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // System settings pages are outside the process. Re-read the real enabled-listener
    // list whenever the Activity resumes; never assume the user completed the switch.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionsViewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) { permissionsViewModel.refresh() }

    val onboardingCompleted = appState.onboardingCompleted
    when {
        onboardingCompleted == null -> StartupScreen()
        !onboardingCompleted -> OnboardingScreen(
            onContinueToPermissions = { appViewModel.completeOnboarding(openPermissions = true) },
            onContinueWithoutListening = { appViewModel.completeOnboarding(openPermissions = false) },
        )
        appState.showPermissions -> {
            BackHandler { appViewModel.hidePermissions() }
            PermissionsRoute(
                viewModel = permissionsViewModel,
                onBack = appViewModel::hidePermissions,
            )
        }
        else -> {
            MainShell(
                appViewModel = appViewModel,
                appState = appState,
                permissions = permissionsState.snapshot,
                permissionsViewModel = permissionsViewModel,
                factory = factory,
            )
        }
    }
}

@Composable
private fun StartupScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
    }
}

@Composable
private fun MainShell(
    appViewModel: AppViewModel,
    appState: AppUiState,
    permissions: com.ledgerlite.app.data.repository.PermissionSnapshot,
    permissionsViewModel: PermissionsViewModel,
    factory: LedgerViewModelFactory,
) {
    val homeViewModel: HomeViewModel = viewModel(factory = factory)
    val entryViewModel: EntrySheetViewModel = viewModel(factory = factory)
    val statsViewModel: StatsViewModel = viewModel(factory = factory)
    val archivedViewModel: ArchivedTransactionsViewModel = viewModel(factory = factory)
    val categoriesViewModel: CategoriesViewModel = viewModel(factory = factory)
    val entryState by entryViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(appViewModel) {
        entryViewModel.events.collect { event ->
            when (event) {
                is EntryEvent.Saved -> {
                    appViewModel.closeEntrySheet()
                    event.pendingId?.let { LedgerNotifications.cancelPendingAlert(context, it) }
                    showMessage(event.message)
                }
                is EntryEvent.Message -> showMessage(event.message)
            }
        }
    }
    val sheetRequest = appState.entrySheetRequest
    LaunchedEffect(sheetRequest) {
        if (sheetRequest != null) entryViewModel.open(sheetRequest) else entryViewModel.close()
    }

    if (appState.selectedTab != MainTab.HOME) {
        BackHandler { appViewModel.selectTab(MainTab.HOME) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                LedgerBottomBar(
                    selectedTab = appState.selectedTab,
                    pendingCount = appState.pendingCount,
                    onSelectTab = { tab ->
                        appViewModel.hideArchivedTransactions()
                        appViewModel.selectTab(tab)
                    },
                )
            },
            floatingActionButton = {
                when {
                    // The archived page belongs to 统计, which has no FAB of its own.
                    appState.showArchivedTransactions -> Unit
                    appState.selectedTab == MainTab.HOME -> LedgerFab(
                        label = "记一笔",
                        onClick = { appViewModel.openEntrySheet() },
                    )
                    appState.selectedTab == MainTab.CATEGORIES -> LedgerFab(
                        label = "新建分区",
                        onClick = { categoriesViewModel.openNewCategoryDialog() },
                    )
                    appState.selectedTab == MainTab.STATS -> Unit
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                if (appState.showArchivedTransactions) {
                    ArchivedTransactionsRoute(
                        viewModel = archivedViewModel,
                        onBack = appViewModel::hideArchivedTransactions,
                        onMessage = showMessage,
                    )
                } else {
                    when (appState.selectedTab) {
                        MainTab.HOME -> HomeRoute(
                            viewModel = homeViewModel,
                            permissions = permissions,
                            onOpenPermissions = appViewModel::showPermissions,
                            onAddEntry = { appViewModel.openEntrySheet() },
                            onOpenPending = { pending -> appViewModel.openEntrySheet(pendingId = pending.id) },
                            onEditTransaction = { id -> appViewModel.openEntrySheet(transactionId = id) },
                            onMessage = showMessage,
                        )
                        MainTab.STATS -> StatsRoute(
                            viewModel = statsViewModel,
                            onOpenArchived = appViewModel::showArchivedTransactions,
                        )
                        MainTab.CATEGORIES -> CategoriesRoute(
                            viewModel = categoriesViewModel,
                            onMessage = showMessage,
                        )
                    }
                }
            }
        }

        if (sheetRequest != null) {
            EntrySheet(
                state = entryState,
                onDismiss = appViewModel::closeEntrySheet,
                onSelectCategory = entryViewModel::selectCategory,
                onSelectItem = entryViewModel::selectItem,
                onNoteChange = entryViewModel::onNoteChange,
                onKey = entryViewModel::onKey,
                onBackspace = entryViewModel::onBackspace,
                onPositive = entryViewModel::choosePositive,
                onNegative = entryViewModel::chooseNegative,
                onDone = entryViewModel::save,
                onOpenNewCategory = entryViewModel::openNewCategoryDialog,
                onOpenNewItem = entryViewModel::openNewItemDialog,
                onDialogInput = entryViewModel::updateDialogInput,
                onDialogConfirm = entryViewModel::confirmNameDialog,
                onDialogDismiss = entryViewModel::dismissNameDialog,
                onRestoreArchivedCategory = entryViewModel::restoreArchivedCategory,
                onCreateNewCategory = entryViewModel::createNewCategoryAnyway,
                onDismissRestorePrompt = entryViewModel::dismissRestorePrompt,
            )
        }
    }
}

@Composable
private fun LedgerBottomBar(
    selectedTab: MainTab,
    pendingCount: Int,
    onSelectTab: (MainTab) -> Unit,
) {
    NavigationBar {
        NavigationBarItem(
            selected = selectedTab == MainTab.HOME,
            onClick = { onSelectTab(MainTab.HOME) },
            icon = {
                if (pendingCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge {
                                Text(if (pendingCount > 99) "99+" else pendingCount.toString())
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null)
                    }
                } else {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null)
                }
            },
            label = { Text(MainTab.HOME.label) },
            alwaysShowLabel = true,
        )
        NavigationBarItem(
            selected = selectedTab == MainTab.STATS,
            onClick = { onSelectTab(MainTab.STATS) },
            icon = { Icon(Icons.Rounded.BarChart, contentDescription = null) },
            label = { Text(MainTab.STATS.label) },
            alwaysShowLabel = true,
        )
        NavigationBarItem(
            selected = selectedTab == MainTab.CATEGORIES,
            onClick = { onSelectTab(MainTab.CATEGORIES) },
            icon = { Icon(Icons.Rounded.Category, contentDescription = null) },
            label = { Text(MainTab.CATEGORIES.label) },
            alwaysShowLabel = true,
        )
    }
}

@Composable
private fun LedgerFab(label: String, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}
