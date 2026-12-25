package com.ledgerlite.app.ui.permissions

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Window
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerlite.app.ui.common.TimeFormat

@Composable
fun PermissionsRoute(
    viewModel: PermissionsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refresh()
    }
    PermissionsScreen(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onDismissNotice = viewModel::dismissNotice,
        onOpenListenerSettings = {
            viewModel.onListenerLaunchResult(SettingsNavigator.openListenerSettings(context))
        },
        onRequestAppNotification = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !state.snapshot.postNotificationsGranted
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                SettingsNavigator.openAppNotificationSettings(context)
            }
        },
        onOpenAppNotificationSettings = {
            SettingsNavigator.openAppNotificationSettings(context)
        },
        onOpenOverlaySettings = {
            SettingsNavigator.openOverlaySettings(context)
        },
        onDiagnosticsEnabledChange = viewModel::setDiagnosticsEnabled,
        onShowDiagnostics = viewModel::showDiagnostics,
        onDismissDiagnostics = viewModel::dismissDiagnostics,
        onClearDiagnostics = viewModel::clearDiagnostics,
        onGuardEnabledChange = viewModel::setGuardEnabled,
        onOpenAutoStartSettings = { SettingsNavigator.openAutoStartSettings(context) },
        onOpenPowerSavingSettings = { SettingsNavigator.openPowerSavingSettings(context) },
        onOpenAppDetailsSettings = { SettingsNavigator.openAppDetailsSettings(context) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionsScreen(
    state: PermissionsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onRequestAppNotification: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onDiagnosticsEnabledChange: (Boolean) -> Unit,
    onShowDiagnostics: () -> Unit,
    onDismissDiagnostics: () -> Unit,
    onClearDiagnostics: () -> Unit,
    onGuardEnabledChange: (Boolean) -> Unit,
    onOpenAutoStartSettings: () -> Unit,
    onOpenPowerSavingSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScreenHeaderWithRefresh(
            title = "权限与隐私",
            subtitle = "每一步都重新自检，不假设已开启",
            onBack = onBack,
            onRefresh = onRefresh,
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { PrivacyPromiseCard() }
            if (state.notice != null) {
                item {
                    NoticeCard(text = state.notice, onDismiss = onDismissNotice)
                }
            }
            if (state.showOverlayFallback) {
                item { OverlayFallbackCard(onOpenOverlaySettings = onOpenOverlaySettings, onRefresh = onRefresh) }
            }
            item {
                ListenerCard(
                    enabled = state.snapshot.listenerEnabled,
                    onOpenListenerSettings = onOpenListenerSettings,
                )
            }
            item {
                GuardCard(
                    guardEnabled = state.guardEnabled,
                    guardRunning = state.guardRunning,
                    listenerEnabled = state.snapshot.listenerEnabled,
                    listenerConnected = state.diagnostics.listenerConnected,
                    onGuardEnabledChange = onGuardEnabledChange,
                    onOpenAutoStartSettings = onOpenAutoStartSettings,
                    onOpenPowerSavingSettings = onOpenPowerSavingSettings,
                    onOpenAppDetailsSettings = onOpenAppDetailsSettings,
                )
            }
            item {
                AppNotificationCard(
                    postGranted = state.snapshot.postNotificationsGranted,
                    notificationsEnabled = state.snapshot.notificationsEnabled,
                    onRequestAppNotification = onRequestAppNotification,
                    onOpenAppNotificationSettings = onOpenAppNotificationSettings,
                )
            }
            item {
                OverlayCard(
                    enabled = state.snapshot.overlayAllowed,
                    onOpenOverlaySettings = onOpenOverlaySettings,
                )
            }
            item { DataBoundaryCard() }
            item { CloseInstructionsCard() }
            item {
                NotificationDiagnosticsCard(
                    diagnostics = state.diagnostics,
                    onEnabledChange = onDiagnosticsEnabledChange,
                    onShow = onShowDiagnostics,
                    onClear = onClearDiagnostics,
                )
            }
        }
    }

    if (state.diagnostics.content != null) {
        DiagnosticsDialog(
            diagnostics = state.diagnostics,
            onDismiss = onDismissDiagnostics,
            onClear = onClearDiagnostics,
        )
    }
}

@Composable
private fun ScreenHeaderWithRefresh(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    com.ledgerlite.app.ui.common.ScreenHeader(
        title = title,
        subtitle = subtitle,
        onBack = onBack,
        action = {
            com.ledgerlite.app.ui.common.HeaderIconButton(
                icon = Icons.Outlined.Refresh,
                contentDescription = "重新检测权限",
                onClick = onRefresh,
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrivacyPromiseCard() {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("只在本机，不联网", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "LedgerLite 不需要登录账号，也不会上传你的通知、金额或分区。下面这些权限全部只在本机生效，你可随时关闭。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PromiseChip("0 网络权限")
                PromiseChip("Room 本地库")
                PromiseChip("无广告 / 统计 SDK")
                PromiseChip("无云同步")
            }
        }
    }
}

@Composable
private fun PromiseChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun NoticeCard(text: String, onDismiss: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = text,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    }
}

@Composable
private fun OverlayFallbackCard(
    onOpenOverlaySettings: () -> Unit,
    onRefresh: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Window, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("设置页里找不到 LedgerLite？", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "部分 HyperOS / MIUI 版本要求先允许「显示悬浮窗」，才能正常跳转或显示通知监听条目。这只是系统跳转的前置条件，LedgerLite 不会在其他应用上绘制内容。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onOpenOverlaySettings) {
                    Text("允许显示悬浮窗")
                }
                TextButton(onClick = onRefresh) {
                    Text("我已开启，重新检测")
                }
            }
        }
    }
}

