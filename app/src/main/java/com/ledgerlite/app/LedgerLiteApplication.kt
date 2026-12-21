package com.ledgerlite.app

import android.app.Application
import com.ledgerlite.app.service.LedgerNotifications

class LedgerLiteApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        LedgerNotifications.ensureChannels(this)
    }
}
