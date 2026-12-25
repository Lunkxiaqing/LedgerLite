package com.ledgerlite.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ledgerlite.app.LedgerLiteApplication
import kotlinx.coroutines.runBlocking

/**
 * Boot and app-update hook. Nothing is polled or scheduled here beyond the foreground
 * guard: we (1) check the system's enabled-listener list, (2) bring the guard up so the
 * listener is bound again right away, and (3) ask the system to rebind it. A missing
 * listener gets one ordinary notification guiding the user back to settings.
 *
 * Both broadcasts are only delivered to apps that hold the OEM autostart permission
 * on HyperOS / MIUI, which is why the whole flow is documented around that permission.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val container = (context.applicationContext as? LedgerLiteApplication)?.container ?: return
        if (!container.permissionRepository.isListenerEnabled()) {
            // An update puts the user back in the app anyway; only a boot deserves a reminder.
            if (action == Intent.ACTION_BOOT_COMPLETED) LedgerNotifications.showPermissionReminder(context)
            return
        }
        LedgerNotifications.cancelPermissionReminder(context)

        // Stay inside this receiver's window: once onReceive returns the process is
        // idle again and may be reclaimed before a deferred start gets a chance.
        runBlocking { container.listenerGuard.ensureStarted() }
        PaymentNotificationListener.requestRebind(context)
    }
}
