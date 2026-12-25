package com.ledgerlite.app.service

import android.content.Context
import com.ledgerlite.app.data.repository.PermissionRepository
import com.ledgerlite.app.data.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single decision point for "should the foreground guard be running right now?".
 *
 * It runs only when both are true: the user granted notification access (read from
 * the system, never cached) and the user left the guard enabled in 权限与隐私.
 * Every other component (activity, listener, boot receiver) goes through here.
 */
class ListenerGuardController(
    private val context: Context,
    private val permissionRepository: PermissionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val scope: CoroutineScope,
) {
    /** Fire-and-forget; safe from the main thread and from any process state. */
    fun startIfEnabled() {
        scope.launch { ensureStarted() }
    }

    suspend fun ensureStarted() {
        if (!permissionRepository.isListenerEnabled()) return
        if (!preferencesRepository.preferences.first().listenerGuardEnabled) return
        ListenerGuardService.start(context)
    }

    suspend fun setEnabled(enabled: Boolean) {
        preferencesRepository.setListenerGuardEnabled(enabled)
        if (enabled) {
            ensureStarted()
        } else {
            ListenerGuardService.stop(context)
        }
    }

    /** Without notification access the guard would only keep an idle process alive. */
    fun stopIfListenerDisabled() {
        if (!permissionRepository.isListenerEnabled()) ListenerGuardService.stop(context)
    }
}
