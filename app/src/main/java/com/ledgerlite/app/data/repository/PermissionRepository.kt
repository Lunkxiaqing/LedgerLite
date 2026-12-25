package com.ledgerlite.app.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat

data class PermissionSnapshot(
    val listenerEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val postNotificationsGranted: Boolean = true,
    val overlayAllowed: Boolean = false,
)

/**
 * Read-only system permission checks. There is no hidden API call and no attempt to
 * grant the notification listener from inside the app: only the user can flip that
 * switch on the system settings page.
 */
class PermissionRepository(private val context: Context) {
    /** Cheaper check for the keep-alive path, which runs on every process start. */
    fun isListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun snapshot(): PermissionSnapshot {
        val enabledListeners = NotificationManagerCompat.getEnabledListenerPackages(context)
        val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val postGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return PermissionSnapshot(
            listenerEnabled = enabledListeners.contains(context.packageName),
            notificationsEnabled = notificationsEnabled,
            postNotificationsGranted = postGranted,
            overlayAllowed = Settings.canDrawOverlays(context),
        )
    }
}
