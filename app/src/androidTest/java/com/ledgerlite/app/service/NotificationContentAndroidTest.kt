package com.ledgerlite.app.service

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ledgerlite.app.domain.parser.NotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the Android Notification extras API itself (MessagingStyle and BigText),
 * not only the pure text assembly used by the JVM tests.
 */
@RunWith(AndroidJUnit4::class)
class NotificationContentAndroidTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun messagingStyleCarriesVisiblePaymentSentenceInMessagesExtra() {
        val message = Notification.MessagingStyle.Message(
            "已支付 4.00元",
            1_700_000_000_000L,
            "微信支付",
        )
        val style = Notification.MessagingStyle("微信支付").addMessage(message)
        val notification = Notification.Builder(context, "ledgerlite-test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setStyle(style)
            .build()

        // A Builder with MessagingStyle also copies the latest message into EXTRA_TEXT.
        // Remove the plain fallbacks to exercise the real MessagingStyle-only path.
        val extras = notification.extras
        extras.remove(Notification.EXTRA_TEXT)
        extras.remove(Notification.EXTRA_BIG_TEXT)
        extras.remove(Notification.EXTRA_TEXT_LINES)
        extras.remove(Notification.EXTRA_SUB_TEXT)
        extras.remove(Notification.EXTRA_SUMMARY_TEXT)
        extras.remove(Notification.EXTRA_INFO_TEXT)

        val observation = NotificationContent.fromNotification(notification)
        assertTrue(observation.text.content.contains("已支付 4.00元"))
        assertTrue(observation.text.usedSources.any { it.startsWith("EXTRA_MESSAGES") })
        assertEquals(
            400L,
            NotificationParser.parse(observation.text.title + "\n" + observation.text.content).amountCents,
        )
    }

    @Test
    fun bigTextAndGroupSummaryFlagsAreObservedNotPreFiltered() {
        val notification = Notification.Builder(context, "ledgerlite-test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("微信支付")
            .setContentText("已支付 4.00元")
            .setStyle(Notification.BigTextStyle().bigText("已支付 4.00元"))
            .setGroup("ledgerlite-test-group")
            .setGroupSummary(true)
            .build()

        val observation = NotificationContent.fromNotification(notification)
        assertTrue(observation.isGroupSummary)
        assertTrue(observation.hasGroupKey)
        assertTrue(observation.text.content.contains("已支付 4.00元"))
        assertEquals(400L, NotificationParser.parse(observation.text.title + "\n" + observation.text.content).amountCents)
    }
}
