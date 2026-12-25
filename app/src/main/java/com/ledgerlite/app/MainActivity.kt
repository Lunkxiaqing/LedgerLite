package com.ledgerlite.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ledgerlite.app.service.LedgerNotifications
import com.ledgerlite.app.service.PaymentNotificationListener
import com.ledgerlite.app.ui.AppViewModel
import com.ledgerlite.app.ui.ExternalAction
import com.ledgerlite.app.ui.LedgerLiteRoot
import com.ledgerlite.app.ui.LedgerViewModelFactory
import com.ledgerlite.app.ui.theme.LedgerLiteTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** Actions arriving from notification taps or the ledgerlite://pending deep link. */
    private val incomingAction = MutableStateFlow<ExternalAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incomingAction.value = mapIntentAction(intent)

        setContent {
            LedgerLiteTheme {
                val container = remember { (application as LedgerLiteApplication).container }
                val factory = remember { LedgerViewModelFactory(container) }
                val appViewModel: AppViewModel = viewModel(factory = factory)
                val action by incomingAction.collectAsStateWithLifecycle()
                LaunchedEffect(action) {
                    action?.let {
                        appViewModel.handleExternalAction(it)
                        incomingAction.value = null
                    }
                }
                LedgerLiteRoot(factory = factory, appViewModel = appViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The Activity is visible: this is the one moment a foreground service start is
        // guaranteed to be allowed on every Android version.
        (application as LedgerLiteApplication).container.listenerGuard.startIfEnabled()
        // The queue card is on screen, so recovered notifications need no alert.
        PaymentNotificationListener.requestCatchUp(notify = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingAction.value = mapIntentAction(intent)
    }

    private fun mapIntentAction(intent: Intent?): ExternalAction? {
        if (intent == null) return null
        return when {
            intent.action == LedgerNotifications.ACTION_OPEN_PENDING -> ExternalAction.OPEN_PENDING
            intent.action == LedgerNotifications.ACTION_OPEN_PERMISSIONS -> ExternalAction.OPEN_PERMISSIONS
            intent.action == Intent.ACTION_VIEW &&
                intent.data?.scheme == "ledgerlite" &&
                intent.data?.host == "pending" -> ExternalAction.OPEN_PENDING
            else -> null
        }
    }
}
