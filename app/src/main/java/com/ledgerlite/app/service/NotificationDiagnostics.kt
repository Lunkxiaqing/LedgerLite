package com.ledgerlite.app.service

import android.content.Context
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Small, opt-in, local-only diagnostic ring buffer.
 *
 * It is disabled by default. When the user explicitly turns it on, the listener writes
 * at most 24 recent WeChat/Alipay notification observations (text + metadata + decision)
 * to app-private storage. Nothing is uploaded and no other app's notification content
 * is recorded. The user can view / copy / clear it from 权限与隐私 → 通知诊断.
 */
object NotificationDiagnosticsFormat {
    const val SEPARATOR = "\n<<<LEDGERLITE_RECORD>>>\n"
    const val MAX_RECORDS = 24
    const val MAX_RECORD_CHARS = 6_000

    private val timestampFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    fun formatRecord(body: String, timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val header = Instant.ofEpochMilli(timestamp).atZone(zone).format(timestampFormatter)
        return "[$header]\n${body.trim().take(MAX_RECORD_CHARS)}"
    }

    fun append(existing: String, block: String, maxRecords: Int = MAX_RECORDS): String {
        val clean = block.trim().take(MAX_RECORD_CHARS)
        if (clean.isEmpty()) return existing
        val records = if (existing.isBlank()) {
            emptyList()
        } else {
            existing.split(SEPARATOR).filter { it.isNotBlank() }
        }
        return (records + clean).takeLast(maxRecords).joinToString(SEPARATOR)
    }

    fun recordCount(text: String): Int =
        if (text.isBlank()) 0 else text.split(SEPARATOR).count { it.isNotBlank() }

    /** Make notification text safe to place in a single diagnostic line. */
    fun oneLine(value: String, limit: Int = 400): String =
        value.replace("\r", " ")
            .replace("\n", "\\n")
            .replace("\t", " ")
            .take(limit)
}

data class DiagnosticsSnapshot(
    val enabled: Boolean = false,
    val listenerConnected: Boolean = false,
    val lastConnectedAt: Long? = null,
    val lastDisconnectedAt: Long? = null,
    val recordCount: Int = 0,
)

class NotificationDiagnosticsStore(context: Context) {
    private val filesDir = context.applicationContext.filesDir
    private val dataFile = File(filesDir, "notification_diagnostics.txt")
    private val enabledFlag = File(filesDir, "notification_diagnostics.enabled")
    private val lock = Any()

    @Volatile
    private var enabled: Boolean = enabledFlag.exists()

    @Volatile
    var listenerConnected: Boolean = false
        private set

    @Volatile
    var lastConnectedAt: Long? = null
        private set

    @Volatile
    var lastDisconnectedAt: Long? = null
        private set

    fun isEnabled(): Boolean = enabled

    /** Must be called on a background dispatcher; file IO is synchronous and small. */
    fun setEnabled(value: Boolean) {
        synchronized(lock) {
            enabled = value
            if (value) {
                enabledFlag.writeText("1", Charsets.UTF_8)
            } else if (enabledFlag.exists()) {
                enabledFlag.delete()
            }
        }
    }

    fun noteListenerConnected(now: Long = System.currentTimeMillis()) {
        listenerConnected = true
        lastConnectedAt = now
    }

    fun noteListenerDisconnected(now: Long = System.currentTimeMillis()) {
        listenerConnected = false
        lastDisconnectedAt = now
    }

    suspend fun record(body: String, now: Long = System.currentTimeMillis()) {
        if (!enabled) return
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (!enabled) return@synchronized
                val existing = if (dataFile.exists()) dataFile.readText(Charsets.UTF_8) else ""
                val block = NotificationDiagnosticsFormat.formatRecord(body, now)
                dataFile.writeText(
                    NotificationDiagnosticsFormat.append(existing, block),
                    Charsets.UTF_8,
                )
            }
        }
    }

    suspend fun readContent(): String = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (dataFile.exists()) dataFile.readText(Charsets.UTF_8) else ""
        }
    }

    suspend fun clear() {
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                if (dataFile.exists()) dataFile.delete()
            }
        }
    }

    suspend fun snapshot(): DiagnosticsSnapshot {
        val text = readContent()
        return DiagnosticsSnapshot(
            enabled = enabled,
            listenerConnected = listenerConnected,
            lastConnectedAt = lastConnectedAt,
            lastDisconnectedAt = lastDisconnectedAt,
            recordCount = NotificationDiagnosticsFormat.recordCount(text),
        )
    }
}
