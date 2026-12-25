package com.ledgerlite.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ledgerlite.app.MainActivity
import com.ledgerlite.app.R
import com.ledgerlite.app.domain.parser.MoneyParser
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter

/**
 * Local-only notification helpers. The pending / permission alerts are ordinary
 * notifications (no popup window) and never insert or confirm a transaction. The
 * guard notification is the mandatory visible part of ListenerGuardService.
 */
object LedgerNotifications {
    const val CHANNEL_PENDING = "pending_queue_alerts"
    const val CHANNEL_PERMISSION = "listener_permission_reminder"
    const val CHANNEL_GUARD = "listener_guard_status"
    const val ACTION_OPEN_PENDING = "com.ledgerlite.app.action.OPEN_PENDING"
    const val ACTION_OPEN_PERMISSIONS = "com.ledgerlite.app.action.OPEN_PERMISSIONS"
    private const val PENDING_NOTIFICATION_BASE = 20_000
    private const val PERMISSION_NOTIFICATION_ID = 10_001
    const val GUARD_NOTIFICATION_ID = 10_002

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val pendingChannel = NotificationChannel(
            CHANNEL_PENDING,
            context.getString(R.string.pending_alert_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.pending_alert_channel_description)
            setShowBadge(true)
        }
        val permissionChannel = NotificationChannel(
            CHANNEL_PERMISSION,
            context.getString(R.string.permission_reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.permission_reminder_channel_description)
        }
        // Silent and low priority: it is a status indicator, not something to alert about.
        val guardChannel = NotificationChannel(
            CHANNEL_GUARD,
            context.getString(R.string.guard_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.guard_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannels(listOf(pendingChannel, permissionChannel, guardChannel))
    }

    /** The persistent, silent notification that keeps ListenerGuardService in the foreground. */
    fun buildGuardNotification(context: Context): android.app.Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            2004,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_GUARD)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setContentTitle(context.getString(R.string.guard_notification_title))
            .setContentText(context.getString(R.string.guard_notification_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.guard_notification_text)))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(contentIntent)
            .addAction(
                0,
                context.getString(R.string.guard_notification_action_stop),
                ListenerGuardService.stopIntent(context),
            )
            // Without this Android 12+ defers the notification by ~10 seconds.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun showPendingAlert(
        context: Context,
        pendingId: Long,
        parsedAmountCents: Long?,
        sourcePackage: String,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val source = PaymentNotificationFilter.sourceName(sourcePackage)
        val amountLabel = parsedAmountCents?.let { MoneyParser.formatCents(it) } ?: "金额待填写"
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_PENDING
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PENDING)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setContentTitle("有新的待记账条目")
            .setContentText("$source · $amountLabel，点按核对并入账")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        val id = PENDING_NOTIFICATION_BASE + (pendingId % 100_000).toInt()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS might have been revoked between the check and notify.
            // The in-app queue card remains the source of truth.
        }
    }

    fun showPermissionReminder(context: Context) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_PERMISSIONS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_PERMISSION)
            .setSmallIcon(R.drawable.ic_stat_ledger)
            .setContentTitle("LedgerLite 的通知使用权已关闭")
            .setContentText("自动记账已暂停。点按查看开启步骤；手动记账不受影响。")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(PERMISSION_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Nothing else can be done without the user's notification permission.
        }
    }

    fun cancelPermissionReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(PERMISSION_NOTIFICATION_ID)
    }

    fun cancelPendingAlert(context: Context, pendingId: Long) {
        val id = PENDING_NOTIFICATION_BASE + (pendingId % 100_000).toInt()
        NotificationManagerCompat.from(context).cancel(id)
    }
}
