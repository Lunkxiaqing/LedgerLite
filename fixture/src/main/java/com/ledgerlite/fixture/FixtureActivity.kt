package com.ledgerlite.fixture

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle

/**
 * Posts a local notification using this APK's applicationId as the source package.
 * Example:
 *   am start -n com.tencent.mm/com.ledgerlite.fixture.FixtureActivity \
 *     --es title "微信支付" --es text "已支付¥35.50" --ei id 9001 \
 *     --es style bigtext|messaging|summary
 */
class FixtureActivity : Activity() {
    private var pendingTitle: String = ""
    private var pendingText: String = ""
    private var pendingTag: String = ""
    private var pendingId: Int = 0
    private var pendingStyle: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingTitle = intent.getStringExtra("title") ?: "微信支付"
        pendingText = intent.getStringExtra("text") ?: "已支付¥35.50"
        pendingTag = intent.getStringExtra("tag") ?: "ledgerlite-fixture"
        pendingId = intent.getIntExtra("id", 9001)
        pendingStyle = intent.getStringExtra("style") ?: "bigtext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_POST)
        } else {
            postAndFinish()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_POST) postAndFinish()
    }

    private fun postAndFinish() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "支付通知夹具", NotificationManager.IMPORTANCE_HIGH),
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_fixture)
            .setAutoCancel(true)
        when (pendingStyle) {
            "messaging" -> {
                // Approximates a conversation-style notification whose visible sentence
                // lives in EXTRA_MESSAGES (no plain EXTRA_TEXT is set by this builder).
                val person = android.app.Person.Builder().setName(pendingTitle).build()
                val message = Notification.MessagingStyle.Message(
                    pendingText,
                    System.currentTimeMillis(),
                    person,
                )
                builder.setContentTitle(pendingTitle)
                    .setStyle(Notification.MessagingStyle(person).addMessage(message))
            }
            "summary" -> {
                builder.setContentTitle(pendingTitle)
                    .setContentText(pendingText)
                    .setGroup("ledgerlite_fixture_group")
                    .setGroupSummary(true)
            }
            else -> {
                builder.setContentTitle(pendingTitle)
                    .setContentText(pendingText)
                    .setStyle(Notification.BigTextStyle().bigText(pendingText))
            }
        }
        val notification = builder.build()
        manager.notify(pendingTag, pendingId, notification)
        finish()
    }

    companion object {
        private const val CHANNEL_ID = "fixture_payment_notifications"
        private const val REQUEST_POST = 7101
    }
}
