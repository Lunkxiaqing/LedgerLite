package com.ledgerlite.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.ledgerlite.app.LedgerLiteApplication
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Independent notification data entry point.
 *
 * It only persists a PENDING row in the queue (via LedgerRepository.enqueueNotification).
 * It never inserts a formal transaction and never opens a dialog/Activity. Every package
 * other than WeChat/Alipay is dropped before any DB or diagnostic write.
 *
 * Group summaries are NOT skipped: WeChat Pay can surface its visible payment text in a
 * grouped notification, and dropping it caused real payments to be missed. The keyword
 * + source filter still decides; a summary without payment wording is ignored. Duplicate
 * child/summary deliveries are suppressed while PENDING (same key, plus same source and
 * amount in a short window inside LedgerRepository).
 *
 * For privacy, notification text is only written to the opt-in local diagnostics file;
 * it is never logged to logcat or uploaded.
 */
class PaymentNotificationListener : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun diagnostics(): NotificationDiagnosticsStore? =
        (application as? LedgerLiteApplication)?.container?.notificationDiagnostics

    override fun onListenerConnected() {
        super.onListenerConnected()
        val store = diagnostics() ?: return
        store.noteListenerConnected()
        serviceScope.launch {
            runCatching { store.record("event=LISTENER_CONNECTED package=${packageName}") }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        val store = diagnostics() ?: return
        store.noteListenerDisconnected()
        serviceScope.launch {
            runCatching { store.record("event=LISTENER_DISCONNECTED package=${packageName}") }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return
        if (packageName !in PaymentNotificationFilter.SOURCE_PACKAGES) return
        try {
            val notification = sbn.notification ?: return
            val observation = NotificationContent.fromNotification(notification)
            if (!PaymentNotificationFilter.shouldProcess(
                    packageName,
                    observation.text.title,
                    observation.text.content,
                )
            ) {
                recordDiagnostic(sbn, observation, "IGNORED_NO_KEYWORD_OR_EMPTY")
                return
            }
            serviceScope.launch {
                val app = application as? LedgerLiteApplication ?: return@launch
                val diagnostics = app.container.notificationDiagnostics
                val repository = app.container.ledgerRepository
                val pendingId = try {
                    repository.enqueueNotification(
                        packageName = packageName,
                        title = observation.text.title,
                        content = observation.text.content,
                        notificationKey = sbn.key ?: "",
                        postTime = sbn.postTime,
                    )
                } catch (error: Throwable) {
                    Log.w(TAG, "Could not enqueue notification ($packageName)", error)
                    runCatching {
                        diagnostics.record(
                            diagnosticBody(
                                sbn,
                                observation,
                                "ENQUEUE_ERROR class=${error.javaClass.simpleName}",
                            ),
                        )
                    }
                    return@launch
                }
                runCatching {
                    diagnostics.record(
                        diagnosticBody(
                            sbn,
                            observation,
                            if (pendingId != null) "QUEUED" else "DUPLICATE_PENDING",
                        ),
                    )
                }
                if (pendingId != null) {
                    // Only a newly inserted queue row produces a local "pending" notification.
                    // No formal ledger row exists at this point.
                    LedgerNotifications.showPendingAlert(
                        context = applicationContext,
                        pendingId = pendingId,
                        parsedAmountCents = repository.getPending(pendingId)?.parsedAmountCents,
                        sourcePackage = packageName,
                    )
                }
            }
        } catch (error: Throwable) {
            // Never crash the system-bound listener because of one malformed notification.
            Log.w(TAG, "Skipped notification ($packageName)", error)
            recordRawError(packageName, error)
        }
    }

    private fun recordDiagnostic(
        sbn: StatusBarNotification,
        observation: NotificationObservation,
        decision: String,
    ) {
        val store = diagnostics() ?: return
        serviceScope.launch {
            runCatching { store.record(diagnosticBody(sbn, observation, decision)) }
        }
    }

    private fun recordRawError(packageName: String, error: Throwable) {
        val store = diagnostics() ?: return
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
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LedgerLiteListener"
    }
}
