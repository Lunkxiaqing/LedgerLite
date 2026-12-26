package com.ledgerlite.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerlite.app.data.model.PendingEntry
import com.ledgerlite.app.data.model.TransactionWithDetails
import com.ledgerlite.app.data.repository.PermissionSnapshot
import com.ledgerlite.app.domain.parser.MoneyParser
import com.ledgerlite.app.domain.parser.ParseConfidence
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter
import com.ledgerlite.app.domain.recent.RecentPager
import com.ledgerlite.app.service.LedgerNotifications
import com.ledgerlite.app.ui.common.EmptyStateCard
import com.ledgerlite.app.ui.common.HeaderIconButton
import com.ledgerlite.app.ui.common.ScreenHeader
import com.ledgerlite.app.ui.common.SectionHeader
import com.ledgerlite.app.ui.common.SourceLabel
import com.ledgerlite.app.ui.common.SourceMark
import com.ledgerlite.app.ui.common.TimeFormat
import java.time.ZoneId

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    permissions: PermissionSnapshot,
    onOpenPermissions: () -> Unit,
    onAddEntry: () -> Unit,
    onOpenPending: (PendingEntry) -> Unit,
    onEditTransaction: (Long) -> Unit,
    onMessage: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.events.collect(onMessage)
    }
    HomeScreen(
        state = state,
        permissions = permissions,
        onOpenPermissions = onOpenPermissions,
        onAddEntry = onAddEntry,
        onOpenPending = onOpenPending,
        onEditTransaction = onEditTransaction,
        onSelectPeriod = viewModel::selectPeriod,
        onSelectRecentPage = viewModel::selectRecentPage,
        onArchiveTransaction = viewModel::archiveTransaction,
        onDismissPending = { id ->
            LedgerNotifications.cancelPendingAlert(context, id)
            viewModel.dismissPending(id)
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    permissions: PermissionSnapshot,
    onOpenPermissions: () -> Unit,
    onAddEntry: () -> Unit,
    onOpenPending: (PendingEntry) -> Unit,
    onEditTransaction: (Long) -> Unit,
    onSelectPeriod: (HomePeriod) -> Unit,
    onSelectRecentPage: (Int) -> Unit,
    onArchiveTransaction: (Long) -> Unit,
    onDismissPending: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    var lastSeenPage by remember { mutableStateOf<Int?>(null) }
    // Turning a page swaps the rows under the pager at the very bottom of the list;
    // bring the top of the new page into view so the change is actually visible.
    LaunchedEffect(state.recentPage) {
        val previous = lastSeenPage
        lastSeenPage = state.recentPage
        if (previous != null && previous != state.recentPage) {
            listState.animateScrollToItem(
                recentHeaderIndex(listenerEnabled = permissions.listenerEnabled, pendingCount = state.pending.size),
            )
        }
    }
    // Long-press target of a row; the dialog offers 修改 and 归档.
    var actionTarget by remember { mutableStateOf<TransactionWithDetails?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScreenHeader(
            title = "LedgerLite",
            subtitle = "只记在手机里的账",
            action = {
                HeaderIconButton(
                    icon = Icons.Outlined.Shield,
                    contentDescription = "权限与隐私",
                    onClick = onOpenPermissions,
                    showBadgeDot = !permissions.listenerEnabled,
                )
            },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 132.dp),
        ) {
            item(key = "hero") {
                PeriodHeroCard(state = state, onSelectPeriod = onSelectPeriod, onAddEntry = onAddEntry)
            }
            if (!permissions.listenerEnabled) {
                item(key = "permission-card") {
                    Spacer(Modifier.height(12.dp))
                    ListeningOffCard(onOpenPermissions = onOpenPermissions)
                }
            }
            item(key = "pending-header") {
                Spacer(Modifier.height(24.dp))
                SectionHeader(
                    title = "待记账",
                    count = state.pending.size,
                    supportingText = "通知先停在这里；确认后才会成为正式流水",
                    trailing = {
                        if (state.pending.isNotEmpty()) {
                            Text(
                                text = "左滑忽略",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
            if (state.pending.isEmpty()) {
                item(key = "pending-empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Inbox,
                        title = "暂无待记账条目",
                        message = "消费通知到达后会出现在这里",
                    )
                }
            } else {
                items(items = state.pending, key = { "pending-${it.id}" }) { pending ->
                    PendingSwipeCard(
                        pending = pending,
                        onOpen = { onOpenPending(pending) },
                        onDismiss = { onDismissPending(pending.id) },
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }
            item(key = "recent-header") {
                Spacer(Modifier.height(20.dp))
                SectionHeader(
                    title = "最近流水",
                    supportingText = if (state.recent.isNotEmpty()) {
                        "每页 ${RecentPager.PAGE_SIZE} 条 · 按日期分组 · 点按修改，长按可归档"
                    } else {
                        null
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
            if (state.recent.isEmpty()) {
                item(key = "recent-empty") {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = if (state.activeTransactionCount == 0) "还没有正式流水" else "这一页没有流水",
                        message = if (state.activeTransactionCount == 0) {
                            "点右下角「记一笔」。如果还没有分区，可以在记账面板里直接新建；也能先选一个待记账条目确认入账。"
                        } else {
                            "这笔账本还有 ${state.activeTransactionCount} 笔流水，翻回前面的页即可看到。"
                        },
                        actionLabel = if (state.activeTransactionCount == 0) "记第一笔" else null,
                        onAction = if (state.activeTransactionCount == 0) onAddEntry else null,
                    )
                }
            } else {
                recentGroups(
                    groups = RecentListGroups.build(state.recent, ZoneId.systemDefault(), state.today),
                    onEdit = onEditTransaction,
                    onMore = { actionTarget = it },
                )
                item(key = "recent-pager") {
                    RecentPagerRow(
                        page = state.recentPage,
                        pageCount = state.recentPageCount,
                        activeCount = state.activeTransactionCount,
                        onPrevious = { onSelectRecentPage(state.recentPage - 1) },
                        onNext = { onSelectRecentPage(state.recentPage + 1) },
                    )
                }
            }
        }
    }

    actionTarget?.let { target ->
        TransactionActionDialog(
            transaction = target,
            onEdit = {
                actionTarget = null
                onEditTransaction(target.transaction.id)
            },
            onArchive = {
                actionTarget = null
                onArchiveTransaction(target.transaction.id)
            },
            onDismiss = { actionTarget = null },
        )
    }
}

/**
 * Index of the "最近流水" header item in the home list, mirroring the order in which
 * the items above are added: hero, optional permission card, pending header, then
 * either one empty-state card or one card per pending entry.
 */
internal fun recentHeaderIndex(listenerEnabled: Boolean, pendingCount: Int): Int {
    var index = 1 // hero
    if (!listenerEnabled) index += 1 // permission-card
    index += 1 // pending-header
    index += if (pendingCount == 0) 1 else pendingCount
    return index
}

@Composable
private fun RecentPagerRow(
    page: Int,
    pageCount: Int,
    activeCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pageCount > 1) {
            TextButton(onClick = onPrevious, enabled = page > 0) {
                Text("上一页")
            }
        }
        Text(
            text = if (pageCount > 1) {
                "第 ${page + 1} / $pageCount 页 · 共 $activeCount 笔"
            } else {
                "共 $activeCount 笔"
            },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (pageCount > 1) {
            TextButton(onClick = onNext, enabled = page < pageCount - 1) {
                Text("下一页")
            }
        }
    }
}

/** Long-press on a 最近流水 row: the two things a user can do with a filed transaction. */
@Composable
private fun TransactionActionDialog(
    transaction: TransactionWithDetails,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("这笔流水", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(
                text = "${transaction.categoryName} · ${transaction.itemName}\n" +
                    "${MoneyParser.formatCents(transaction.transaction.amountCents)} · " +
                    TimeFormat.friendlyDateTime(transaction.transaction.occurredAt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(onClick = onEdit) {
                Text("修改")
            }
        },
        dismissButton = {
            TextButton(onClick = onArchive) {
                Text("归档", color = MaterialTheme.colorScheme.error)
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

/**
 * Year separators, then date separators, then one card per day. Every separator and
 * card is its own lazy item so a long list does not compose off-screen days.
 */
private fun LazyListScope.recentGroups(
    groups: List<RecentYearGroup>,
    onEdit: (Long) -> Unit,
    onMore: (TransactionWithDetails) -> Unit,
) {
    groups.forEachIndexed { yearIndex, year ->
        item(key = "recent-year-${year.year}") {
            if (yearIndex > 0) Spacer(Modifier.height(12.dp))
            YearSeparator(year.label)
        }
        year.days.forEach { day ->
            item(key = "recent-day-${day.date}") {
                DaySeparator(label = day.label, hint = day.hint)
            }
            item(key = "recent-card-${day.date}") {
                DayCard(transactions = day.transactions, onEdit = onEdit, onMore = onMore)
            }
        }
    }
}

@Composable
private fun PeriodHeroCard(
    state: HomeUiState,
    onSelectPeriod: (HomePeriod) -> Unit,
    onAddEntry: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "¥",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 14.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.085f),
                fontSize = 118.sp,
                fontWeight = FontWeight.Bold,
            )
            Column(modifier = Modifier.padding(22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = state.period.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                    )
                    Spacer(Modifier.width(8.dp))
                    SurfacePill(
                        iconText = "仅本机",
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        background = MaterialTheme.colorScheme.surface.copy(alpha = 0.50f),
                    )
                }
                Spacer(Modifier.height(14.dp))
                PeriodSelector(selected = state.period, onSelect = onSelectPeriod)
                Spacer(Modifier.height(16.dp))
                Text(
                    text = MoneyParser.formatCents(state.totalCents),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.rangeLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${state.period.countLabel} ${state.count} 笔" +
                        if (state.pending.isNotEmpty()) " · ${state.pending.size} 笔待确认" else "",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(
                    onClick = onAddEntry,
                    shape = RoundedCornerShape(14.dp),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text("快速记一笔")
                }
            }
        }
    }
}

/** 今日 / 本周 / 本月 segmented control, tinted to sit on the primary container. */
@Composable
private fun PeriodSelector(selected: HomePeriod, onSelect: (HomePeriod) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        HomePeriod.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = HomePeriod.entries.size),
                label = { Text(option.label) },
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    activeContentColor = MaterialTheme.colorScheme.onSurface,
                    inactiveContainerColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f),
                    inactiveContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun SurfacePill(
    iconText: String,
    contentColor: Color,
    background: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = iconText,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}

@Composable
private fun ListeningOffCard(onOpenPermissions: () -> Unit) {
    Card(
        onClick = onOpenPermissions,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.NotificationsOff, contentDescription = null)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            ) {
                Text("自动记账还没开启", style = MaterialTheme.typography.titleSmall)
                Text(
                    "授权后，微信 / 支付宝的消费通知会先进入上面的待记账队列。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                )
            }
            Text(
                "去设置",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun PendingSwipeCard(
    pending: PendingEntry,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDismiss()
                true
            } else {
                false
            }
        },
        positionalThreshold = { distance -> distance * 0.30f },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        modifier = modifier,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(end = 22.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        "忽略",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        },
    ) {
        PendingCard(pending = pending, onOpen = onOpen)
    }
}

@Composable
private fun PendingCard(pending: PendingEntry, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                SourceMark(pending.sourcePackage.trim())
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp, end = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = PaymentNotificationFilter.sourceName(pending.sourcePackage),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = " · ${TimeFormat.friendlyDateTime(pending.receivedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = pending.rawNotificationText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (pending.parsedAmountCents != null) {
                        Text(
                            text = MoneyParser.formatCents(pending.parsedAmountCents),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        Text(
                            text = "金额待填写",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        pending.parsedAmountCents == null -> "未识别金额，需要你手动补录"
                        pending.parseConfidence == ParseConfidence.MEDIUM -> "近似识别 · 请核对金额"
                        else -> "自动识别 · 请核对金额"
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (pending.parsedAmountCents == null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                FilledTonalButton(
                    onClick = onOpen,
                    modifier = Modifier.height(36.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("确认入账", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/** "2026年" — the only separator above dates; months and weeks are not separated. */
@Composable
private fun YearSeparator(label: String) {
    Text(
        text = label,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** "12.25" with a "今天" / "昨天" hint when it applies. */
@Composable
private fun DaySeparator(label: String, hint: String?) {
    Row(
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (hint != null) {
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = hint,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** One card per calendar day; rows keep the repository's newest-first order. */
@Composable
private fun DayCard(
    transactions: List<TransactionWithDetails>,
    onEdit: (Long) -> Unit,
    onMore: (TransactionWithDetails) -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            transactions.forEachIndexed { index, transaction ->
                RecentRow(
                    transaction = transaction,
                    onClick = { onEdit(transaction.transaction.id) },
                    onLongClick = { onMore(transaction) },
                )
                if (index != transactions.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

/** Tap opens the entry sheet in edit mode; long-press offers 修改 / 归档. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRow(
    transaction: TransactionWithDetails,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val tx = transaction.transaction
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = transaction.categoryName.trim().take(1).ifEmpty { "账" },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        ) {
            Text(
                text = "${transaction.categoryName} · ${transaction.itemName}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tx.note.isNotBlank()) {
                Text(
                    text = tx.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The date is on the separator right above, so the row only needs the time.
            Text(
                text = TimeFormat.clockTime(tx.occurredAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = MoneyParser.formatCents(tx.amountCents),
            modifier = Modifier.widthIn(min = 96.dp),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFeatureSettings = "tnum",
                fontWeight = FontWeight.Bold,
            ),
            color = if (tx.amountCents < 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}
