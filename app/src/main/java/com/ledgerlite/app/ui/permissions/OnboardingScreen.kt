package com.ledgerlite.app.ui.permissions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * First-launch explanation. It intentionally comes before any system permission
 * prompt: what is read, why, where data lives, and how to shut it off.
 */
@Composable
fun OnboardingScreen(
    onContinueToPermissions: () -> Unit,
    onContinueWithoutListening: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
    ) {
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    text = "LedgerLite",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "本机账本 · 不需要联网",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(30.dp))
        Text(
            text = "账，只留在\n你这里。",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "在把通知使用权交给 LedgerLite 之前，先把四件事说清楚。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(24.dp))
        InfoCard(
            icon = Icons.Outlined.NotificationsActive,
            title = "读取哪些通知",
            body = "只处理微信（com.tencent.mm）和支付宝（com.eg.android.AlipayGphone）中，标题或正文出现支付、付款、实付、消费、扣款、扣费、已支付、交易提醒、支出等关键词的通知。「支付宝」「微信支付」这类品牌名不算支付关键词；未命中关键词的其它应用通知、聊天和营销消息会被立即忽略，不写入数据库。\n\n关键词过滤不是语义理解：含关键词的聊天或营销文案仍可能进入「待记账队列」，需要你核对后确认或左滑忽略，不会自动入账。\n\n请确保微信/支付宝自身的「新消息通知」处于开启状态，否则 LedgerLite 收不到任何通知内容。",
        )
        Spacer(Modifier.height(12.dp))
        InfoCard(
            icon = Icons.Outlined.Autorenew,
            title = "用来做什么",
            body = "只尝试从通知文字里提取金额，然后放进本机「待记账队列」。不会弹窗打断你，也不会自动成为正式流水；只有你点按条目、核对并确认后，才会记入账本。识别没有把握时，金额会留空，显示「金额待填写」。",
        )
        Spacer(Modifier.height(12.dp))
        InfoCard(
            icon = Icons.Outlined.Lock,
            title = "数据存在哪里",
            body = "只存在这台手机上的 App 私有目录：Room 数据库（账本与待记账队列）和 DataStore（首次同意、上次使用的分区/条目、后台保护开关）。应用不声明 INTERNET 权限，不接广告或统计 SDK，不做云同步，也已在 Manifest 中排除系统云备份和设备迁移。卸载 App 会清除这些数据。",
        )
        Spacer(Modifier.height(12.dp))
        InfoCard(
            icon = Icons.Outlined.Shield,
            title = "以后怎么关闭",
            body = "打开系统设置 → 应用管理 → LedgerLite → 通知权限 → 通知访问权限，关闭开关即可。也可以随时回到 LedgerLite 的「权限与隐私」页查看状态或重新进入设置。关闭后不再读取通知，已经记下的流水和待记账条目仍留在本机。",
        )

        Spacer(Modifier.height(18.dp))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = "通知使用权只能由你在系统设置里手动打开。LedgerLite 不会替你开启开关，也不会绕过这一步。\n\n权益说明会长期保留在「权限与隐私」页，可随时重新查看。",
                modifier = Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onContinueToPermissions,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text("我已了解，去开启通知使用权")
        }
        TextButton(
            onClick = onContinueWithoutListening,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text("暂不开启，先手动记账")
        }
        Text(
            text = "0 网络权限  ·  Room 本地库  ·  无广告 / 统计 / 云同步",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 16.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoCard(icon: ImageVector, title: String, body: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
