package com.ledgerlite.app.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.ledgerlite.app.LedgerLiteApplication
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Independent notification data entry point.
 *
 * It only persists a PENDING row in the queue (via LedgerRepository.enqueueNotification).
 * It never inserts a formal transaction and never opens a dialog/Activity. Every package
 * other than WeChat/Alipay is dropped before any DB or diagnostic write.
 *
 * Deliveries arrive through two paths:
 *  - onNotificationPosted: real time, but only while the system keeps this service bound;
 *  - catchUp(): the system binds/unbinds us without telling us why, so whenever we
 *    (re)connect, the app returns to the foreground, or the guard service nudges us, we
 *    re-read the notifications that are still in the shade. That recovers a payment
 *    posted while the listener was unbound and the shade was not yet cleared.
 *    Catch-up never re-queues a notification that was already handled in any state.
 *
 * Group summaries are NOT skipped: WeChat Pay can surface its visible payment text in a
 * grouped notification, and dropping it caused real payments to be missed. The keyword
 * + source filter still decides; a summary without payment wording is ignored. Duplicate
 * child/summary deliveries are suppressed while PENDING (same key, plus same source and
 * amount in a short window inside LedgerRepository).
 *
 * For privacy, notification text is only written to the opt-in local diagnostics file;
 * it is never logged to logcat or uploaded. Catch-up reads the active list only to
 * filter it down to WeChat/Alipay by package name on the spot.
 */
