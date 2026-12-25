package com.ledgerlite.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ledgerlite.app.MainActivity
import com.ledgerlite.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground keep-alive for [PaymentNotificationListener].
 *
 * The system only delivers onNotificationPosted while it has a listener bound, and it
 * unbinds it as soon as our process is reclaimed. On aggressive ROMs (HyperOS / MIUI)
 * that happens within minutes in the background, which is exactly how payments were
 * lost until the user reopened the app. A started foreground service with START_STICKY
 * keeps the process alive so the binding survives; it is only ever started when the
 * user has granted notification access AND left the guard enabled, and OEMs only let
 * it come back at all when the app holds the autostart permission.
 *
 * The service does no bookkeeping itself. It only (a) keeps the process alive and
 * (b) periodically nudges the listener: a missed notification is re-scanned from the
 * shade, and an unbound listener is asked to be rebound through the public
 * NotificationListenerService.requestRebind API.
 */
class ListenerGuardService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        promoteToForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // The notification action. Persist the choice first so the guard does
                // not come back on the next launch, then leave the foreground.
                stopFromUser()
                return START_NOT_STICKY
            }
        }
        promoteToForeground()
        nudgeListener()
        scheduleTicks()
        return START_STICKY
    }

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        isRunning = false
        super.onDestroy()
    }

    private fun stopFromUser() {
        // Already promoted in onCreate; a startForegroundService caller expects it.
        promoteToForeground()
        val preferences = (application as? com.ledgerlite.app.LedgerLiteApplication)
            ?.container?.preferencesRepository
        scope.launch(Dispatchers.IO) {
            runCatching { preferences?.setListenerGuardEnabled(false) }
            withContext(Dispatchers.Main) {
                ServiceCompat.stopForeground(this@ListenerGuardService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun scheduleTicks() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive) {
                delay(RESCAN_INTERVAL_MS)
                nudgeListener()
            }
        }
    }

    /** Cheap: both calls no-op while the listener is already bound and healthy. */
    private fun nudgeListener() {
        PaymentNotificationListener.requestCatchUp(notify = true)
        if (!PaymentNotificationListener.isConnected && isListenerEnabled()) {
            PaymentNotificationListener.requestRebind(this)
        }
    }

    private fun isListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun promoteToForeground() {
        val notification = LedgerNotifications.buildGuardNotification(this)
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> startForeground(
                LedgerNotifications.GUARD_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
            // The manifest declares specialUse, which these releases do not know; they
            // fall back to the declared (to them unknown, hence ignored) type.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> startForeground(
                LedgerNotifications.GUARD_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST,
            )
            else -> startForeground(LedgerNotifications.GUARD_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val ACTION_STOP = "com.ledgerlite.app.action.STOP_LISTENER_GUARD"
        const val ACTION_START = "com.ledgerlite.app.action.START_LISTENER_GUARD"
        const val RESCAN_INTERVAL_MS = 10 * 60 * 1000L

        /** True between onCreate and onDestroy; read from UI code on the main thread. */
        @Volatile
        var isRunning: Boolean = false
            private set

        /**
         * Asks for the foreground guard. Android 12+ refuses to start a foreground
         * service from the background unless the app is in an allowed state (visible
         * activity, boot / package-replaced broadcast, ...). Callers such as a
         * system-bound listener are legitimately in the background, so a refusal is
         * expected and harmless: the listener still works while it stays bound.
         */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ListenerGuardService::class.java).setAction(ACTION_START),
                )
            } catch (_: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException extends IllegalStateException.
            } catch (_: SecurityException) {
                // Missing FOREGROUND_SERVICE permission; never expected.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ListenerGuardService::class.java))
        }

        fun stopIntent(context: Context): PendingIntent = PendingIntent.getForegroundService(
            context,
            REQUEST_STOP,
            Intent(context, ListenerGuardService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private const val REQUEST_STOP = 2003
    }
}
