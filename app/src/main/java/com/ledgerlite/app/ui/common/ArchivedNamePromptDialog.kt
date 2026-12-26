package com.ledgerlite.app.ui.common

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

/**
 * Offered wherever a category can be created (分区管理 and the entry sheet) when the
 * typed name exists only among archived categories. The user decides explicitly:
 * restore the archived one, or insist on a second category with the same name.
 */
@Composable
fun ArchivedNamePromptDialog(
    name: String,
    saving: Boolean,
    onRestore: () -> Unit,
    onCreateNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                text = "该分区在“已归档”区域中已存在，是否恢复该分区？",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = "「$name」目前是已归档状态。" +
                    "选择「恢复分区」会把它连同原有的条目和历史流水一起恢复使用，不会新建分区；" +
                    "选择「创建新分区」则会再建一个同名的在用分区，旧的仍留在已归档区域。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(onClick = onRestore, enabled = !saving) {
                Text("恢复分区")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss, enabled = !saving) {
                    Text("取消")
                }
                TextButton(onClick = onCreateNew, enabled = !saving) {
                    Text("创建新分区")
                }
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
