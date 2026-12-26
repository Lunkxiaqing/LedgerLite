package com.ledgerlite.app.ui.categories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerlite.app.data.model.Category
import com.ledgerlite.app.data.model.Item
import com.ledgerlite.app.domain.parser.MoneyParser
import com.ledgerlite.app.ui.common.ArchivedNamePromptDialog
import com.ledgerlite.app.ui.common.EmptyStateCard
import com.ledgerlite.app.ui.common.LedgerNameDialog
import com.ledgerlite.app.ui.common.ScreenHeader
import com.ledgerlite.app.ui.common.SectionHeader

@Composable
fun CategoriesRoute(
    viewModel: CategoriesViewModel,
    onMessage: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.events.collect(onMessage)
    }
    CategoriesScreen(
        state = state,
        onNewCategory = viewModel::openNewCategoryDialog,
        onEditCategory = viewModel::openEditCategoryDialog,
        onArchiveCategory = viewModel::openArchiveCategoryDialog,
        onAddItem = viewModel::openNewItemDialog,
        onEditItem = viewModel::openEditItemDialog,
        onArchiveItem = viewModel::openArchiveItemDialog,
        onRestoreItem = viewModel::restoreItem,
        onRestoreCategory = viewModel::restoreCategory,
        onDialogInput = viewModel::updateDialogInput,
        onDialogConfirm = viewModel::confirmNameDialog,
        onArchiveConfirm = viewModel::confirmArchive,
        onDialogDismiss = viewModel::dismissDialog,
        onRestoreArchivedCategory = viewModel::restoreArchivedCategory,
        onCreateNewCategory = viewModel::createNewCategoryAnyway,
        onPermanentDelete = viewModel::openPermanentDeleteDialog,
        onPermanentDeleteConfirm = viewModel::confirmPermanentDelete,
        onInfo = onMessage,
    )
}