@Composable
private fun ListenerCard(enabled: Boolean, onOpenListenerSettings: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(
            1.dp,
            if (enabled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PermissionIcon(Icons.Outlined.NotificationsActive)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Text("通知使用权", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (enabled) "系统自检：已启用" else "系统自检：尚未启用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                com.ledgerlite.app.ui.common.StatusPill(
                    text = if (enabled) "已开启" else "未开启",
                    enabled = enabled,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "只处理微信和支付宝中命中支付关键词的通知，其它通知立即忽略，不写入数据库。请确认微信 / 支付宝自身的「新消息通知」已开启，否则 LedgerLite 无法收到内容。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenListenerSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (enabled) "查看系统通知监听设置" else "去开启通知使用权")
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "HyperOS / MIUI 手动路径",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "设置 → 应用管理 → LedgerLite → 通知权限 → 通知访问权限",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "如果跳转后列表里没有 LedgerLite：先到「应用信息 → 权限管理」允许「显示悬浮窗」与「后台弹出界面」，再回来重试。后者没有标准检测 API，需要你手动确认。若仍不行，请直接按上面的手动路径进入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = if (enabled) Icons.Outlined.CheckCircle else Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp),
                )
                Text(
                    text = "从系统设置返回本页时会重新读取已启用的监听器列表，只有列表包含 LedgerLite 才显示「已开启」。",
                    modifier = Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The user-facing switch for ListenerGuardService plus the OEM steps it depends on.
 * The status pills read live state: the service's onCreate/onDestroy flag and the
 * listener's own connect/disconnect callbacks.
 */
@Composable
private fun GuardCard(
    guardEnabled: Boolean,
    guardRunning: Boolean,
    listenerEnabled: Boolean,
    listenerConnected: Boolean,
    onGuardEnabledChange: (Boolean) -> Unit,
    onOpenAutoStartSettings: () -> Unit,
    onOpenPowerSavingSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PermissionIcon(Icons.Outlined.Bolt)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Text(
                        text = "后台常驻保护",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "自启动权限的用途 · 不联网",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = guardEnabled,
                    onCheckedChange = onGuardEnabledChange,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.ledgerlite.app.ui.common.StatusPill(
                    text = if (guardRunning) "守护运行中" else "守护未运行",
                    enabled = guardRunning,
                )
                com.ledgerlite.app.ui.common.StatusPill(
                    text = if (listenerConnected) "监听已连接" else "监听未连接",
                    enabled = listenerConnected,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (guardEnabled) {
                    "LedgerLite 用一条静音的常驻通知保持后台运行，让系统始终把微信 / 支付宝的消费通知交给它：付款后立即进入待记账并发送提醒，不需要再打开应用。每 10 分钟还会检查一次监听是否在线，并补捞仍留在通知栏里的消费通知。关闭开关即停止。"
                } else {
                    "保护已关闭。系统随时可能回收后台进程，付款通知要等你打开应用后才会被记入待记账；通知栏被清空的那几笔会丢失。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!listenerEnabled) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "先开启上面的通知使用权，守护服务才会启动。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "HyperOS / MIUI 必做设置",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    GuardSettingRow(
                        title = "自启动管理 → 允许 LedgerLite",
                        detail = "没有它，开机拉起和守护服务的自动重启都不会生效。",
                        onAction = onOpenAutoStartSettings,
                    )
                    GuardSettingRow(
                        title = "省电策略 → 无限制",
                        detail = "在应用信息 → 省电策略中选择；智能限制会在锁屏后回收进程。",
                        onAction = onOpenPowerSavingSettings,
                    )
                    Text(
                        "可选：在最近任务里下拉 LedgerLite 卡片加锁，避免一键清理时被结束。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "厂商页面没有统一入口，跳转会尽力尝试。",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenAppDetailsSettings) {
                    Text("查看应用信息")
                }
            }
        }
    }
}

@Composable
private fun GuardSettingRow(
    title: String,
    detail: String,
    onAction: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalButton(onClick = onAction) {
            Text("去设置")
        }
    }
}

@Composable
private fun AppNotificationCard(
    postGranted: Boolean,
    notificationsEnabled: Boolean,
    onRequestAppNotification: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit,
) {
    val enabled = postGranted && notificationsEnabled
    PermissionGroupCard(icon = Icons.Outlined.Apps, title = "应用通知", enabled = enabled) {
        Text(
            text = "用于“有新的待记账条目”提醒和开机后“通知使用权被关闭”的提醒。拒绝它不影响消费通知进入本机待记账队列，也不影响手动记账；队列始终显示在记账页顶部。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (!enabled) {
            Button(onClick = onRequestAppNotification, modifier = Modifier.fillMaxWidth()) {
                Text("允许应用通知")
            }
            TextButton(
                onClick = onOpenAppNotificationSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("打开系统应用通知设置")
            }
        } else {
            OutlinedButton(onClick = onOpenAppNotificationSettings, modifier = Modifier.fillMaxWidth()) {
                Text("查看应用通知设置")
            }
        }
    }
}

@Composable
private fun OverlayCard(enabled: Boolean, onOpenOverlaySettings: () -> Unit) {
    PermissionGroupCard(icon = Icons.Outlined.Window, title = "显示悬浮窗", enabled = enabled) {
        Text(
            text = "仅作为部分 HyperOS 版本跳转通知监听设置的前置条件，不是自动记账的必需权限。LedgerLite 不会在其他应用上方绘制悬浮内容。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onOpenOverlaySettings, modifier = Modifier.fillMaxWidth()) {
            Text(if (enabled) "查看悬浮窗设置" else "允许显示悬浮窗")
        }
    }
}

@Composable
private fun PermissionGroupCard(
    icon: ImageVector,
    title: String,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PermissionIcon(icon)
                Text(
                    text = title,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                com.ledgerlite.app.ui.common.StatusPill(
                    text = if (enabled) "已开启" else "未开启",
                    enabled = enabled,
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun PermissionIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun DataBoundaryCard() {
    LedgerInfoCard(
        icon = Icons.Outlined.Storage,
        title = "数据边界",
        rows = listOf(
            "账本与待记账队列保存在 App 私有目录的 Room 数据库 ledgerlite.db；偏好保存在 DataStore；不写入公共存储，不导出到网络。",
            "Manifest 未声明 INTERNET 权限，也没有广告、统计或云同步 SDK；系统云备份与设备迁移已排除全部应用数据。",
            "卸载应用会删除本机数据。LedgerLite 目前不提供云备份或跨设备恢复。",
        ),
    )
}

@Composable
private fun CloseInstructionsCard() {
    LedgerInfoCard(
        icon = Icons.Outlined.Layers,
        title = "如何关闭通知监听",
        rows = listOf(
            "按上面的路径进入「通知访问权限」，关闭 LedgerLite 的开关即可停止读取通知。",
            "关闭后自动记账会暂停；已保存的正式流水、待记账条目和分区/条目都不会被删除。",
            "「后台常驻保护」可以单独关闭；通知使用权被关闭后，守护服务也会随之停止。",
            "再次开启时仍由系统设置页决定，LedgerLite 不会自动帮你打开。",
        ),
    )
}

@Composable
private fun LedgerInfoCard(icon: ImageVector, title: String, rows: List<String>) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            rows.forEachIndexed { index, row ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp, end = 8.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        text = row,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index != rows.lastIndex) Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun NotificationDiagnosticsCard(
    diagnostics: DiagnosticsUiState,
    onEnabledChange: (Boolean) -> Unit,
    onShow: () -> Unit,
    onClear: () -> Unit,
) {
    val connectionText = if (diagnostics.listenerConnected) "已连接" else "未连接"
    val connectedAt = diagnostics.lastConnectedAt?.let { " · 最近连接 ${TimeFormat.friendlyDateTime(it)}" }.orEmpty()
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PermissionIcon(Icons.Outlined.BugReport)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Text(
                        text = "通知诊断（仅用于反馈）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "默认关闭 · 只保存在本机 · 不上传",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = diagnostics.enabled,
                    onCheckedChange = onEnabledChange,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "如果看到消费通知却没有进入待记账，可临时开启诊断后再次触发通知，再回来查看。开启时只记录微信/支付宝最近 24 条通知的标题、正文、extras 字段名和 flags，不会记录其它应用的通知，也不会上传；排查完请关闭并清空。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "监听服务：$connectionText$connectedAt · 已记录 ${diagnostics.recordCount} 条",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (diagnostics.enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (diagnostics.enabled && !diagnostics.listenerConnected) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "监听服务当前未连接。可重新开关通知使用权，或检查 HyperOS 的自启动/省电限制。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onShow,
                    enabled = !diagnostics.loading,
                ) {
                    Text(if (diagnostics.loading) "读取中…" else "查看诊断")
                }
                TextButton(
                    onClick = onClear,
                    enabled = diagnostics.recordCount > 0 && !diagnostics.loading,
                ) {
                    Text("清空")
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsDialog(
    diagnostics: DiagnosticsUiState,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    val content = diagnostics.content ?: return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("最近通知诊断", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    text = "以下文本可能包含通知原文、金额和商户信息，只保存在本机。请仅发给可信的 LedgerLite 开发者，不要公开发布。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                SelectionContainer {
                    Text(
                        text = content,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("LedgerLite 通知诊断", content))
                    Toast.makeText(context, "诊断文本已复制", Toast.LENGTH_SHORT).show()
                },
                enabled = !diagnostics.loading,
            ) {
                Text("复制诊断文本")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onClear, enabled = diagnostics.recordCount > 0) {
                    Text("清空")
                }
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
