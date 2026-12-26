package com.ledgerlite.app.ui.ledger

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerlite.app.domain.parser.MoneyParser
import com.ledgerlite.app.domain.parser.ParseConfidence
import com.ledgerlite.app.ui.common.ArchivedNamePromptDialog
import com.ledgerlite.app.ui.common.EmptyStateCard
import com.ledgerlite.app.ui.common.LedgerCard
import com.ledgerlite.app.ui.common.LedgerNameDialog
import com.ledgerlite.app.ui.common.SourceMark
import com.ledgerlite.app.ui.common.TimeFormat
import com.ledgerlite.app.domain.parser.PaymentNotificationFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(
    state: EntrySheetUiState,
    onDismiss: () -> Unit,
    onSelectCategory: (Long) -> Unit,
    onSelectItem: (Long) -> Unit,
    onNoteChange: (String) -> Unit,
    onKey: (Char) -> Unit,
    onBackspace: () -> Unit,
    onPositive: () -> Unit,
    onNegative: () -> Unit,
    onDone: () -> Unit,
    onOpenNewCategory: () -> Unit,
    onOpenNewItem: () -> Unit,
    onDialogInput: (String) -> Unit,
    onDialogConfirm: () -> Unit,
    onDialogDismiss: () -> Unit,
    onRestoreArchivedCategory: () -> Unit,
    onCreateNewCategory: () -> Unit,
    onDismissRestorePrompt: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteFocused by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!state.saving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        // ModalBottomSheet content lives in its own dialog composition. Resolve the
        // FocusManager INSIDE this content so clearFocus() reaches the note TextField;
        // the outer Activity's FocusManager would target a different focus owner.
        val focusManager = LocalFocusManager.current
        BackHandler(enabled = noteFocused) { focusManager.clearFocus() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val editing = state.editingTransactionId != null
                    Text(
                        text = if (editing) "修改流水" else "记一笔",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when {
                            editing -> "分区 → 条目 → 细则 → 金额 · 发生时间保持不变"
                            state.pending != null -> {
                                "来自${PaymentNotificationFilter.sourceName(state.pending.sourcePackage)}的待记账条目 · 核对后入账"
                            }
                            else -> "分区 → 条目 → 细则 → 金额"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = !state.saving,
                    modifier = Modifier.testTag("entry_sheet_close"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭记账面板")
                }
            }

            if (state.loadError != null) {
                Spacer(Modifier.height(14.dp))
                EmptyStateCard(
                    icon = Icons.Outlined.ErrorOutline,
                    title = "无法打开账目",
                    message = state.loadError,
                    actionLabel = "返回",
                    onAction = onDismiss,
                )
                return@Column
            }

            if (!state.initialized) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "正在准备分区和上次的选择…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                return@Column
            }

            if (state.editingTransactionId != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "这笔流水发生于 ${state.occurredAt?.let { TimeFormat.friendlyDateTime(it) } ?: "—"}，" +
                        "修改只更新分区、条目、细则和金额。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            state.pending?.let { pending ->
                Spacer(Modifier.height(12.dp))
                PendingPreview(
                    rawText = pending.rawNotificationText,
                    sourcePackage = pending.sourcePackage,
                    parsedAmountCents = pending.parsedAmountCents,
                    confidence = pending.parseConfidence,
                )
            }

            Spacer(Modifier.height(16.dp))
            StepLabel(number = 1, title = "分区", trailing = "必选")
            Spacer(Modifier.height(7.dp))
            if (state.categories.isEmpty()) {
                Text(
                    text = "还没有分区。先点「新建分区」——创建后会自动带上「其他」条目，再回到这里记账。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(7.dp))
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                items(state.categories, key = { it.id }) { category ->
                    val selected = category.id == state.selectedCategoryId
                    FilterChip(
                        selected = selected,
                        onClick = {
                            focusManager.clearFocus()
                            onSelectCategory(category.id)
                        },
                        enabled = !state.saving,
                        label = { Text(category.name, maxLines = 1) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.testTag("entry_category_${category.id}"),
                    )
                }
                item(key = "new-category") {
                    AssistChip(
                        onClick = {
                            focusManager.clearFocus()
                            onOpenNewCategory()
                        },
                        enabled = !state.saving,
                        label = { Text("新建分区") },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        },
                        modifier = Modifier.testTag("entry_new_category"),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            StepLabel(number = 2, title = "条目", trailing = "必选 · 自动预选上次选择")
            Spacer(Modifier.height(7.dp))
            if (state.selectedCategoryId == null) {
                Text(
                    text = "先选择或新建一个分区；条目会随分区变化。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
            } else if (state.items.isEmpty()) {
                // Normal writes make this branch unreachable (a protected “其他” item is
                // always created with the category), but keep an in-place escape hatch.
                Text(
                    text = "这个分区还没有可用条目。直接在下方新建一个，不必离开本面板。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(6.dp))
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                items(state.items, key = { it.id }) { item ->
                    val selected = item.id == state.selectedItemId
                    FilterChip(
                        selected = selected,
                        onClick = {
                            focusManager.clearFocus()
                            onSelectItem(item.id)
                        },
                        enabled = !state.saving,
                        label = { Text(item.name, maxLines = 1) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.testTag("entry_item_${item.id}"),
                    )
                }
                item(key = "new-item") {
                    AssistChip(
                        onClick = {
                            focusManager.clearFocus()
                            onOpenNewItem()
                        },
                        enabled = state.selectedCategoryId != null && !state.saving,
                        label = { Text("新建条目") },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        },
                        modifier = Modifier.testTag("entry_new_item"),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            StepLabel(number = 3, title = "细则（可选）")
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = state.note,
                onValueChange = onNoteChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { noteFocused = it.isFocused }
                    .testTag("entry_note"),
                enabled = !state.saving,
                singleLine = true,
                placeholder = { Text("例如：和同事的午饭") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(16.dp),
            )

            Spacer(Modifier.height(14.dp))
            StepLabel(
                number = 4,
                title = "金额",
                trailing = if (state.isNegative) "退款 / 收入（抵减支出）" else "支出",
            )
            Spacer(Modifier.height(6.dp))
            AmountDisplay(
                state = state,
                onClick = { focusManager.clearFocus() },
            )
            Spacer(Modifier.height(5.dp))
            val amountHint = amountHint(state)
            Text(
                text = amountHint.text,
                style = MaterialTheme.typography.labelSmall,
                color = if (amountHint.isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("entry_amount_hint"),
            )

            if (!noteFocused) {
                Spacer(Modifier.height(8.dp))
                LedgerKeyboard(
                    isNegative = state.isNegative,
                    doneEnabled = state.canSave && !state.saving,
                    saving = state.saving,
                    onKey = onKey,
                    onBackspace = onBackspace,
                    onPositive = onPositive,
                    onNegative = onNegative,
                    onDone = onDone,
                    modifier = Modifier.testTag("ledger_keypad"),
                )
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "正在填写细则，记账键盘暂时收起。按系统键盘的完成键，或点下面的按钮 / 其他区域回到记账键盘。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { focusManager.clearFocus() },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("收起输入，回到记账键盘")
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onDone,
                enabled = state.canSave && !state.saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("entry_save_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (state.saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("保存中…")
                } else {
                    Text(
                        when {
                            state.editingTransactionId != null -> "保存修改"
                            state.pending != null -> "确认并入账"
                            else -> "记入账本"
                        },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (state.editingTransactionId != null) {
                    "保存后立即更新这条流水 · 数据只在本机"
                } else {
                    "确认后才写为正式流水 · 数据只在本机"
                },
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }

    state.restorePrompt?.let { prompt ->
        ArchivedNamePromptDialog(
            name = prompt.name,
            saving = state.saving,
            onRestore = onRestoreArchivedCategory,
            onCreateNew = onCreateNewCategory,
            onDismiss = onDismissRestorePrompt,
        )
    }

    state.nameDialog?.let { dialog ->
        val isCategory = dialog.kind == EntryNameKind.NEW_CATEGORY
        val categoryName = state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name
        LedgerNameDialog(
            title = if (isCategory) "新建分区" else "新建条目",
            description = if (isCategory) {
                "创建后会自动带上受保护的「其他」条目，并立刻选中新分区；记账面板不会关闭，已填金额和细则都会保留。"
            } else {
                "添加到「${categoryName ?: "当前分区"}」，创建后立即选中；不会离开这笔账。"
            },
            value = dialog.input,
            onValueChange = onDialogInput,
            error = dialog.error,
            confirmLabel = "创建并选中",
            onConfirm = onDialogConfirm,
            onDismiss = onDialogDismiss,
            maxLength = 16,
            saving = state.saving,
        )
    }
}

private data class AmountHint(val text: String, val isError: Boolean = false)

private fun amountHint(state: EntrySheetUiState): AmountHint {
    val raw = state.amountInput
    return when {
        raw.isEmpty() -> AmountHint("＋ 记为支出，－ 记为退款/收入（在统计中抵减支出）")
        raw.endsWith(".") -> AmountHint("继续输入小数位，最多两位")
        state.parsedMagnitudeCents == null ->
            AmountHint("金额格式不正确：最多两位小数，整数最多 9 位", isError = true)
        state.parsedMagnitudeCents == 0L -> AmountHint("金额必须大于 0", isError = true)
        state.signedAmountCents != null && state.signedAmountCents < 0 ->
            AmountHint("已按 − 记为退款 / 收入，将在统计中抵减支出")
        else -> AmountHint("金额合法；选好分区和条目后即可完成入账")
    }
}

@Composable
private fun PendingPreview(
    rawText: String,
    sourcePackage: String,
    parsedAmountCents: Long?,
    confidence: ParseConfidence,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SourceMark(sourcePackage.trim(), sizeDp = 34)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Text(
                    text = "原始通知（摘要）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = rawText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        parsedAmountCents == null -> "自动识别：未找到可信金额，金额待填写"
                        confidence == ParseConfidence.MEDIUM -> "自动识别：${MoneyParser.formatCents(parsedAmountCents)} · 请重点核对"
                        else -> "自动识别：${MoneyParser.formatCents(parsedAmountCents)} · 请核对"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (parsedAmountCents == null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        }
    }
}

@Composable
private fun StepLabel(number: Int, title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .then(
                    Modifier.padding(0.dp),
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun AmountDisplay(
    state: EntrySheetUiState,
    onClick: () -> Unit,
) {
    val signed: Long? = state.parsedMagnitudeCents?.let {
        if (state.isNegative) -it else it
    }
    val amountText = when {
        state.amountInput.isEmpty() -> "¥0.00"
        state.parsedMagnitudeCents != null && signed != null -> MoneyParser.formatCents(signed)
        else -> (if (state.isNegative) "−" else "") + "¥" + state.amountInput
    }
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag("entry_amount_display"),
        shape = RoundedCornerShape(20.dp),
        color = if (state.isNegative) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.58f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (state.isNegative) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = amountText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                ),
                color = if (state.isNegative) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .padding(0.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (state.isNegative) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (state.isNegative) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                ) {
                    Text(
                        text = if (state.isNegative) "− 退款/收入" else "+ 支出",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
