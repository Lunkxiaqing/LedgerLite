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
        // When the system starts this process to bind the listener, the guard may be
        // refused (background start); it is retried from the Activity and on boot.
        container.listenerGuard.startIfEnabled()
    }
}