@Composable
fun CategoriesScreen(
    state: CategoriesUiState,
    onNewCategory: () -> Unit,
    onEditCategory: (Long) -> Unit,
    onArchiveCategory: (Long) -> Unit,
    onAddItem: (Long) -> Unit,
    onEditItem: (Long) -> Unit,
    onArchiveItem: (Long) -> Unit,
    onRestoreItem: (Long) -> Unit,
    onRestoreCategory: (Long) -> Unit,
    onDialogInput: (String) -> Unit,
    onDialogConfirm: () -> Unit,
    onArchiveConfirm: () -> Unit,
    onDialogDismiss: () -> Unit,
    onRestoreArchivedCategory: () -> Unit,
    onCreateNewCategory: () -> Unit,
    onPermanentDelete: (Long) -> Unit,
    onPermanentDeleteConfirm: () -> Unit,
    onInfo: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScreenHeader(
            title = "分区管理",
            subtitle = "点按条目编辑，长按归档；归档后可以随时恢复",
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 132.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.activeGroups.isEmpty()) {
                item(key = "categories-empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Category,
                        title = "还没有分区",
                        message = "先建立自己的分区，例如「饮食」「生活」「娱乐」「数码」。新分区会自动带一个受保护的「其他」条目，之后可继续添加早饭、午饭、外卖等。",
                        actionLabel = "新建分区",
                        onAction = onNewCategory,
                    )
                }
            } else {
                items(
                    count = state.activeGroups.size,
                    key = { index -> "category-${state.activeGroups[index].category.id}" },
                ) { index ->
                    val group = state.activeGroups[index]
                    CategoryCard(
                        group = group,
                        onEditCategory = { onEditCategory(group.category.id) },
                        onArchiveCategory = { onArchiveCategory(group.category.id) },
                        onAddItem = { onAddItem(group.category.id) },
                        onEditItem = onEditItem,
                        onArchiveItem = onArchiveItem,
                        onRestoreItem = onRestoreItem,
                        onInfo = onInfo,
                    )
                }
            }

            if (state.archivedGroups.isNotEmpty()) {
                item(key = "archived-header") {
                    Spacer(Modifier.height(10.dp))
                    SectionHeader(
                        title = "已归档",
                        supportingText = "不参与新记账选择；历史流水、统计关联和条目都还保留。" +
                            "若同名分区已重新创建，旧的只能彻底删除",
                    )
                }
                items(
                    count = state.archivedGroups.size,
                    key = { index -> "archived-${state.archivedGroups[index].category.id}" },
                ) { index ->
                    val group = state.archivedGroups[index]
                    ArchivedCategoryCard(
                        group = group,
                        onRestore = { onRestoreCategory(group.category.id) },
                        onPermanentDelete = { onPermanentDelete(group.category.id) },
                    )
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        is CategoryDialogState.Name -> NameDialog(dialog, onDialogInput, onDialogConfirm, onDialogDismiss)
        is CategoryDialogState.ConfirmArchive -> ArchiveDialog(dialog, onArchiveConfirm, onDialogDismiss)
        is CategoryDialogState.RestoreOrNew -> ArchivedNamePromptDialog(
            name = dialog.name,
            saving = dialog.saving,
            onRestore = onRestoreArchivedCategory,
            onCreateNew = onCreateNewCategory,
            onDismiss = onDialogDismiss,
        )
        is CategoryDialogState.ConfirmPermanentDelete ->
            PermanentDeleteDialog(dialog, onPermanentDeleteConfirm, onDialogDismiss)
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryCard(
    group: CategoryGroup,
    onEditCategory: () -> Unit,
    onArchiveCategory: () -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (Long) -> Unit,
    onArchiveItem: (Long) -> Unit,
    onRestoreItem: (Long) -> Unit,
    onInfo: (String) -> Unit,
) {
    val category = group.category
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = category.name.trim().take(1).ifEmpty { "账" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${group.activeItems.size} 个可用条目" +
                            if (group.archivedItems.isNotEmpty()) " · ${group.archivedItems.size} 个已归档" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEditCategory) {
                    Icon(Icons.Outlined.Edit, contentDescription = "重命名分区 ${category.name}")
                }
                IconButton(onClick = onArchiveCategory) {
                    Icon(
                        Icons.Outlined.Archive,
                        contentDescription = "归档分区 ${category.name}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                group.activeItems.forEach { item ->
                    ItemChip(
                        item = item,
                        onClick = {
                            if (item.isFallback) {
                                onInfo("「其他」是兜底条目，不能重命名或归档；可以直接新建其它条目。")
                            } else {
                                onEditItem(item.id)
                            }
                        },
                        onLongClick = { if (!item.isFallback) onArchiveItem(item.id) },
                    )
                }
                AssistChip(
                    onClick = onAddItem,
                    label = { Text("添加条目") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
            }
            if (group.archivedItems.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "已归档条目",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                group.archivedItems.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Inventory2,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = item.name,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 7.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { onRestoreItem(item.id) }) {
                            Icon(
                                Icons.Outlined.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("恢复")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemChip(
    item: Item,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource()
    val combined = if (item.isFallback) {
        Modifier
    } else {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = combined,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .then(if (item.isFallback) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.isFallback) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = "受保护的兜底条目",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(item.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/**
 * An archived category normally just offers 恢复分区. When an active category has taken
 * its name, restoring is impossible, so the card offers the one real delete instead.
 */
@Composable
private fun ArchivedCategoryCard(
    group: CategoryGroup,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
) {
    val category = group.category
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Archive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            ) {
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (group.nameInUse) {
                        "已归档 · 同名分区正在使用中，无法恢复"
                    } else {
                        "已归档 · ${group.activeItems.size + group.archivedItems.size} 个条目及历史流水保留"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (group.nameInUse) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (group.nameInUse) {
                TextButton(onClick = onPermanentDelete) {
                    Icon(
                        Icons.Outlined.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("彻底删除", color = MaterialTheme.colorScheme.error)
                }
            } else {
                TextButton(onClick = onRestore) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("恢复分区")
                }
            }
        }
    }
}

/** The only dialog in the app that ends in a real database delete. */
@Composable
private fun PermanentDeleteDialog(
    dialog: CategoryDialogState.ConfirmPermanentDelete,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasHistory = dialog.transactionCount > 0
    AlertDialog(
        onDismissRequest = { if (!dialog.saving) onDismiss() },
        title = {
            Text("彻底删除已归档的「${dialog.name}」？", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Text(
                text = buildString {
                    append("同名分区「${dialog.name}」正在使用中，这个已归档的分区无法再恢复。")
                    if (hasHistory) {
                        append("\n\n它的 ")
                        append(dialog.transactionCount)
                        append(" 笔历史流水（合计 ")
                        append(MoneyParser.formatCents(dialog.totalCents))
                        append("）不会被删除，而是转移到正在使用的「")
                        append(dialog.name)
                        append(" · 其他」条目下，金额、日期和细则保持不变。")
                    } else {
                        append("\n\n它名下没有任何流水。")
                    }
                    append("\n\n分区本身及其全部条目将从本机数据库中永久删除，无法撤销。")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !dialog.saving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(
                    when {
                        dialog.saving -> "删除中…"
                        hasHistory -> "转移 ${dialog.transactionCount} 笔流水并删除"
                        else -> "彻底删除"
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !dialog.saving) { Text("取消") }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun NameDialog(
    dialog: CategoryDialogState.Name,
    onInput: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val target = dialog.target
    val (title, description, confirmLabel) = when (target) {
        CategoryEditTarget.NewCategory ->
            Triple("新建分区", "分区是顶层容器，例如「饮食」「生活」「娱乐」「数码」。创建后会自动带上受保护的「其他」条目。", "创建分区")
        is CategoryEditTarget.CategoryName ->
            Triple("重命名分区", "只改变显示名称；已有流水的分区关联和统计不受影响。", "保存修改")
        is CategoryEditTarget.NewItem ->
            Triple("添加条目", "条目属于当前分区，可在记账面板中一键选择，也可以直接在记账面板里输入新名称创建。", "添加条目")
        is CategoryEditTarget.ItemName ->
            Triple("重命名条目", "只改变显示名称；历史流水的条目关联仍保留。不能重命名受保护的「其他」兜底条目。", "保存修改")
    }
    LedgerNameDialog(
        title = title,
        description = description,
        value = dialog.input,
        onValueChange = onInput,
        error = dialog.error,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        maxLength = 16,
        saving = dialog.saving,
    )
}

@Composable
private fun ArchiveDialog(
    dialog: CategoryDialogState.ConfirmArchive,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isCategory = dialog.target is ArchiveTarget.Category
    AlertDialog(
        onDismissRequest = { if (!dialog.saving) onDismiss() },
        title = { Text("归档「${dialog.name}」？", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                text = if (isCategory) {
                    "归档后，这个分区不会再出现在记账分区 Chip 和筛选「全部分区」的新选择里；已有的历史流水、条目和统计关联都会保留，也能在本页「已归档」中恢复。不会从数据库物理删除。"
                } else {
                    "归档后，这个条目不会再出现在记账选项里；已有的历史流水、统计关联都会保留，也能在本页中恢复。不会从数据库物理删除。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !dialog.saving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(if (dialog.saving) "归档中…" else "归档")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !dialog.saving) { Text("取消") }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
