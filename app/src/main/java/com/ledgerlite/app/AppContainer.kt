package com.ledgerlite.app

import android.app.Application
import androidx.room.Room
import com.ledgerlite.app.data.db.AppDatabase
import com.ledgerlite.app.data.repository.LedgerRepository
import com.ledgerlite.app.data.repository.PermissionRepository
import com.ledgerlite.app.data.repository.PreferencesRepository
import com.ledgerlite.app.data.repository.StatsRepository
import com.ledgerlite.app.service.NotificationDiagnosticsStore

class AppContainer(application: Application) {
    val database: AppDatabase = Room.databaseBuilder(
        application,
        AppDatabase::class.java,
        AppDatabase.NAME,
    ).build()

    val ledgerRepository = LedgerRepository(database)
    val statsRepository = StatsRepository(database.statsDao())
    val preferencesRepository = PreferencesRepository(application)
    val permissionRepository = PermissionRepository(application)
    val notificationDiagnostics = NotificationDiagnosticsStore(application)
}