class PaymentNotificationListener : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var catchUpJob: Job? = null

    /** Set from onListenerConnected / onListenerDisconnected; read from any thread. */
    @Volatile
    private var connected = false

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        diagnostics()?.noteListenerConnected()
        record("event=LISTENER_CONNECTED package=$packageName")
        // The process is alive right now because the system bound us. Keep it that way
        // so this binding outlives the next background sweep.
        (application as? LedgerLiteApplication)?.container?.listenerGuard?.startIfEnabled()
        requestCatchUp(notify = true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        connected = false
        diagnostics()?.noteListenerDisconnected()
        record("event=LISTENER_DISCONNECTED package=$packageName")
        // The system does not always rebind on its own. Ask once more, shortly after,
        // in case the unbind was caused by a transient rebinding race.
        serviceScope.launch {
            delay(REBIND_DELAY_MS)
            if (!connected && listenerStillEnabled()) {
                record("event=REBIND_REQUESTED package=$packageName")
                requestRebind(this@PaymentNotificationListener)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName !in PaymentNotificationFilter.SOURCE_PACKAGES) return
        launchSafely { handle(sbn, catchUp = false, notify = true) }
    }

    /**
     * Re-scans notifications that are still in the shade. Calls are coalesced: while a
     * scan is running, further requests are dropped (the running scan already covers them
     * through its own snapshot plus the live path).
     *
     * @param notify false when the user is looking at the app; the queue card is enough.
     */
    @Synchronized
    fun catchUp(notify: Boolean) {
        if (!connected) return
        if (catchUpJob?.isActive == true) return
        catchUpJob = launchSafely {
            val active = runCatching { activeNotifications }.getOrNull() ?: return@launchSafely
            // Oldest first so a child is queued before its group summary sibling and
            // the sibling suppression in the repository sees the first row in place.
            val candidates = active
                .filter { it.packageName in PaymentNotificationFilter.SOURCE_PACKAGES }
                .sortedBy { it.postTime }
            var queued = 0
            for (sbn in candidates) {
                if (handle(sbn, catchUp = true, notify = notify)) queued++
            }
            if (queued > 0) {
                record("event=CATCH_UP scanned=${candidates.size} queued=$queued notify=$notify")
            }
        }
    }

    /**
     * The system keeps this service bound for the whole life of the process: one
     * malformed notification or a transient database error must never take it down.
     */
    private fun launchSafely(block: suspend () -> Unit): Job = serviceScope.launch {
        try {
            block()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            Log.w(TAG, "Listener task failed", error)
        }
    }

    /** Returns true when this delivery produced a new queue row. */
    private suspend fun handle(sbn: StatusBarNotification, catchUp: Boolean, notify: Boolean): Boolean {
        val packageName = sbn.packageName ?: return false
        if (packageName !in PaymentNotificationFilter.SOURCE_PACKAGES) return false
        val app = application as? LedgerLiteApplication ?: return false
        val diagnostics = app.container.notificationDiagnostics
        val observation = try {
            NotificationContent.fromNotification(sbn.notification ?: return false)
        } catch (error: Throwable) {
            // Never crash the system-bound listener because of one malformed notification.
            Log.w(TAG, "Skipped notification ($packageName)", error)
            recordRawError(packageName, diagnostics, error)
            return false
        }
        if (!PaymentNotificationFilter.shouldProcess(
                packageName,
                observation.text.title,
                observation.text.content,
            )
        ) {
            if (diagnostics.isEnabled()) {
                runCatching { diagnostics.record(diagnosticBody(sbn, observation, "IGNORED_NO_KEYWORD_OR_EMPTY")) }
            }
            return false
        }
        val repository = app.container.ledgerRepository
        val pendingId = try {
            repository.enqueueNotification(
                packageName = packageName,
                title = observation.text.title,
                content = observation.text.content,
                notificationKey = sbn.key ?: "",
                postTime = sbn.postTime,
                catchUp = catchUp,
            )
        } catch (error: Throwable) {
            Log.w(TAG, "Could not enqueue notification ($packageName)", error)
            recordRawError(packageName, diagnostics, error)
            return false
        }
        if (diagnostics.isEnabled()) {
            val decision = when {
                pendingId != null -> if (catchUp) "QUEUED_BY_CATCH_UP" else "QUEUED"
                // A catch-up duplicate means the notification was handled before; a live
                // duplicate means its earlier delivery is still waiting in the queue.
                catchUp -> "CATCH_UP_ALREADY_HANDLED"
                else -> "DUPLICATE_PENDING"
            }
            runCatching { diagnostics.record(diagnosticBody(sbn, observation, decision)) }
        }
        if (pendingId != null && notify) {
            // Only a newly inserted queue row produces a local "pending" notification.
            // No formal ledger row exists at this point.
            LedgerNotifications.showPendingAlert(
                context = applicationContext,
                pendingId = pendingId,
                parsedAmountCents = repository.getPending(pendingId)?.parsedAmountCents,
                sourcePackage = packageName,
            )
        }
        return pendingId != null
    }

    private fun listenerStillEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun diagnostics(): NotificationDiagnosticsStore? =
        (application as? LedgerLiteApplication)?.container?.notificationDiagnostics

    private fun record(body: String) {
        val store = diagnostics() ?: return
        serviceScope.launch {
            runCatching { store.record(body) }
        }
    }

    private fun recordRawError(
        packageName: String,
        store: NotificationDiagnosticsStore,
        error: Throwable,
    ) {
        serviceScope.launch {
            runCatching {
                store.record(
                    "event=ERROR package=$packageName class=${error.javaClass.simpleName} " +
                        "message=${NotificationDiagnosticsFormat.oneLine(error.message.orEmpty(), 200)}",
                )
            }
        }
    }

    private fun diagnosticBody(
        sbn: StatusBarNotification,
        observation: NotificationObservation,
        decision: String,
    ): String = buildString {
        appendLine(
            "event=POSTED package=${sbn.packageName} decision=$decision postTime=${sbn.postTime}",
        )
        appendLine("fieldSources=${observation.text.usedSources.joinToString(",").take(1_000)}")
        appendLine("title=${NotificationDiagnosticsFormat.oneLine(observation.text.title, 240)}")
        appendLine("content=${NotificationDiagnosticsFormat.oneLine(observation.text.content, 1_200)}")
        appendLine("extrasKeys=${observation.extrasKeys.joinToString(",").take(1_000)}")
        appendLine("template=${observation.template.take(200)}")
        appendLine("channelId=${observation.channelId.take(120)} category=${observation.category.take(80)}")
        appendLine(
            "flags=0x${observation.flags.toString(16)} groupSummary=${observation.isGroupSummary} " +
                "ongoing=${observation.isOngoing} groupKeyPresent=${observation.hasGroupKey}",
        )
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        connected = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LedgerLiteListener"
        private const val REBIND_DELAY_MS = 3_000L

        @Volatile
        private var instance: PaymentNotificationListener? = null

        /** True while the system holds a binding to our listener. */
        val isConnected: Boolean
            get() = instance?.connected == true

        /** Safe from any thread and from any process state; no-ops while unbound. */
        fun requestCatchUp(notify: Boolean) {
            instance?.catchUp(notify)
        }

        /**
         * Public API (API 24+): asks NotificationManagerService to rebind an enabled
         * listener, restarting it if needed. No hidden API, no permission bypass: the
         * system ignores it unless the user has granted notification access.
         */
        fun requestRebind(context: Context) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, PaymentNotificationListener::class.java),
                )
            }.onFailure { error ->
                Log.w(TAG, "requestRebind failed", error)
            }
        }
    }
}
