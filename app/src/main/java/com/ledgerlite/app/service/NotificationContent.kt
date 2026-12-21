package com.ledgerlite.app.service

import android.app.Notification
import android.os.Bundle
import android.os.Parcelable

/** One text fragment and the notification extra it came from (for local diagnostics). */
data class NotificationTextPart(
    val source: String,
    val text: String,
)

data class NotificationText(
    val title: String,
    val content: String,
    /** Extra fields that were present and non-empty, in inspection order. */
    val usedSources: List<String>,
)

data class NotificationObservation(
    val text: NotificationText,
    val extrasKeys: List<String>,
    val template: String,
    val channelId: String,
    val category: String,
    val flags: Int,
    val isGroupSummary: Boolean,
    val isOngoing: Boolean,
    val hasGroupKey: Boolean,
)

/**
 * Extracts text through the public Notification extras API.
 *
 * Real WeChat / Alipay notifications are not guaranteed to put the visible sentence
 * in EXTRA_TEXT. They may use BigText, TextLines, MessagingStyle (EXTRA_MESSAGES),
 * a "big title", a summary/sub text, or any combination. This extractor reads all
 * public text carriers and lets PaymentNotificationFilter decide after extraction.
 *
 * Raw RemoteViews layouts are not readable through the public Notification API.
 * Notifications whose text exists only there remain unsupported and must be
 * diagnosed with the in-app notification diagnostics log.
 */
object NotificationContent {
    private const val MAX_TITLE_CHARS = 200
    private const val MAX_CONTENT_CHARS = 4_000
    private const val MAX_FIELD_CHARS = 4_000

    /** Pure text assembly, kept Android-free so the source combination is unit-testable. */
    fun assemble(
        titleParts: List<NotificationTextPart>,
        contentParts: List<NotificationTextPart>,
    ): NotificationText {
        val titles = normalize(titleParts)
        val contents = normalize(contentParts)
        return NotificationText(
            title = titles.joinToString("\n") { it.text }.take(MAX_TITLE_CHARS),
            content = contents.joinToString("\n") { it.text }.take(MAX_CONTENT_CHARS),
            usedSources = (titles + contents).map { it.source }.distinct(),
        )
    }

    @Suppress("DEPRECATION")
    fun fromNotification(notification: Notification): NotificationObservation {
        val extras = notification.extras ?: Bundle()
        val titleParts = mutableListOf<NotificationTextPart>()
        val contentParts = mutableListOf<NotificationTextPart>()

        addText(extras, Notification.EXTRA_TITLE, "EXTRA_TITLE", titleParts)
        addText(extras, Notification.EXTRA_TITLE_BIG, "EXTRA_TITLE_BIG", titleParts)
        addText(extras, Notification.EXTRA_CONVERSATION_TITLE, "EXTRA_CONVERSATION_TITLE", titleParts)

        addText(extras, Notification.EXTRA_TEXT, "EXTRA_TEXT", contentParts)
        addText(extras, Notification.EXTRA_BIG_TEXT, "EXTRA_BIG_TEXT", contentParts)
        addText(extras, Notification.EXTRA_SUB_TEXT, "EXTRA_SUB_TEXT", contentParts)
        addText(extras, Notification.EXTRA_SUMMARY_TEXT, "EXTRA_SUMMARY_TEXT", contentParts)
        addText(extras, Notification.EXTRA_INFO_TEXT, "EXTRA_INFO_TEXT", contentParts)

        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (lines != null) {
            lines.forEachIndexed { index, line ->
                line?.toString()?.let { addPart("EXTRA_TEXT_LINES[$index]", it, contentParts) }
            }
        }
        addMessages(extras, Notification.EXTRA_MESSAGES, "EXTRA_MESSAGES", contentParts)
        addMessages(extras, Notification.EXTRA_HISTORIC_MESSAGES, "EXTRA_HISTORIC_MESSAGES", contentParts)
        notification.tickerText?.toString()?.let { addPart("tickerText", it, contentParts) }

        return NotificationObservation(
            text = assemble(titleParts, contentParts),
            extrasKeys = extras.keySet().toList().sorted(),
            template = extras.getCharSequence(Notification.EXTRA_TEMPLATE)?.toString().orEmpty(),
            channelId = notification.channelId.orEmpty(),
            category = notification.category.orEmpty(),
            flags = notification.flags,
            isGroupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            isOngoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0,
            hasGroupKey = notification.group != null,
        )
    }

    private fun normalize(parts: List<NotificationTextPart>): List<NotificationTextPart> {
        val seen = hashSetOf<String>()
        val result = mutableListOf<NotificationTextPart>()
        for (part in parts) {
            val trimmed = part.text.trim().take(MAX_FIELD_CHARS)
            if (trimmed.isNotEmpty() && seen.add(trimmed)) {
                result += NotificationTextPart(part.source, trimmed)
            }
        }
        return result
    }

    private fun addText(
        extras: Bundle,
        key: String,
        source: String,
        output: MutableList<NotificationTextPart>,
    ) {
        extras.getCharSequence(key)?.toString()?.let { addPart(source, it, output) }
    }

    private fun addPart(source: String, value: String, output: MutableList<NotificationTextPart>) {
        if (value.isNotBlank()) output += NotificationTextPart(source, value)
    }

    @Suppress("DEPRECATION")
    private fun addMessages(
        extras: Bundle,
        key: String,
        source: String,
        output: MutableList<NotificationTextPart>,
    ) {
        val raw = extras.getParcelableArray(key) ?: return
        val messages = runCatching {
            Notification.MessagingStyle.Message.getMessagesFromBundleArray(raw)
        }.getOrNull() ?: return
        messages.forEachIndexed { index, message ->
            message.text?.toString()?.let { addPart("$source[$index].text", it, output) }
        }
    }
}
