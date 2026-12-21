package com.ledgerlite.app.ui.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerlite.app.data.repository.PermissionRepository
import com.ledgerlite.app.data.repository.PermissionSnapshot
import com.ledgerlite.app.service.DiagnosticsSnapshot
import com.ledgerlite.app.service.NotificationDiagnosticsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val enabled: Boolean = false,
    val listenerConnected: Boolean = false,
    val lastConnectedAt: Long? = null,
    val recordCount: Int = 0,
    /** Non-null while the diagnostics text dialog is open (or loading it). */
    val content: String? = null,
    val loading: Boolean = false,
)

data class PermissionsUiState(
    val snapshot: PermissionSnapshot = PermissionSnapshot(),
    /** Shown only after a real attempt to open listener settings returned without access. */
    val showOverlayFallback: Boolean = false,
    val notice: String? = null,
    val diagnostics: DiagnosticsUiState = DiagnosticsUiState(),
)

class PermissionsViewModel(
    private val permissionRepository: PermissionRepository,
    private val diagnosticsStore: NotificationDiagnosticsStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PermissionsUiState())
    val uiState: StateFlow<PermissionsUiState> = _uiState.asStateFlow()

    private var waitingForListenerReturn = false

    init {
        refreshDiagnosticsStatus()
    }

    /** Called on every ON_RESUME and by the refresh button / permission result callbacks. */
    fun refresh() {
        val snapshot = permissionRepository.snapshot()
        val returnedWithoutAccess = waitingForListenerReturn && !snapshot.listenerEnabled
        val returnedWithAccess = waitingForListenerReturn && snapshot.listenerEnabled
        val newlyEnabled = snapshot.listenerEnabled && !_uiState.value.snapshot.listenerEnabled
        waitingForListenerReturn = false
        _uiState.update { current ->
            current.copy(
                snapshot = snapshot,
                showOverlayFallback = if (snapshot.listenerEnabled) {
                    false
                } else {
                    current.showOverlayFallback || returnedWithoutAccess
                },
                notice = when {
                    returnedWithAccess || newlyEnabled -> "自检通过：系统已启用 LedgerLite 的通知监听"
                    returnedWithoutAccess ->
                        "自检结果：通知监听尚未开启。请按页面上的手动路径检查，或先允许悬浮窗后再试。"
                    else -> current.notice
                },
            )
        }
        refreshDiagnosticsStatus()
    }

    fun onListenerLaunchResult(target: ListenerSettingsTarget) {
        when (target) {
            ListenerSettingsTarget.DETAIL, ListenerSettingsTarget.LIST -> {
                waitingForListenerReturn = true
                _uiState.update { it.copy(notice = null) }
            }
            ListenerSettingsTarget.FAILED -> {
                waitingForListenerReturn = false
                _uiState.update {
                    it.copy(
                        showOverlayFallback = true,
                        notice = "无法自动打开系统设置。请按手动路径操作，或先允许「显示悬浮窗」再重试。",
                    )
                }
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    fun setDiagnosticsEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            diagnosticsStore.setEnabled(enabled)
            publishDiagnosticsSnapshot(diagnosticsStore.snapshot())
        }
    }

    fun showDiagnostics() {
        _uiState.update {
            it.copy(diagnostics = it.diagnostics.copy(content = "", loading = true))
        }
        viewModelScope.launch(Dispatchers.IO) {
            val text = diagnosticsStore.readContent()
            val snapshot = diagnosticsStore.snapshot()
            _uiState.update { current ->
                current.copy(
                    diagnostics = current.diagnostics.copy(
                        enabled = snapshot.enabled,
                        listenerConnected = snapshot.listenerConnected,
                        lastConnectedAt = snapshot.lastConnectedAt,
                        recordCount = snapshot.recordCount,
                        content = text.ifBlank { "（暂无记录）" },
                        loading = false,
                    ),
                )
            }
        }
    }

    fun dismissDiagnostics() {
        _uiState.update { it.copy(diagnostics = it.diagnostics.copy(content = null)) }
    }

    fun clearDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            diagnosticsStore.clear()
            val snapshot = diagnosticsStore.snapshot()
            _uiState.update { current ->
                current.copy(
                    diagnostics = current.diagnostics.copy(
                        enabled = snapshot.enabled,
                        listenerConnected = snapshot.listenerConnected,
                        lastConnectedAt = snapshot.lastConnectedAt,
                        recordCount = snapshot.recordCount,
                        content = null,
                    ),
                )
            }
        }
    }

    private fun refreshDiagnosticsStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            publishDiagnosticsSnapshot(diagnosticsStore.snapshot())
        }
    }

    private fun publishDiagnosticsSnapshot(snapshot: DiagnosticsSnapshot) {
        _uiState.update { current ->
            current.copy(
                diagnostics = current.diagnostics.copy(
                    enabled = snapshot.enabled,
                    listenerConnected = snapshot.listenerConnected,
                    lastConnectedAt = snapshot.lastConnectedAt,
                     recordCount = snapshot.recordCount,
                 ),
             )
         }
     }
 }
