package com.ledgerlite.app

import android.app.Application
import androidx.room.Room
import com.ledgerlite.app.data.db.AppDatabase
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.data.repository.PermissionRepository
import com.ledgerlite.app.data.repository.PreferencesRepository
import com.ledgerlite.app.data.repository.StatsRepository
import com.ledgerlite.app.service.ListenerGuardController
import com.ledgerlite.app.service.NotificationDiagnosticsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(application: Application) {
    val database: AppDatabase = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        AppDatabase.NAME,
    )
        // Explicit migrations only: an upgrade must never cost the user their ledger.
        .addMigrations(*AppDatabase.ALL_MIGRATIONS)
        .build()

    val ledgerRepository = LedgerRepository(database)
    val statsRepository = StatsRepository(database.statsDao())
    val preferencesRepository = PreferencesRepository(application)
    val permissionRepository = PermissionRepository(application)
    val notificationDiagnostics = NotificationDiagnosticsStore(application)

    // Process-wide, never cancelled: outlives any Activity/ViewModel that asks the
    // guard to start.
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val listenerGuard = ListenerGuardController(
        context = application,
        permissionRepository = permissionRepository,
        preferencesRepository = preferencesRepository,
        scope = applicationScope,
    )
}
