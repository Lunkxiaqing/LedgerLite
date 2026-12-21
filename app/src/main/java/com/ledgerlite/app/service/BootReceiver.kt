package com.ledgerlite.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

/**
 * No foreground service and no keep-alive. After boot we only check the system's
 * enabled-listener list; a missing listener gets one ordinary notification guiding
 * the user back to settings. Android itself rebinds an enabled listener.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        if (enabled) {
            LedgerNotifications.cancelPermissionReminder(context)
        } else {
            LedgerNotifications.showPermissionReminder(context)
        }
    }
}
