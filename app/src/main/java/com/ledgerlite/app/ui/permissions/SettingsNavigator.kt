package com.ledgerlite.app.ui.permissions

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.ledgerlite.app.service.PaymentNotificationListener

enum class ListenerSettingsTarget { DETAIL, LIST, FAILED }

/**
 * HyperOS/MIUI-friendly intent fallback chain:
 * 1. per-listener detail page (API 30+),
 * 2. full notification-listener list,
 * 3. FAILED so the UI can show the manual path / overlay fallback.
 *
 * FLAG_ACTIVITY_NEW_TASK is always set, so the helper is safe from a non-Activity
 * context as well. No hidden API is used to flip any switch.
 */
object SettingsNavigator {
    fun openListenerSettings(context: Context): ListenerSettingsTarget {
        val component = ComponentName(context, PaymentNotificationListener::class.java)
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
            putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                component.flattenToString(),
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (detail.resolveActivity(context.packageManager) != null && startSafely(context, detail)) {
            return ListenerSettingsTarget.DETAIL
        }
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (list.resolveActivity(context.packageManager) != null && startSafely(context, list)) {
            return ListenerSettingsTarget.LIST
        }
        return ListenerSettingsTarget.FAILED
    }

    fun openOverlaySettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        if (intent.resolveActivity(context.packageManager) != null && startSafely(context, intent)) {
            return true
        }
        return openAppDetailsSettings(context)
    }

    fun openAppNotificationSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null && startSafely(context, intent)) {
            return true
        }
        return openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return startSafely(context, intent)
    }

    /**
     * HyperOS / MIUI "自启动管理". There is no public Settings action for it; the OEM
     * page is reached by its well-known implicit action and falls back to the app
     * details page on any other ROM or when the OEM blocks the jump.
     */
    fun openAutoStartSettings(context: Context): Boolean {
        val intent = Intent(ACTION_MIUI_AUTO_START).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null && startSafely(context, intent)) {
            return true
        }
        return openAppDetailsSettings(context)
    }

    /** HyperOS / MIUI per-app "省电策略" list; same fallback as [openAutoStartSettings]. */
    fun openPowerSavingSettings(context: Context): Boolean {
        val intent = Intent(ACTION_MIUI_POWER_HIDE_MODE_LIST).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null && startSafely(context, intent)) {
            return true
        }
        return openAppDetailsSettings(context)
    }

    private const val ACTION_MIUI_AUTO_START = "miui.intent.action.OP_AUTO_START"
    private const val ACTION_MIUI_POWER_HIDE_MODE_LIST = "miui.intent.action.POWER_HIDE_MODE_APP_LIST"

    private fun startSafely(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
